package com.mars.sub2api;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;

/**
 * sub2api 容量充足账号数量统计服务
 *
 * 每 5 分钟统计两个平台中容量足够的账号数量。
 * 容量足够判定：five_hour 和 seven_day 的 utilization 均在 95% 及以下。
 * 不同步到数据库，仅输出日志供监控系统采集。
 */
@Service
public class Sub2ApiCapacityCountService {

    private static final Logger logger = LoggerFactory.getLogger(Sub2ApiCapacityCountService.class);

    /** 请求超时时间（毫秒） */
    private static final int CONNECT_TIMEOUT = 10000;
    private static final int SOCKET_TIMEOUT = 30000;

    /** 容量足够小于等于此值时告警 */
    private static final int SUFFICIENT_ALERT_THRESHOLD = 10;

    /** 企业微信机器人 webhook 地址（容量不足时告警） */
    private static final String WECHAT_WEBHOOK_URL =
            "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=c650bf2c-ebe5-4ede-9ef2-c6c0026829ca";

    /** 四个平台的配置 */
    private static final Sub2ApiMonitorConfig[] PLATFORMS = new Sub2ApiMonitorConfig[]{
            new Sub2ApiMonitorConfig(
                    "1号池",
                    "https://qn-codex.tapsvc.com/api/v1/auth/login",
                    "https://qn-codex.tapsvc.com/api/v1/admin/accounts?page=1&page_size=100&sort_by=name&sort_order=asc",
                    "admin@sub2api.local",
                    "LxOrtT8xTVcBtBd8"
            ),
            new Sub2ApiMonitorConfig(
                    "2号池-8002",
                    "https://qn-codex.tapsvc.com:8002/api/v1/auth/login",
                    "https://qn-codex.tapsvc.com:8002/api/v1/admin/accounts?page=1&page_size=100&sort_by=name&sort_order=asc",
                    "admin@sub2api.local",
                    "wmQd0UzDuu8jCVny"
            ),
            new Sub2ApiMonitorConfig(
                    "3号池-8003",
                    "https://qn-codex.tapsvc.com:8003/api/v1/auth/login",
                    "https://qn-codex.tapsvc.com:8003/api/v1/admin/accounts?page=1&page_size=100&sort_by=name&sort_order=asc",
                    "admin@sub2api.local",
                    "1Fsnj48Knrybgu5xgw5Y"
            ),
            new Sub2ApiMonitorConfig(
                    "4号池-8004",
                    "https://qn-codex.tapsvc.com:8004/api/v1/auth/login",
                    "https://qn-codex.tapsvc.com:8004/api/v1/admin/accounts?page=1&page_size=100&sort_by=name&sort_order=asc",
                    "admin@sub2api.local",
                    "G50UMgoZZk4dVEAbH2Lm"
            )
    };

    /**
     * 统计所有平台的容量充足账号数量
     */
    public void countAllPlatforms() {
        for (Sub2ApiMonitorConfig platform : PLATFORMS) {
            try {
                countSinglePlatform(platform);
            } catch (Exception e) {
                logger.error("[sub2api容量统计] 平台 {} 统计异常: {}", platform.getName(), e.getMessage(), e);
            }
        }
    }

    /**
     * 统计单个平台中容量充足的账号数
     */
    private void countSinglePlatform(Sub2ApiMonitorConfig platform) throws Exception {
        logger.info("[sub2api容量统计] 开始统计平台: {}", platform.getName());

        // 1. 登录获取 token
        String accessToken = login(platform);
        if (accessToken == null) {
            logger.warn("[sub2api容量统计] 平台 {} 登录失败，无法统计", platform.getName());
            return;
        }

        // 2. 获取所有账号列表
        JSONArray accounts = fetchAllAccounts(platform, accessToken);
        if (accounts == null || accounts.isEmpty()) {
            logger.info("[sub2api容量统计] 平台 {} 没有账号数据", platform.getName());
            return;
        }

        // 3. 遍历统计
        int totalCount = accounts.size();
        int sufficientCount = 0;   // 容量足够（5hours ≤ 95% 且 7days ≤ 95%）
        int insufficientCount = 0; // 容量不足（任一 > 95% 或 status=error）
        int unknownCount = 0;      // 查询失败

        for (int i = 0; i < accounts.size(); i++) {
            JSONObject account = accounts.getJSONObject(i);
            String accountName = account.optString("name", "unknown");
            int accountId = account.optInt("id", -1);
            String status = account.optString("status", "");

            // 状态为 error 的账号直接算容量不足，跳过 usage 查询
            if ("error".equals(status)) {
                insufficientCount++;
                logger.debug("[sub2api容量统计] 平台 {} 账号 {} (id={}) 状态为 error，容量不足",
                        platform.getName(), accountName, accountId);
                continue;
            }

            try {
                JSONObject usageData = getAccountUsageData(platform, accessToken, accountId, accountName);
                int fiveHourUtil = extractUtilization(usageData, "five_hour");
                int sevenDayUtil = extractUtilization(usageData, "seven_day");

                if (fiveHourUtil <= 95 && sevenDayUtil <= 95) {
                    sufficientCount++;
                } else {
                    insufficientCount++;
                    logger.debug("[sub2api容量统计] 平台 {} 账号 {} (id={}) 容量不足: five_hour={}%, seven_day={}%",
                            platform.getName(), accountName, accountId, fiveHourUtil, sevenDayUtil);
                }
            } catch (Exception e) {
                unknownCount++;
                logger.debug("[sub2api容量统计] 平台 {} 账号 {} (id={}) 查询使用率失败: {}",
                        platform.getName(), accountName, accountId, e.getMessage());
            }
        }

        // 4. 输出统计结果
        logger.info("[sub2api容量统计] 平台 {} 统计完成: 总账号={}, 容量足够={}, 容量不足={}, 查询失败={}",
                platform.getName(), totalCount, sufficientCount, insufficientCount, unknownCount);

        // 5. 容量足够 <= 3 时告警到企业微信群
        if (sufficientCount <= SUFFICIENT_ALERT_THRESHOLD) {
            if (!Sub2ApiAlertSwitch.isEnabled()) {
                logger.info("[sub2api容量统计] 告警已关闭，跳过平台 {} 的容量告警", platform.getName());
                return;
            }
            String alertMsg = buildAlertMessage(platform, totalCount, sufficientCount, insufficientCount, unknownCount);
            try {
                sendWechatAlert(alertMsg);
                logger.info("[sub2api容量统计] 平台 {} 容量告警已发送（容量足够={} <= {}）",
                        platform.getName(), sufficientCount, SUFFICIENT_ALERT_THRESHOLD);
            } catch (Exception e) {
                logger.error("[sub2api容量统计] 平台 {} 发送企业微信告警失败: {}", platform.getName(), e.getMessage(), e);
            }
        }
    }

    // ---------------- 告警方法 ----------------

    private String buildAlertMessage(Sub2ApiMonitorConfig platform, int totalCount,
                                                                   int sufficientCount, int insufficientCount, int unknownCount) {
        StringBuilder msg = new StringBuilder();
        msg.append("**<font color='warning'>sub2api 容量不足告警</font>** \n");
        msg.append("> **平台：**").append(platform.getName()).append("\n");
        msg.append("> **总账号：**").append(totalCount).append("\n");
        msg.append("> **容量足够：**").append(sufficientCount).append("\n");
        msg.append("> **容量不足：**").append(insufficientCount).append("\n");
        msg.append("> **查询失败：**").append(unknownCount).append("\n");
        msg.append("> **告警时间：**").append(getCurrentTimeStr()).append("\n");
        return msg.toString();
    }

    private void sendWechatAlert(String message) throws IOException {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost httpPost = new HttpPost(WECHAT_WEBHOOK_URL);
            httpPost.setHeader("Content-Type", "application/json");

            JSONObject body = new JSONObject();
            body.put("msgtype", "markdown");

            JSONObject markdown = new JSONObject();
            markdown.put("content", message);
            body.put("markdown", markdown);

            httpPost.setEntity(new StringEntity(body.toString(), "UTF-8"));

            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(SOCKET_TIMEOUT)
                    .build();
            httpPost.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                String respBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                logger.debug("[sub2api容量统计] 企业微信告警响应: {}", respBody);
                JSONObject respJson = JSONObject.fromObject(respBody);
                int errcode = respJson.optInt("errcode", -1);
                if (errcode != 0) {
                    logger.warn("[sub2api容量统计] 企业微信告警返回异常 errcode={}, errmsg={}",
                            errcode, respJson.optString("errmsg"));
                }
            }
        }
    }

    private String getCurrentTimeStr() {
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        sdf.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
        return sdf.format(new java.util.Date());
    }

    // ---------------- API 调用 ----------------

    /**
     * 登录 sub2api 管理后台，返回 access_token
     */
    private String login(Sub2ApiMonitorConfig platform) {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost httpPost = new HttpPost(platform.getLoginUrl());
            httpPost.setHeader("Content-Type", "application/json");

            JSONObject body = new JSONObject();
            body.put("email", platform.getEmail());
            body.put("password", platform.getPassword());
            httpPost.setEntity(new StringEntity(body.toString(), "UTF-8"));

            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(SOCKET_TIMEOUT)
                    .build();
            httpPost.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                logger.debug("[sub2api容量统计] 平台 {} 登录响应: {}", platform.getName(), responseBody);

                JSONObject json = JSONObject.fromObject(responseBody);
                int code = json.optInt("code", -1);
                if (code != 0) {
                    logger.error("[sub2api容量统计] 平台 {} 登录返回异常 code={}, msg={}",
                            platform.getName(), code, json.optString("message"));
                    return null;
                }
                JSONObject data = json.optJSONObject("data");
                if (data == null) {
                    return null;
                }
                return data.optString("access_token", null);
            }
        } catch (Exception e) {
            logger.error("[sub2api容量统计] 平台 {} 登录请求异常: {}", platform.getName(), e.getMessage(), e);
            return null;
        }
    }

    /**
     * 分页获取全部账号
     */
    private JSONArray fetchAllAccounts(Sub2ApiMonitorConfig platform, String accessToken) throws IOException {
        JSONArray allItems = new JSONArray();
        int page = 1;
        int totalPages = 1;

        while (page <= totalPages) {
            String url = platform.getErrorTrendUrl()
                    .replace("page=1", "page=" + page);

            try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
                HttpGet httpGet = new HttpGet(url);
                httpGet.setHeader("Authorization", "Bearer " + accessToken);

                org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                        .setConnectTimeout(CONNECT_TIMEOUT)
                        .setSocketTimeout(SOCKET_TIMEOUT)
                        .build();
                httpGet.setConfig(config);

                try (CloseableHttpResponse response = httpClient.execute(httpGet)) {
                    String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                    logger.debug("[sub2api容量统计] 平台 {} 第{}页账号响应: {}", platform.getName(), page, responseBody);

                    JSONObject json = JSONObject.fromObject(responseBody);
                    int code = json.optInt("code", -1);
                    if (code != 0) {
                        logger.error("[sub2api容量统计] 平台 {} 第{}页账号接口返回异常 code={}",
                                platform.getName(), page, code);
                        break;
                    }
                    JSONObject data = json.optJSONObject("data");
                    if (data == null) {
                        break;
                    }
                    JSONArray items = data.optJSONArray("items");
                    if (items == null || items.isEmpty()) {
                        break;
                    }
                    allItems.addAll(items);

                    totalPages = data.optInt("pages", 1);
                    page++;
                }
            }
        }

        return allItems;
    }

    /**
     * 查询指定账号的 utilization 数据
     */
    private JSONObject getAccountUsageData(Sub2ApiMonitorConfig platform, String accessToken,
                                           int accountId, String accountName) throws IOException {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            String host = Sub2ApiAccountRecoveryService.extractHost(platform.getLoginUrl());
            String usageUrl = "https://" + host + "/api/v1/admin/accounts/" + accountId + "/usage?source=active";

            HttpGet httpGet = new HttpGet(usageUrl);
            httpGet.setHeader("Authorization", "Bearer " + accessToken);

            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(SOCKET_TIMEOUT)
                    .build();
            httpGet.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpGet)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                logger.debug("[sub2api容量统计] 平台 {} 账号 {} (id={}) 使用率响应: {}",
                        platform.getName(), accountName, accountId, responseBody);

                JSONObject json = JSONObject.fromObject(responseBody);
                int code = json.optInt("code", -1);
                if (code != 0) {
                    throw new RuntimeException("查询使用率返回异常 code=" + code + ", msg=" + json.optString("message"));
                }
                JSONObject data = json.optJSONObject("data");
                if (data == null) {
                    throw new RuntimeException("查询使用率返回 data 为空");
                }
                return data;
            }
        }
    }

    /**
     * 从 usage data 中提取指定时间维度的 utilization 值
     */
    private int extractUtilization(JSONObject usageData, String period) {
        JSONObject periodObj = usageData.optJSONObject(period);
        return (periodObj != null) ? periodObj.optInt("utilization", 0) : 0;
    }
}