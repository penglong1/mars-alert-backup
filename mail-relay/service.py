import argparse
import fcntl
import hashlib
import hmac
import json
import logging
import os
import secrets
import signal
from dataclasses import asdict
from datetime import datetime, timezone
from pathlib import Path
from threading import TIMEOUT_MAX, Condition, Thread
from uuid import uuid4

from flask import Flask, Response, abort, redirect, render_template, request, url_for
from waitress import create_server

from mail_to_webhook import Config, RelayError, SYNC_ERRORS, TIMEOUT, error_detail, synchronize, write_json


SECRET_FIELDS = ("client_password", "webhook_url", "webhook_headers")


class RuleNotFound(RelayError):
    pass


class RelayService:
    def __init__(self, data_dir):
        self.directory = data_dir
        self.path = data_dir / "settings.json"
        self.condition = Condition()
        self.stopping = False
        self.revision = secrets.token_hex(16)
        self.rules = {}
        if self.path.exists():
            data = json.loads(self.path.read_text(encoding="utf-8"))
            self.load_data(data)

    def load_data(self, data):
        """Load the current multi-rule format and the original single-rule format."""
        if not isinstance(data, dict):
            raise RelayError("配置文件应为 JSON 对象")
        records = data.get("rules")
        if records is None and "mail" in data:
            records = [{"id": "default", "enabled": data.get("enabled") is True, "mail": data["mail"]}]
        if not isinstance(records, list):
            raise RelayError("rules 应为 JSON 数组")
        for record in records:
            rule_id = record["id"]
            if not isinstance(rule_id, str) or not rule_id or rule_id in self.rules:
                raise RelayError("规则 ID 无效或重复")
            self.rules[rule_id] = {
                "id": rule_id,
                "name": str(record.get("name") or "邮件规则"),
                "enabled": record.get("enabled") is True,
                "config": Config.from_mapping(record["mail"]),
                "status": "等待轮询" if record.get("enabled") is True else "已暂停",
                "last_success": str(record.get("last_success") or ""),
            }

    def state_path(self, rule_id, config):
        identity = config.mailbox_key()
        if rule_id != "default":
            identity = [rule_id, *identity]
        key = json.dumps(identity).encode("utf-8")
        return self.directory / f"{hashlib.sha256(key).hexdigest()}.state.json"

    def persist(self, rules):
        write_json(self.path, {"rules": [
            {
                "id": rule["id"],
                "name": rule["name"],
                "enabled": rule["enabled"],
                "mail": asdict(rule["config"]),
                "last_success": rule["last_success"],
            }
            for rule in rules.values()
        ]})
        self.rules = rules
        self.revision = secrets.token_hex(16)
        self.condition.notify_all()

    def save(self, form):
        data = form_settings(form)
        with self.condition:
            if form.get("revision") != self.revision:
                raise RelayError("配置已变化，请刷新页面后重新编辑")
            rule_id = next(iter(self.rules), None)
            self.save_rule(data, form.get("enabled") == "yes", rule_id)

    def save_rule(self, data, enabled, rule_id=None, name=None):
        if type(enabled) is not bool or (name is not None and not isinstance(name, str)):
            raise RelayError("规则名称或启用状态无效")
        if not isinstance(data, dict):
            raise RelayError("mail 应为 JSON 对象")
        with self.condition:
            previous = self.require_rule(rule_id) if rule_id is not None else None
            data = dict(data)
            if previous:
                old_config = previous["config"]
                for key in SECRET_FIELDS:
                    if key not in data or (key != "webhook_headers" and data[key] == ""):
                        if key == "client_password" and (
                            str(data.get("email", "")).casefold() != old_config.email.casefold()
                            or str(data.get("imap_host", old_config.imap_host)).lower() != old_config.imap_host.lower()
                            or data.get("imap_port", old_config.imap_port) != old_config.imap_port
                        ):
                            raise RelayError("更换邮箱或 IMAP 服务器时请填写对应的客户端授权码")
                        data[key] = getattr(old_config, key)
            config = Config.from_mapping(data)
            rule_id = rule_id or uuid4().hex
            same_mailbox = previous and previous["config"].mailbox_key() == config.mailbox_key()
            rule = {
                "id": rule_id,
                "name": (name or "").strip() or (previous["name"] if previous else "邮件规则"),
                "config": config,
                "enabled": enabled,
                "status": "等待轮询" if enabled else "已暂停",
                "last_success": previous["last_success"] if same_mailbox else "",
            }
            self.persist({**self.rules, rule_id: rule})
            return self.rule_view(rule)

    def require_rule(self, rule_id):
        if rule_id not in self.rules:
            raise RuleNotFound("规则不存在")
        return self.rules[rule_id]

    def set_enabled(self, rule_id, enabled):
        if type(enabled) is not bool:
            raise RelayError("enabled 应为布尔值")
        with self.condition:
            previous = self.require_rule(rule_id)
            if previous["enabled"] == enabled:
                return self.rule_view(previous)
            rule = {**previous, "enabled": enabled, "status": "等待轮询" if enabled else "已暂停"}
            self.persist({**self.rules, rule_id: rule})
            return self.rule_view(rule)

    def delete_rule(self, rule_id):
        with self.condition:
            self.require_rule(rule_id)
            self.persist({key: rule for key, rule in self.rules.items() if key != rule_id})

    def rule_view(self, rule):
        config = rule["config"]
        return {"id": rule["id"], "name": rule["name"], "enabled": rule["enabled"], "status": rule["status"],
                "last_success": rule["last_success"], "mail": {
                    key: value for key, value in asdict(config).items()
                    if key not in SECRET_FIELDS
                }}

    def poll(self):
        workers = {}
        while True:
            with self.condition:
                if self.stopping:
                    return
                workers = {rule_id: worker for rule_id, worker in workers.items() if worker.is_alive()}
                active_ids = {rule_id for rule_id, rule in self.rules.items() if rule["enabled"]}
                for rule_id in active_ids - workers.keys():
                    worker = Thread(target=self.poll_rule, args=(rule_id,), name=f"mail-relay-{rule_id}", daemon=True)
                    workers[rule_id] = worker
                    worker.start()
                self.condition.wait(timeout=1)

    def poll_rule(self, rule_id):
        delay = 0
        while True:
            with self.condition:
                rule = self.rules.get(rule_id)
                if self.stopping or not rule or not rule["enabled"]:
                    return
                config = rule["config"]
                delay = delay or config.poll_seconds
                rule["status"] = "正在轮询"

            def cancelled():
                with self.condition:
                    current = self.rules.get(rule_id)
                    return self.stopping or current is not rule

            try:
                synchronize(config, self.state_path(rule_id, config), dry_run=False, cancelled=cancelled)
                error = None
            except SYNC_ERRORS as exc:
                error = error_detail(exc)
                logging.error("邮件规则 %s 轮询失败，%s", rule_id, error)
            except Exception as exc:
                error = type(exc).__name__
                logging.error("邮件规则 %s 处理异常，%s", rule_id, error)

            with self.condition:
                current = self.rules.get(rule_id)
                if self.stopping or current is not rule:
                    return
                if error:
                    current["status"] = f"{error} · {delay} 秒后重试"
                    wait = delay
                    delay = max(config.poll_seconds, min(delay * 2, 300))
                else:
                    current["status"] = "运行中"
                    current["last_success"] = datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")
                    wait = delay = config.poll_seconds
                self.condition.wait_for(
                    lambda: self.stopping or self.rules.get(rule_id) is not rule,
                    timeout=min(wait, TIMEOUT_MAX),
                )

    def stop(self):
        with self.condition:
            self.stopping = True
            self.condition.notify_all()


def form_settings(form):
    data = {
        key: form.get(key, "").strip()
        for key in ("email", "client_password", "imap_host", "folder", "webhook_url", "start_from")
    }
    try:
        data["imap_port"] = int(form.get("imap_port", ""))
        data["poll_seconds"] = int(form.get("poll_seconds", ""))
    except ValueError:
        raise RelayError("IMAP 端口和轮询间隔应为整数") from None
    for key in ("from_addresses", "subject_contains"):
        data[key] = [line.strip() for line in form.get(key, "").splitlines() if line.strip()]
    try:
        headers = form.get("webhook_headers", "").strip()
        if headers:
            data["webhook_headers"] = json.loads(headers)
    except ValueError:
        raise RelayError("Webhook 请求头应为 JSON 对象") from None
    return data


def create_app(relay, username, password):
    app = Flask(__name__)
    app.config["MAX_CONTENT_LENGTH"] = 16 * 1024
    csrf = secrets.token_urlsafe(32)
    require_auth = os.environ.get("MAIL_RELAY_REQUIRE_AUTH", "false").lower() in ("1", "true", "yes")
    api_token = os.environ.get("MAIL_RELAY_API_TOKEN", "")

    @app.before_request
    def require_admin():
        if request.endpoint == "health" or not require_auth:
            return None
        if request.path.startswith("/api/rules") and api_token and hmac.compare_digest(
            request.headers.get("X-Relay-Token", "").encode(), api_token.encode()
        ):
            return None
        auth = request.authorization
        if password and auth and auth.type == "basic":
            user_ok = hmac.compare_digest((auth.username or "").encode(), username.encode())
            password_ok = hmac.compare_digest((auth.password or "").encode(), password.encode())
            if user_ok and password_ok:
                return None
        return Response(
            "请输入管理员账号和密码", 401,
            {"WWW-Authenticate": 'Basic realm="Mail relay", charset="UTF-8"'},
        )

    @app.after_request
    def response_headers(response):
        response.headers["Cache-Control"] = "no-store"
        response.headers["X-Content-Type-Options"] = "nosniff"
        response.headers["Content-Security-Policy"] = (
            "default-src 'none'; style-src 'self'; frame-ancestors 'none'; form-action 'self'; base-uri 'none'"
        )
        return response

    @app.get("/healthz")
    def health():
        return {"status": "ok"}

    @app.get("/api/rules")
    def list_rules():
        with relay.condition:
            return {"rules": [relay.rule_view(rule) for rule in relay.rules.values()]}

    def json_payload():
        payload = request.get_json(silent=True)
        if not isinstance(payload, dict):
            raise RelayError("请求体应为 JSON 对象")
        return payload

    @app.errorhandler(RelayError)
    def invalid_rule(exc):
        return {"message": str(exc)}, 404 if isinstance(exc, RuleNotFound) else 400

    @app.errorhandler(OSError)
    def storage_error(exc):
        logging.error("无法持久化服务配置，%s", type(exc).__name__)
        return {"message": "保存失败，请检查服务器数据目录"}, 500

    @app.post("/api/rules")
    def create_rule():
        payload = json_payload()
        return relay.save_rule(payload.get("mail"), payload.get("enabled", True), name=payload.get("name")), 201

    @app.put("/api/rules/<rule_id>")
    def update_rule(rule_id):
        payload = json_payload()
        return relay.save_rule(payload.get("mail"), payload.get("enabled", True), rule_id, payload.get("name"))

    @app.delete("/api/rules/<rule_id>")
    def delete_rule(rule_id):
        relay.delete_rule(rule_id)
        return {"deleted": rule_id}

    @app.patch("/api/rules/<rule_id>/status")
    def update_rule_status(rule_id):
        return relay.set_enabled(rule_id, json_payload().get("enabled"))

    @app.route("/", methods=["GET", "POST"])
    def settings():
        error = None
        if request.method == "POST":
            if request.mimetype != "application/x-www-form-urlencoded":
                abort(415)
            if not hmac.compare_digest(request.form.get("csrf", "").encode(), csrf.encode()):
                abort(403)
            try:
                relay.save(request.form)
            except RelayError as exc:
                error = str(exc)
            except OSError:
                logging.error("无法持久化服务配置")
                error = "保存失败，请检查服务器数据目录"
            else:
                return redirect(url_for("settings", saved=1), code=303)
        with relay.condition:
            first_rule = next(iter(relay.rules.values()), None)
            values = asdict(first_rule["config"] if first_rule else Config("", "", ""))
            for key in SECRET_FIELDS:
                values.pop(key)
            for key in ("from_addresses", "subject_contains"):
                values[key] = "\n".join(values[key])
            enabled = first_rule["enabled"] if first_rule else False
            revision = relay.revision
            status = first_rule["status"] if first_rule else "待配置"
            last_success = first_rule["last_success"] if first_rule else ""
            configured = first_rule is not None
        if error and request.form.get("revision") == revision:
            values.update({key: request.form.get(key, "") for key in values})
            enabled = request.form.get("enabled") == "yes"
        return render_template(
            "settings.html", values=values, csrf=csrf, revision=revision,
            configured=configured, enabled=enabled, status=status, last_success=last_success,
            error=error, saved=request.method == "GET" and request.args.get("saved") == "1",
        ), 400 if error else 200

    return app


def main():
    parser = argparse.ArgumentParser(description="启动邮件转发管理服务")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8080)
    parser.add_argument("--data-dir", type=Path, default=Path("service-data"))
    args = parser.parse_args()
    username = os.environ.get("ADMIN_USER", "admin")
    password = os.environ.get("ADMIN_PASSWORD", "")
    if not username or ":" in username:
        parser.error("请使用有效的 ADMIN_USER")
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    args.data_dir.mkdir(parents=True, mode=0o700, exist_ok=True)
    with (args.data_dir / "relay.lock").open("a") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            parser.error("该数据目录已有一个服务在运行")
        try:
            relay = RelayService(args.data_dir)
        except (OSError, ValueError, KeyError, TypeError, RelayError) as exc:
            parser.error(f"无法读取已保存配置（{error_detail(exc)}）")
        app = create_app(relay, username, password)
        server = create_server(app, host=args.host, port=args.port, max_request_body_size=16 * 1024)

        def shutdown(signum, frame):
            raise KeyboardInterrupt

        signal.signal(signal.SIGTERM, shutdown)
        worker = Thread(target=relay.poll, name="mail-relay", daemon=True)
        worker.start()
        logging.info("管理服务监听 %s:%s", args.host, args.port)
        try:
            server.run()
        except KeyboardInterrupt:
            pass
        finally:
            relay.stop()
            server.close()
            worker.join(timeout=TIMEOUT + 2)


if __name__ == "__main__":
    main()
