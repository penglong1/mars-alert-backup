# 邮件转发

按发件人和主题筛选网易企业邮箱邮件，转发到企业微信群机器人或其他 Webhook。每条规则可独立编辑、启停和轮询，使用各自的 IMAP UID 保存进度。

## 本地启动

在本目录运行以下命令。需要 Python 3.9 或更高版本。

```sh
python3 -m venv .venv
.venv/bin/python -m pip install -r requirements.txt
.venv/bin/python service.py
```

也可以执行 `docker compose up -d --build`。邮件转发是独立服务，Compose 只负责启动它自己的容器和数据卷。服务默认绑定宿主机 `127.0.0.1:8080`，也可以通过 `ADMIN_PORT` 修改。Python 进程默认使用 `service-data/`，Compose 使用 `relay-data` 卷。

启动 Mars 的 website 开发服务后，打开「大客户 → 邮件转发」或直接访问 `/tamtickets/mail-relay`。生产 Mars 和 Mars Alert 通过 `MAIL_RELAY_URL` 访问这个独立服务。默认本地访问无需用户名和密码，管理端口应绑定在宿主机环回地址。

邮箱需开启 IMAP 并生成客户端授权码。至少填写一项发件地址或主题关键词。两类条件同时填写时，邮件必须同时匹配。首次运行默认只处理新邮件，也可以在规则设置里选择回溯。

如果要沿用旧本地配置和进度，先停止旧进程，然后用 `--data-dir` 指向原数据目录。旧单条规则和原有进度会自动识别。服务运行位置与源码目录无关。

## Mars 开发代理接口

| 方法 | 路径 | 用途 |
| --- | --- | --- |
| GET | `/api/rules` | 列出规则和轮询状态 |
| POST | `/api/rules` | 新增 |
| PUT | `/api/rules/<id>` | 编辑 |
| PATCH | `/api/rules/<id>/status` | 启停 |
| DELETE | `/api/rules/<id>` | 删除 |

新增和编辑请求体包含 `name`、`enabled` 和 `mail`。`mail` 字段参照 [config.example.json](config.example.json)。编辑时留空的授权码和 Webhook 地址沿用原值。附加请求头省略时沿用原值，传 `{}` 时清空。接口响应省略这些敏感字段。

如在本地开发环境启用令牌认证，设置 `MAIL_RELAY_REQUIRE_AUTH=true`，并为服务与 Mars 的 Vite 进程设置同一个 `MAIL_RELAY_API_TOKEN`。


### 生产部署

在独立服务节点部署本目录并执行 `docker compose up -d --build`。Compose 默认只发布到邮件转发节点的环回地址。跨节点部署时，通过内网入口转发到该端口，并在邮件转发服务设置 `MAIL_RELAY_REQUIRE_AUTH=true` 和 `MAIL_RELAY_API_TOKEN`。Mars Alert 的运行环境使用内网入口地址和同一个令牌。

Mars Alert 的发布包也可以把本目录作为同机独立进程部署。发布脚本会在 Mars Alert 包目录下创建独立 Python 虚拟环境，使用 qdesk 的 Python 3.11 运行时安装本目录的依赖，并由 Supervisor 监听 `127.0.0.1:18080`。规则数据保存在 `/home/qboxserver/mail-relay-data`，不会放入可替换的 JAR 文件目录。安装脚本会在部署阶段把生成的 Mars Alert Supervisor 配置补充为包含这两个进程的配置。

```sh
MAIL_RELAY_URL=https://mail-relay.internal
MAIL_RELAY_API_TOKEN=与邮件服务相同的令牌
```

从 Mars Alert 的运行环境访问 `$MAIL_RELAY_URL/healthz`，预期返回 `{"status":"ok"}`。再携带 `X-Relay-Token` 请求 `$MAIL_RELAY_URL/api/rules`，预期返回含 `rules` 数组的 JSON，即使没有规则也应返回 `{"rules":[]}`。最后从 Mars 页面保存一条规则，确认新增返回 `201` 和规则 ID，列表刷新后能读到同一个 ID。
