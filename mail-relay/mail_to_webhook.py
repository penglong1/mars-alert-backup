#!/usr/bin/env python3
import argparse
import base64
import fcntl
import hashlib
import http.client
import imaplib
import json
import logging
import os
import re
import ssl
import tempfile
import time
from dataclasses import dataclass, field
from email import policy
from email.parser import BytesParser
from pathlib import Path
from urllib.parse import urlsplit


TIMEOUT = 20
PARSER = BytesParser(policy=policy.default)


class RelayError(Exception):
    pass


SYNC_ERRORS = (RelayError, OSError, imaplib.IMAP4.error, ValueError, KeyError)


def error_detail(exc):
    return str(exc) if isinstance(exc, RelayError) else type(exc).__name__


@dataclass
class Config:
    email: str
    client_password: str
    webhook_url: str
    imap_host: str = "imaphz.qiye.163.com"
    imap_port: int = 993
    folder: str = "INBOX"
    from_addresses: tuple = ()
    subject_contains: tuple = ()
    webhook_headers: dict = field(default_factory=dict)
    poll_seconds: int = 60
    start_from: str = "new"

    @classmethod
    def load(cls, path):
        return cls.from_mapping(json.loads(path.read_text(encoding="utf-8")))

    @classmethod
    def from_mapping(cls, data):
        if not isinstance(data, dict):
            raise RelayError("配置文件应为 JSON 对象")
        try:
            config = cls(**data)
        except TypeError:
            raise RelayError("配置字段不完整或含未知字段，请参照 config.example.json") from None
        for key in ("email", "client_password", "imap_host", "folder"):
            value = getattr(config, key)
            if not isinstance(value, str) or not value.strip() or any(c in value for c in "\r\n\0"):
                raise RelayError(f"请填写有效的 {key}")
        if not re.fullmatch(r"[^\s@]+@[^\s@]+", config.email, re.ASCII) or not config.email.isascii():
            raise RelayError("email 需要填写完整邮箱地址")
        for key in ("from_addresses", "subject_contains"):
            values = data.get(key, [])
            if not isinstance(values, list) or any(not isinstance(v, str) or not v.strip() for v in values):
                raise RelayError(f"{key} 应为非空字符串组成的数组，也可以留空数组")
            setattr(config, key, tuple(value.strip().casefold() for value in values))
        if not (config.from_addresses or config.subject_contains):
            raise RelayError("请至少配置一项发件人地址或主题筛选条件")
        if config.start_from not in ("new", "all"):
            raise RelayError("start_from 只能为 new 或 all")
        if type(config.imap_port) is not int or not 1 <= config.imap_port <= 65535:
            raise RelayError("imap_port 应为有效端口")
        if type(config.poll_seconds) is not int or config.poll_seconds < 1:
            raise RelayError("poll_seconds 应为正整数")
        try:
            url = urlsplit(config.webhook_url)
            valid_url = (
                url.scheme in ("http", "https") and url.hostname and not url.username
                and url.port != 0 and not url.fragment
                and config.webhook_url.isascii()
                and not any(c.isspace() or ord(c) < 32 for c in config.webhook_url)
            )
        except (ValueError, TypeError, AttributeError):
            valid_url = False
        if not valid_url:
            raise RelayError("请填写有效的 HTTP(S) webhook_url")
        headers = data.get("webhook_headers", {})
        if not isinstance(headers, dict):
            raise RelayError("webhook_headers 应为 JSON 对象")
        reserved = {"host", "content-length", "content-type", "idempotency-key", "transfer-encoding"}
        for name, value in headers.items():
            if (
                not re.fullmatch(r"[!#$%&'*+.\-^_`|~0-9A-Za-z]+", name)
                or name.lower() in reserved
                or not isinstance(value, str)
                or any(ord(c) < 32 or ord(c) > 126 for c in value)
            ):
                raise RelayError("webhook_headers 含无效或保留的请求头")
        config.webhook_headers = headers
        return config

    def mailbox_key(self):
        return [self.imap_host.lower(), self.imap_port, self.email, self.folder]


def imap_mailbox_name(folder):
    # IMAP4rev1 folder names encode non-ASCII runs with modified UTF-7.
    def encode(match):
        chunk = base64.b64encode(match[0].encode("utf-16-be")).decode("ascii")
        return "&" + chunk.rstrip("=").replace("/", ",") + "-"

    name = re.sub(r"[^\x20-\x7e]+", encode, folder.replace("&", "&-"))
    return '"' + name.replace("\\", "\\\\").replace('"', '\\"') + '"'


def fetch_message(mailbox, uid, section):
    status, data = mailbox.uid("FETCH", str(uid), f"(BODY.PEEK[{section}])")
    if status != "OK":
        raise RelayError(f"读取 IMAP 邮件失败，UID {uid}")
    if not data or data == [None]:
        return None  # The message may have been deleted since SEARCH.
    for item in data:
        if isinstance(item, tuple):
            return PARSER.parsebytes(item[1])
    raise RelayError(f"IMAP 返回的邮件内容不完整，UID {uid}")


def addresses(message, header):
    result = []
    for name, value in message.raw_items():
        if name.lower() != header.lower():
            continue
        try:
            field = message.policy.header_fetch_parse(name, value)
            result.extend(
                {"name": entry.display_name, "address": entry.addr_spec}
                for entry in field.addresses
                if entry.username and entry.domain
            )
        except (AttributeError, IndexError, ValueError):
            # Python 3.9's address parser can raise for malformed wire headers.
            logging.debug("无法解析邮件地址字段 %s", header)
    return result


def raw_header(message, header):
    for name, value in message.raw_items():
        if name.lower() == header.lower():
            return " ".join(value.splitlines())
    return ""


def matches(message, config):
    if config.from_addresses and not any(
        sender["address"].casefold() in config.from_addresses for sender in addresses(message, "From")
    ):
        return False
    subject = str(message.get("Subject", "")).casefold()
    return not config.subject_contains or any(value in subject for value in config.subject_contains)


def body_content(message, kind):
    part = message.get_body(preferencelist=(kind,))
    if part is None:
        return ""
    try:
        return part.get_content()
    except (LookupError, UnicodeError):
        return (part.get_payload(decode=True) or b"").decode("utf-8", errors="replace")


def event_payload(config, uidvalidity, uid, message):
    identity = json.dumps([*config.mailbox_key(), uidvalidity, uid], separators=(",", ":"))
    attachments = [
        {"filename": part.get_filename(), "content_type": part.get_content_type()}
        for part in message.walk()
        if part.is_attachment() or part.get_filename() is not None
    ]
    return {
        "id": hashlib.sha256(identity.encode("utf-8")).hexdigest(),
        "folder": config.folder,
        "uid": uid,
        "message_id": raw_header(message, "Message-ID"),
        "from": addresses(message, "From"),
        "to": addresses(message, "To"),
        "cc": addresses(message, "Cc"),
        "subject": str(message.get("Subject", "")),
        "date": raw_header(message, "Date"),
        "text": body_content(message, "plain"),
        "html": body_content(message, "html"),
        "attachments": attachments,
    }


def deliver(config, event):
    url = urlsplit(config.webhook_url)
    is_wecom = url.hostname and url.hostname.casefold() == "qyapi.weixin.qq.com"
    connection_class = http.client.HTTPSConnection if url.scheme == "https" else http.client.HTTPConnection
    connection = connection_class(url.hostname, url.port, timeout=TIMEOUT)
    target = url.path or "/"
    if url.query:
        target += "?" + url.query
    headers = {
        **config.webhook_headers,
        "Content-Type": "application/json; charset=utf-8",
        "Idempotency-Key": event["id"],
    }
    payload = event
    if is_wecom:
        sender = ", ".join(
            item["address"] for item in event["from"] if item.get("address")
        ) or "未知发件人"
        content = "\n".join(
            [
                "邮件转发",
                f"主题：{event['subject'] or '(无主题)'}",
                f"发件人：{sender}",
                f"时间：{event['date']}",
                "",
                event["text"] or event["html"] or "(无正文)",
            ]
        )
        content = content.encode("utf-8")[:4000].decode("utf-8", errors="ignore")
        payload = {"msgtype": "text", "text": {"content": content}}
    try:
        body = json.dumps(payload, ensure_ascii=False).encode("utf-8", errors="backslashreplace")
        connection.request("POST", target, body=body, headers=headers)
        with connection.getresponse() as response:
            response_body = response.read(65536)
            if not 200 <= response.status < 300:
                raise RelayError(f"Webhook 返回 HTTP {response.status}，UID {event['uid']}")
            if is_wecom:
                try:
                    result = json.loads(response_body.decode("utf-8"))
                except (UnicodeDecodeError, ValueError):
                    raise RelayError(f"企业微信 Webhook 返回了无法解析的响应，UID {event['uid']}")
                if result.get("errcode") != 0:
                    message = result.get("errmsg") or "未知错误"
                    raise RelayError(f"企业微信 Webhook 拒绝消息（{message}），UID {event['uid']}")
    except (OSError, http.client.HTTPException) as exc:
        raise RelayError(f"Webhook 请求失败（{type(exc).__name__}），UID {event['uid']}") from None
    finally:
        connection.close()


def write_json(path, data):
    with tempfile.NamedTemporaryFile(mode="w", encoding="utf-8", dir=path.parent, delete=False) as file:
        tmp = Path(file.name)
        try:
            json.dump(data, file, ensure_ascii=False)
            file.flush()
            os.fsync(file.fileno())
            os.replace(tmp, path)
        finally:
            tmp.unlink(missing_ok=True)


def save_state(path, config, validity, uid):
    write_json(path, {"mailbox": config.mailbox_key(), "uidvalidity": validity, "last_uid": uid})


def mailbox_number(mailbox, name):
    _, values = mailbox.response(name)
    if not values or not values[-1] or not values[-1].isdigit() or int(values[-1]) < 1:
        raise RelayError(f"IMAP 服务器未返回有效的 {name}")
    return int(values[-1])


def synchronize(config, state_path, dry_run, cancelled=lambda: False):
    state = None
    if not dry_run and state_path.exists():
        state = json.loads(state_path.read_text(encoding="utf-8"))
        if (
            not isinstance(state, dict)
            or type(state.get("uidvalidity")) is not int
            or type(state.get("last_uid")) is not int
            or state["uidvalidity"] < 1
            or state["last_uid"] < 0
        ):
            raise RelayError("本地状态文件格式无效")
        if state.get("mailbox") != config.mailbox_key():
            raise RelayError("状态文件对应其他邮箱或文件夹。请使用另一个配置文件路径")
    with imaplib.IMAP4_SSL(
        config.imap_host, config.imap_port, ssl_context=ssl.create_default_context(), timeout=TIMEOUT
    ) as mailbox:
        try:
            # Quote both arguments. LOGIN credentials are sent inside the TLS channel.
            user = '"' + config.email.replace("\\", "\\\\").replace('"', '\\"') + '"'
            mailbox.login(user, config.client_password)
        except imaplib.IMAP4.error:
            raise RelayError("IMAP 登录失败，请检查邮箱地址、客户端授权码及 IMAP 权限") from None
        if "ID" in mailbox.capabilities:
            status, _ = mailbox.xatom("ID", '("name" "mail-to-webhook" "version" "1.0")')
            if status != "OK":
                raise RelayError("IMAP 服务器拒绝客户端 ID")
        status, _ = mailbox.select(imap_mailbox_name(config.folder), readonly=True)
        if status != "OK":
            raise RelayError("IMAP 无法打开指定文件夹，请检查文件夹名称及客户端权限")
        validity = mailbox_number(mailbox, "UIDVALIDITY")
        upper = mailbox_number(mailbox, "UIDNEXT") - 1
        if cancelled():
            return
        last_uid = 0
        if state and state["uidvalidity"] == validity:
            last_uid = state["last_uid"]
        elif state:
            logging.warning("邮箱 UIDVALIDITY 已变化，将重新扫描当前文件夹")
        elif not dry_run and config.start_from == "new":
            save_state(state_path, config, validity, upper)
            logging.info("已记录首次启动位置，开始等待新邮件")
            return
        if last_uid >= upper:
            return
        status, data = mailbox.uid("SEARCH", None, "UID", f"{last_uid + 1}:{upper}")
        if status != "OK" or not data or data[0] is None:
            raise RelayError("IMAP 搜索邮件失败")
        uids = sorted({int(value) for value in data[0].split()})
        for uid in uids:
            if cancelled():
                return
            if not last_uid < uid <= upper:
                continue
            headers = fetch_message(mailbox, uid, "HEADER.FIELDS (FROM SUBJECT)")
            if headers is None or not matches(headers, config):
                continue
            if dry_run:
                print(json.dumps(
                    {"uid": uid, "from": addresses(headers, "From"), "subject": str(headers.get("Subject", ""))},
                    ensure_ascii=False,
                ))
                continue
            message = fetch_message(mailbox, uid, "")
            if cancelled():
                return
            if message is not None:
                deliver(config, event_payload(config, validity, uid, message))
                save_state(state_path, config, validity, uid)
                logging.info("已转发邮件 UID %s", uid)
        if not dry_run and not cancelled():
            save_state(state_path, config, validity, upper)


def run(config, state_path, args):
    delay = config.poll_seconds
    while True:
        try:
            synchronize(config, state_path, args.dry_run)
            delay = config.poll_seconds
        except SYNC_ERRORS as exc:
            logging.error("%s", error_detail(exc))
            if args.once or args.dry_run:
                return 1
            logging.info("%s 秒后重试", delay)
            time.sleep(delay)
            delay = max(config.poll_seconds, min(delay * 2, 300))
            continue
        if args.once or args.dry_run:
            return 0
        time.sleep(config.poll_seconds)


def main():
    parser = argparse.ArgumentParser(description="将网易企业邮箱中的指定邮件转发到 Webhook")
    parser.add_argument("--config", type=Path, default=Path("config.local.json"), help="配置文件路径")
    mode = parser.add_mutually_exclusive_group()
    mode.add_argument("--once", action="store_true", help="轮询一次")
    mode.add_argument("--dry-run", action="store_true", help="预览当前文件夹中命中的邮件头")
    args = parser.parse_args()
    logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s %(message)s")
    path = args.config.expanduser().resolve()
    try:
        config = Config.load(path)
    except (OSError, ValueError, RelayError) as exc:
        parser.error(f"无法读取 {path}（{exc}）")
    state_path = path.with_suffix(".state.json")
    try:
        if args.dry_run:
            return run(config, state_path, args)
        with state_path.with_suffix(".json.lock").open("a") as lock:
            try:
                fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
            except BlockingIOError:
                parser.error("该配置已有转发进程在运行")
            logging.info("开始轮询 IMAP，间隔 %s 秒", config.poll_seconds)
            return run(config, state_path, args)
    except KeyboardInterrupt:
        return 0
    except OSError as exc:
        logging.error("无法打开状态锁（%s）", exc)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
