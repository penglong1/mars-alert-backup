package com.mars.sub2api;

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
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

@Service
public class Sub2ApiRequestErrorRateService {

    private static final Logger logger = LoggerFactory.getLogger(Sub2ApiRequestErrorRateService.class);
    private static final double ERROR_RATE_THRESHOLD = 10.0;
    private static final int CONNECT_TIMEOUT = 10000;
    private static final int SOCKET_TIMEOUT = 30000;
    private static final String WECHAT_WEBHOOK_URL =
            "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=c650bf2c-ebe5-4ede-9ef2-c6c0026829ca";

    private static final List<Sub2ApiMonitorConfig> PLATFORMS = new ArrayList<>();

    static {
        PLATFORMS.add(createPlatform("1号池", "https://qn-codex.tapsvc.com", "LxOrtT8xTVcBtBd8"));
        PLATFORMS.add(createPlatform("2号池-8002", "https://qn-codex.tapsvc.com:8002", "wmQd0UzDuu8jCVny"));
        PLATFORMS.add(createPlatform("3号池-8003", "https://qn-codex.tapsvc.com:8003", "1Fsnj48Knrybgu5xgw5Y"));
        PLATFORMS.add(createPlatform("4号池-8004", "https://qn-codex.tapsvc.com:8004", "G50UMgoZZk4dVEAbH2Lm"));
    }

    private static Sub2ApiMonitorConfig createPlatform(String name, String origin, String password) {
        return new Sub2ApiMonitorConfig(
                name,
                origin + "/api/v1/auth/login",
                origin + "/api/v1/admin/ops/dashboard/snapshot-v2?time_range=5m&mode=auto",
                "admin@sub2api.local",
                password
        );
    }

    public void checkAllPlatforms() {
        for (Sub2ApiMonitorConfig platform : PLATFORMS) {
            try {
                checkSinglePlatform(platform);
            } catch (Exception e) {
                logger.error("[sub2api请求错误率] 平台 {} 检查异常: {}", platform.getName(), e.getMessage(), e);
            }
        }
    }

    private void checkSinglePlatform(Sub2ApiMonitorConfig platform) throws IOException {
        logger.info("[sub2api请求错误率] 开始检查平台: {}", platform.getName());
        String accessToken = login(platform);
        if (accessToken == null) {
            logger.warn("[sub2api请求错误率] 平台 {} 登录失败，跳过错误率检查", platform.getName());
            return;
        }

        JSONObject overview = fetchOverview(platform, accessToken);
        if (overview == null) {
            logger.warn("[sub2api请求错误率] 平台 {} 未获取到近5分钟 overview 数据", platform.getName());
            return;
        }

        if (!overview.containsKey("error_rate")) {
            logger.warn("[sub2api请求错误率] 平台 {} overview 中缺少 error_rate: {}", platform.getName(), overview);
            return;
        }

        double errorRate = overview.optDouble("error_rate", 0.0) * 100.0;
        int errorCount = overview.optInt("error_count_sla", 0);
        int requestCount = overview.optInt("request_count_sla", 0);
        int businessLimitedCount = overview.optInt("business_limited_count", 0);

        logger.info("[sub2api请求错误率] 平台 {} 近5分钟请求数={}, 错误数={}, 业务限制={}, 错误率={} %",
                platform.getName(), requestCount, errorCount, businessLimitedCount,
                String.format("%.2f", errorRate));

        if (errorRate > ERROR_RATE_THRESHOLD) {
            if (!Sub2ApiAlertSwitch.isEnabled()) {
                logger.info("[sub2api请求错误率] 告警已关闭，跳过平台 {} 的错误率告警", platform.getName());
                return;
            }
            sendWechatAlert(buildAlertMessage(platform, requestCount, errorCount, businessLimitedCount, errorRate));
            logger.info("[sub2api请求错误率] 平台 {} 已发送告警，错误率 {}% > {}%",
                    platform.getName(), String.format("%.2f", errorRate), ERROR_RATE_THRESHOLD);
        }
    }

    private String login(Sub2ApiMonitorConfig platform) {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost request = new HttpPost(platform.getLoginUrl());
            request.setHeader("Content-Type", "application/json");
            JSONObject body = new JSONObject();
            body.put("email", platform.getEmail());
            body.put("password", platform.getPassword());
            request.setEntity(new StringEntity(body.toString(), "UTF-8"));
            request.setConfig(buildRequestConfig());

            try (CloseableHttpResponse response = httpClient.execute(request)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                if (response.getStatusLine().getStatusCode() < 200 || response.getStatusLine().getStatusCode() >= 300) {
                    logger.error("[sub2api请求错误率] 平台 {} 登录 HTTP 异常: status={}, body={}",
                            platform.getName(), response.getStatusLine().getStatusCode(), responseBody);
                    return null;
                }
                JSONObject json = JSONObject.fromObject(responseBody);
                if (json.optInt("code", -1) != 0) {
                    logger.error("[sub2api请求错误率] 平台 {} 登录失败: code={}, msg={}",
                            platform.getName(), json.optInt("code", -1), json.optString("message"));
                    return null;
                }
                JSONObject data = json.optJSONObject("data");
                return data == null ? null : data.optString("access_token", null);
            }
        } catch (Exception e) {
            logger.error("[sub2api请求错误率] 平台 {} 登录请求异常: {}", platform.getName(), e.getMessage(), e);
            return null;
        }
    }

    private JSONObject fetchOverview(Sub2ApiMonitorConfig platform, String accessToken) throws IOException {
        JSONObject snapshot = requestJson(platform, accessToken, platform.getErrorTrendUrl(), "snapshot-v2");
        JSONObject overview = extractOverview(snapshot);
        if (overview != null) return overview;

        String fallbackUrl = platform.getErrorTrendUrl()
                .replace("/snapshot-v2?", "/overview?");
        logger.warn("[sub2api请求错误率] 平台 {} snapshot-v2 不可用，降级请求 overview", platform.getName());
        return extractOverview(requestJson(platform, accessToken, fallbackUrl, "overview"));
    }

    private JSONObject requestJson(Sub2ApiMonitorConfig platform, String accessToken,
                                   String url, String interfaceName) throws IOException {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpGet request = new HttpGet(url);
            request.setHeader("Authorization", "Bearer " + accessToken);
            request.setConfig(buildRequestConfig());
            try (CloseableHttpResponse response = httpClient.execute(request)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                int statusCode = response.getStatusLine().getStatusCode();
                if (statusCode < 200 || statusCode >= 300) {
                    logger.error("[sub2api请求错误率] 平台 {} {} HTTP 异常: status={}, body={}",
                            platform.getName(), interfaceName, statusCode, responseBody);
                    return null;
                }

                JSONObject json = JSONObject.fromObject(responseBody);
                if (json.containsKey("code") && json.optInt("code", -1) != 0) {
                    logger.error("[sub2api请求错误率] 平台 {} {} 返回异常: code={}, msg={}",
                            platform.getName(), interfaceName,
                            json.optInt("code", -1), json.optString("message"));
                    return null;
                }
                logger.debug("[sub2api请求错误率] 平台 {} {} 响应: {}", platform.getName(), interfaceName, json);
                return json;
            }
        }
    }

    private JSONObject extractOverview(JSONObject response) {
        if (response == null) return null;
        JSONObject payload = response.optJSONObject("data");
        if (payload == null) payload = response;
        JSONObject overview = payload.optJSONObject("overview");
        if (overview != null) return overview;
        return payload.containsKey("error_rate") ? payload : null;
    }

    private org.apache.http.client.config.RequestConfig buildRequestConfig() {
        return org.apache.http.client.config.RequestConfig.custom()
                .setConnectTimeout(CONNECT_TIMEOUT)
                .setSocketTimeout(SOCKET_TIMEOUT)
                .build();
    }

    private String buildAlertMessage(Sub2ApiMonitorConfig platform, int requestCount,
                                     int errorCount, int businessLimitedCount, double errorRate) {
        StringBuilder message = new StringBuilder();
        message.append("**<font color='warning'>sub2api 请求错误率告警</font>** \n");
        message.append("> **平台：**").append(platform.getName()).append("\n");
        message.append("> **统计窗口：**近5分钟\n");
        message.append("> **SLA口径请求数：**").append(requestCount).append("\n");
        message.append("> **错误数：**").append(errorCount).append("\n");
        message.append("> **业务限制数：**").append(businessLimitedCount).append("\n");
        message.append("> **请求错误率：**").append(String.format("%.2f", errorRate)).append("%\n");
        message.append("> **告警阈值：**>").append(ERROR_RATE_THRESHOLD).append("%\n");
        message.append("> **告警时间：**").append(getCurrentTimeStr()).append("\n");
        return message.toString();
    }

    private void sendWechatAlert(String message) throws IOException {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost request = new HttpPost(WECHAT_WEBHOOK_URL);
            request.setHeader("Content-Type", "application/json");
            JSONObject body = new JSONObject();
            body.put("msgtype", "markdown");
            JSONObject markdown = new JSONObject();
            markdown.put("content", message);
            body.put("markdown", markdown);
            request.setEntity(new StringEntity(body.toString(), "UTF-8"));
            request.setConfig(buildRequestConfig());
            try (CloseableHttpResponse response = httpClient.execute(request)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                JSONObject result = JSONObject.fromObject(responseBody);
                if (result.optInt("errcode", -1) != 0) {
                    logger.warn("[sub2api请求错误率] 企业微信告警返回异常: {}", result);
                }
            }
        }
    }

    private String getCurrentTimeStr() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        format.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        return format.format(new Date());
    }
}
