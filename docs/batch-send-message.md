# Proposal：模型通知批量发送 `batchsendMessage`

## 背景

第三方现在对每个客户循环调用：

`POST https://ts.qiniu.io/api/mars_alert/qq/sendMessage`

```json
{
  "uid": "123456789",
  "message": "【模型上新】..."
}
```

mars-alert 用这个 UID 查 `qq_groups` 里的非内部群（群名不含「内」、排除微信 `@chatroom`），群号补成 `R:<群号>`，丢进 `SEND_MESSAGE_EXECUTOR`，再调 tsbot 那台 Windows 上的 wecom-svr：

`POST /api/v1/group/sendMessage`

```json
{ "groupIDs": ["R:..."], "message": "..." }
```

wecom-svr 按群各进一单 UI 队列，FIFO 串行打开群发送。接口立刻返回「任务已经提交」，不等发完。

这条路不知道中台里已经配好的群号和 webhook。批量通知仍要调用方自己循环 UID。

现有单 UID 接口保持不变。

## 新接口

`POST https://ts.qiniu.io/api/mars_alert/qq/batchsendMessage`

调用方决定这次发哪些人。服务端不固定拉某一个节点，避免每次都把大客户群全部发出去。

```json
{
  "uids": ["123456789", "1380432151"],
  "message": "【模型上新】...",
  "type": "updatemodel",
  "name": "内部测试"
}
```

| 字段 | 必填 | 说明 |
| --- | --- | --- |
| `message` | 是 | 通知正文，webhook 和群消息用同一份 |
| `type` | 是 | `updatemodel` 或 `updatemodeltoka` |
| `uids` | 视组合而定 | 产品通知里的客户 UID。去空白、去重。单次最多 200 个 |
| `name` | 视组合而定 | 中台节点名称，对应 `GET /api/middle-platform-contacts?name=`。由调用方传入，不写死 |

允许的组合：

| 组合 | 请求 | 发送范围 |
| --- | --- | --- |
| 1 | `{uids, message, type:updatemodel}` | 只按 UID 反查群，不拉节点名单 |
| 2 | `{message, type:updatemodel, name}` | 只发这个节点的名单，`uids` 可以为空 |
| 3 | `{uids, message, type:updatemodel, name}` | 节点名单和 UID 反查结果做并集，按群号去重 |
| 4 | `{uids, message, type:updatemodeltoka}` | 忽略 `name`，按 UID 发送，并额外补查节点 `ka` |

`message` 为空，或 `type` 不是上面两个值，返回 `code=1`，不发送。

`updatemodel` 时，`uids` 和 `name` 不能同时为空。只传 `uids` 时不拉任何节点。只传 `name` 时不按 UID 反查。

`updatemodeltoka` 时必须有 `uids`。即使请求里带了 `name`，也按节点 `ka` 补名单，不按传入的 `name` 查。

测试 `uids` 和 `name` 互补时，用测试节点，例如：

```json
{
  "uids": ["123"],
  "message": "通知",
  "type": "updatemodel",
  "name": "内部测试"
}
```

不要用 `ka` 或大客户节点做这种试发。

## 发送集合是并集

只有这次请求实际拉了节点名单时，才做并集。没有拉名单时，发送集合就是这些 UID 反查到的群。

拉了名单之后：

- 节点 `groups` 里每个非空 `group_no` 都要发，哪怕这条没有 UID，或 UID 是 `0`
- 产品 UID 已经出现在这些 `groups[].uid` 里的，不再反查
- 只有产品 UID 不在这份 UID 集合里，才走原来的 `getExternalGroupsByUid`
- 反查得到的群号如果已经在名单的 `group_no` 里，不额外发送
- 比对前两边都收成 `R:<群号>`，同一个群只发一次

一个群可以挂若干个 UID，一个 UID 也可以对应若干个群。发送按群号，不按 UID 各发一条。

webhook 不参与这个并集，也不代替群消息。名单里返回的 webhook 全部额外发一遍。某个客户既有 webhook 又有指定群时，两个都发。没有拉节点名单时，没有 webhook。

## 处理顺序

接口仍然马上返回「已受理」。真正发送放进和 `sendMessage` 相同的 `SEND_MESSAGE_EXECUTOR`，保证和单 UID 发送共用一条队列，不会两路同时抢 tsbot 界面。

队列里的一单按这个顺序做：

### 1. 按需拉中台名单

只有这次要查节点时才拉：

`GET https://ts.qiniu.io/api/middle-platform-contacts?name=<节点名>`

`updatemodel` 用请求里的 `name`。`updatemodeltoka` 用 `ka`。请求带现有 `ts.qiniu.io` Bearer，和 currentsale / currentrank 同一套。Token 不写进文档和日志。

响应当前是：

```json
{
  "groups": [
    {
      "group_no": "1234567890123456",
      "group_name": "某客户群",
      "uid": ["123456789"],
      "nickname": ["张三"]
    }
  ],
  "webhooks": [
    {
      "uid": "123456789",
      "name": "客户飞书",
      "type": "webhook",
      "address": "https://..."
    }
  ]
}
```

这一步失败（非 2xx、超时、节点不存在）则整单失败，不退回旧的按 UID 查群。名单没拿到时不能漏发节点里的群，也不能在名单未知时改走全量外部群。

没有指定节点、也不是 `updatemodeltoka` 时，跳过这一步。

设计以这个接口的返回为准，不另查一套名单。覆盖判断只看返回里的 `groups[].uid`，发送只看 `group_no`。

### 2. 额外发 webhook

有节点名单时，`webhooks` 全发，不按外部 `uids` 过滤。地址去重，同一个地址只发一次。正文就是 `message`。

返回里的 `type` 都是 `webhook`，不区分平台。按地址域名分：

| 域名 | 平台 | 请求体 |
| --- | --- | --- |
| `open.feishu.cn` | 飞书 | `{"msg_type":"text","content":{"text": message}}` |
| `oapi.dingtalk.com` | 钉钉 | `{"msgtype":"text","text":{"content": message}}` |
| `kim-robot.kwaitalk.com` | Kim | `{"msgtype":"text","text":{"content": message}}` |

飞书的字段名和另外两家不一样，不能用企业微信那套 `msgtype`。钉钉和 Kim 的文本格式相同，仍然按域名分开，不混成一个发送函数。

认不出的域名记日志并跳过，不把企业微信的请求体发过去。失败不阻断后面的群消息。钉钉若开了加签，名单里没有 secret，这一版按不加签发送，失败只记日志。

webhook 全部尝试完，再开始群消息。

### 3. 节点名单：按群号直接发

发送对象是 `groups` 里的全部非空 `group_no`，不是「先抽出 UID，再只发能对上 UID 的群」。没有 UID 的群号一样发。

群号收成 `R:<群号>`；`@chatroom` 丢弃。同一个群号只发一次。

节点 UID = 这些群的 `uid` 数组里出现过的正整数 UID。后面只用它判断外部 UID 是否已经覆盖，不用它决定哪条群发、哪条不发。

### 4. 只有不在列表里的产品 UID 才反查

没有节点名单时，每个产品 UID 都反查。有节点名单时，用外部 `uids` 减去节点 UID。落在节点 UID 里的不做这一步。只在 webhook、不在 `groups[].uid` 里的 UID 也不算已有指定群。

对需要反查的 UID 调用现在的查群逻辑 `qqGroupDao.getExternalGroupsByUid`：

- `qq` 非空
- 不是 `@chatroom`
- 群名不含「内」

得到的群号转成 `R:<群号>` 后，先和列表里的 `group_no` 比。已经在列表里的群号不额外发送。一个群关联若干个 UID，或一个 UID 关联若干个群，都按群号去重，同一个群只进队列一次。

去重发生在发送之前，不是发完再发现重复。节点群和反查补出来的群放进同一个群号集合，集合里已有的不再加入。

UID 反查失败则整单停止，不再发送后面的群。

### 5. 群号怎么找到目标群并发送

群号用来在本机企微库里找到这一行会话，真正打开群时用的是这一行上的群名。

1. 把群号收成 `R:<群号>`。已经带 `R:` 的保持原样，纯数字就补上前缀。不是 `R:` 加数字的，直接失败。
2. 刷新并读取本机 `session.db`。群会话的 `conversation_table.id` 就是 `R:<群号>`。用这个 id 精确取一行，同时拿到群名 `name` 和本机序号 `con_numeric_id`。库里没有这一行，说明当前登录的 tsbot 不在这个群里，不发送。
3. 打开群时按群名搜，不按群号搜。客户端搜索框认的是显示名。用第 2 步拿到的群名打开会话，并核对顶栏是不是这个群。群名偶发为空或写成 `R:...` 时，这条路打不开，会失败。
4. 发送前先查这个群的当前成员。`nickname` 对得上群成员显示名或群昵称的，才 @ 这个人。对不上的，说明人已经不在群里，不再 @。
5. 顶栏对上之后，在输入框里发出正文。还有人要 @ 时，这一条里带上真实 @。没有人要 @ 时，只发原来的 `message`。每个群只发一次。发完后再回本地消息库核对是否落库；界面已经发出但库还没刷到时，结果仍算发送成功，只带一条警告。

`con_numeric_id` 只是本机内部序号，给打开后的发送函数定位用。对外定位群的键是 `R:<群号>`，不是这个序号。

### 6. 群消息一个一个发，间隔 1000–3000 毫秒

每个群只发一条。群与群之间必须等上一条发完，再随机等待 `1000` 到 `3000` 毫秒（含两端，精确到毫秒），然后发下一个群。不能一次把多个群号交给 `group/sendMessage`，那条路会连续发完，中间没有这层间隔。间隔用来降低被企微限制的风险。

`nickname` 不为空时，先检查这个人还在不在这个群里。在群里，这一条消息里带上真实 @，不是先发正文再补一条 @。不在群里，不再 @ 这个人，只发原来的 `message`。不规定必须改走别的发送接口，只要这个群最终收到的是一条消息。

`groups[].nickname` 里非空的名字就是候选 @ 对象。名字为空的群，这条消息不带 @。反查补出来的群没有这份 nickname，这条消息不 @。一个群有多个 nickname 时，只 @ 仍在群里的那些人。

每个群单独调一次 `POST /api/v1/group/sendMessage`，`groupIDs` 里只放这一个 `R:<群号>`。有仍在群里的 nickname 时，同一条请求带上这些名字，正文里完成真实 @。

当前单 UID `sendMessage` 没有这层毫秒间隔，这一版也不改它。某一群发送失败记日志并继续后面的群；失败的群发完后同样等待 1000–3000 毫秒。

webhook 不走这套 @，也不走这层群消息间隔。企业微信机器人的 `<@userid>` 对不上群里的显示名。

## 返回

受理成功：

```json
{
  "code": 0,
  "accepted": true,
  "msg": "任务已经提交，请耐心等待",
  "message": "任务已经提交，请耐心等待",
  "uids": ["123456789", "1380432151"],
  "type": "updatemodel",
  "audience": "内部测试"
}
```

只按 UID 发送、没有拉节点时，`audience` 为空。`updatemodeltoka` 时 `audience` 为 `ka`。

受理时还拿不到中台拆分结果，因为拉取发生在队列里。拆分打在日志里：节点名、webhook 条数、节点 UID 数、只走反查的 UID、并集后的群数、每个群的发送结果。

参数错误或入队前就能判定的失败：

```json
{ "code": 1, "msg": "message 不能为空" }
```

## 不在这一版做的

- 不改 `POST /api/mars_alert/qq/sendMessage`。
- 不把 webhook 失败或单个群失败当成整批失败。
- 不因为 @ 失败再给同一个群重发一条去掉 @ 的消息。
- 不在 mars 的「模型上下线通知」页面改调用方式。第三方切到新接口即可。
- 不在请求没指定节点、也不是 `updatemodeltoka` 时，默认去拉大客户名单。
