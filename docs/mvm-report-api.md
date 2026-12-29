# MVM 定时报告配置

接口由 Mars 站点代理调用，沿用现有站点的访问控制。响应沿用 `ok` / `data` / `message` 格式；业务错误返回 `{"ok":false,"message":"..."}`，HTTP 状态为 200。参数缺失等 Spring 参数绑定错误可返回 HTTP 400。

| 操作 | 请求 | 响应 data |
| --- | --- | --- |
| 列表 | `GET /api/mars_alert/mvm/report-configs` | 所有配置，ID 降序；空列表为 `[]` |
| 详情 | `GET /api/mars_alert/mvm/report-config?id=12` | 指定配置；不存在返回业务错误 |
| 新增 | `POST /api/mars_alert/mvm/report-config`，请求体不传 `id` | 保存后的配置，包含自增 `id` |
| 修改 | 同上，请求体传入已有 `id` | 保存后的配置；不存在时不会新增 |
| 删除 | `DELETE /api/mars_alert/mvm/report-config?id=12` | `{"id":12}`；重复删除返回不存在 |

示例请求体：

```json
{
  "uid": "1383561532",
  "webhooks": ["https://example.com/report-webhook"],
  "tags": ["ttft-avg", "ttft-p95", "tpm", "tps", "rpm", "err_code", "200_rate", "hit_rate"],
  "extend": false,
  "time": "09:00",
  "topn": 5,
  "enabled": false
}
```

修改时传入 `id` 正整数及完整配置。`webhook` 数组别名继续兼容，响应同时包含 `webhook` 和 `webhooks`。`uid`、非空通知地址和至少一个支持的 `tags` 为必填；`time` 默认 `09:00`，`extend` 和 `enabled` 默认 `false`，`topn` 默认 5，范围 1 至 100。相同 UID 可以创建多条报告。

兼容原接口：未传 `id` 的 GET 仍读取 ID 1；如不存在则返回未保存的默认配置（`id:0`）。新前端通过列表和显式 ID 读取报告。

每条配置按北京时间独立调度，统计前一天。数据库中的 `last_sent_date` 使用 `1970-01-01` 表示尚未领取，接口返回时转换为空值；它用于按报告 ID 防重复。发送失败仍保留该日期，并在发送记录中记录失败原因。删除配置会阻止后续调度，已在发送中的任务可能完成。编辑保留此前发送记录。

报告先按全天输入和输出 Token 总消耗量选择 TopN 模型，再把时间拆成 6 小时窗口查询并在应用层合并分钟桶，避免单次 Elasticsearch 聚合超过 `search.max_buckets`。`err_code` 图只展示非 200 状态码；`200_rate` 使用汇总的 200 请求数/总请求数；`hit_rate` 使用汇总的缓存 Token/输入 Token，不对分钟百分比做平均。

`tps` 表示输出 Token 速率，按 `completion_tokens * 1000 / latency_avg` 计算，其中 `latency_avg` 单位为毫秒。

发送时，趋势图会转为 JPEG 上传到七牛华南 `maas-report` 空间，文字与图片 URL 会合并生成 HTML；Webhook 只发送 HTML 地址。正式环境从全局配置 `params.report.ak`、`params.report.sk` 读取七牛凭证。

生成的数据和图表保存在 `logs/mvm/report-<id>/`，同 UID 的不同报告互不覆盖。

报告模块只有两张表，对应两个 SQL 文件：配置表执行 `sql/mvm_report.sql`，发送记录表执行 `sql/mvm_report_records.sql`。每个文件均包含对应表的建表和旧结构升级语句；首次安装、旧版升级都执行这两个文件，保留已有数据。请勿通过启动应用连接正式数据库验证 CRUD。

回归测试：`mvn test`。控制器测试使用内存 DAO，调度测试使用固定时间和替代发送服务，不连接业务库、不触发通知。


发送记录（新增）：

`GET /api/mars_alert/mvm/report-records?uid=&status=&report_id=&page=1&page_size=20`，返回 `{ok:true,data:{items:[],total:0,page:1,page_size:20}}`。状态为 `running`、`success`、`failed`；可按单个 UID、报告 ID 和状态筛选，page_size 范围 1–100。

每条记录包含 `id`、`report_id`、`uid`、`report_date`、`scheduled_time`、`status`、`failure_stage`、`failure_reason`、`fetch_attempts`、`fetch_errors`、`webhook_results`、`model_count`、`started_at`、`finished_at`。时间采用北京时间；通知地址在记录中隐藏 query/key。记录没有关联删除，报告配置删除后仍可查看历史。

`DATA_FETCH_FAILED` = 数据拉取失败；`WEBHOOK_FAILED` = 一个或多个通知地址失败；`ANALYSIS_FAILED` = 大模型分析失败；`DATA_PROCESSING_FAILED` = 数据解析失败；`RENDER_FAILED` = 趋势图生成失败；`STORAGE_FAILED` = 文件保存失败；`CONFIG_FAILED` = 配置错误；`INTERNAL_ERROR` = 其他异常。

查询重试：每组数据首次失败后额外重试3次，最多4轮，间隔1/2/3秒；一轮包含指标和Token缓存查询，两者都必须成功。HTTP错误、超时、返回错误JSON、缺失聚合、失败分片均视为失败。全部失败不发送通知，结束记录为失败。扩展分析需要三日数据时使用同样规则，因此累计查询轮数可能超过4。企业微信通知只发送一次，校验HTTP状态及errcode，每个地址和失败图表序号均记录。部分地址失败时总体为失败，成功地址仍保留成功明细。

每日领取与 running 记录在同一数据库事务中创建；任一写入失败均回滚且不发通知。最终失败会保留发送记录，本日不自动重新创建一次完整发送。进程崩溃后的 running 记录恢复不在本次重试机制范围内。本地另保存 `logs/mvm/report-<id>/send-<recordId>.json`；若最终数据库写入失败，该凭据可用于核对，列表可能仍显示发送中。

新增页面 `/tamtickets/report-records`，入口位于 maas定时报告配置页和大客户导航。启动新代码前按上述说明执行两个 SQL 文件。旧 OTPS 标签读取时会被忽略，新配置不再支持该标签。
