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
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * sub2api 错误监控服务
 * 1. 先通过 http 请求登录获取 token
 * 2. 再用 token 请求错误趋势接口获取监控数据
 * 3. 统计 error_count_total 判断是否需要告警
 */
@Service
public class Sub2ApiMonitorService {

    private static final Logger logger = LoggerFactory.getLogger(Sub2ApiMonitorService.class);

    /** 企业微信机器人 webhook 地址 */
    public static final String WECHAT_WEBHOOK_URL =
            "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=9d1a1a9e-16d0-490f-8474-08590171f70c";

    /** 连续告警阈值：连续 N 次拨测都有错误才告警 */
    private static final int CONSECUTIVE_ALERT_THRESHOLD = 3;

    /** 请求超时时间（毫秒）*/
    private static final int CONNECT_TIMEOUT = 10000;
    private static final int SOCKET_TIMEOUT = 15000;

    /** 各平台连续拨测失败次数计数器 */
    private final ConcurrentMap<String, Integer> consecutiveFailureMap = new ConcurrentHashMap<>();

    /** 四个平台的配置 */
    private static final List<Sub2ApiMonitorConfig> PLATFORMS = new ArrayList<>();

    static {
        // 平台1：带端口 8002
        PLATFORMS.add(new Sub2ApiMonitorConfig(
                "2号池",
                "https://qn-codex.tapsvc.com:8002/api/v1/auth/login",
                "https://qn-codex.tapsvc.com:8002/api/v1/admin/ops/dashboard/error-trend?time_range=5min",
                "admin@sub2api.local",
                "wmQd0UzDuu8jCVny"
        ));
        // 平台2：不带端口
        PLATFORMS.add(new Sub2ApiMonitorConfig(
                "1号池",
                "https://qn-codex.tapsvc.com/api/v1/auth/login",
                "https://qn-codex.tapsvc.com/api/v1/admin/ops/dashboard/error-trend?time_range=5min",
                "admin@sub2api.local",
                "LxOrtT8xTVcBtBd8"
        ));
        // 平台3：端口 8003
        PLATFORMS.add(new Sub2ApiMonitorConfig(
                "3号池",
                "https://qn-codex.tapsvc.com:8003/api/v1/auth/login",
                "https://qn-codex.tapsvc.com:8003/api/v1/admin/ops/dashboard/error-trend?time_range=5min",
                "admin@sub2api.local",
                "1Fsnj48Knrybgu5xgw5Y"
        ));
        // 平台4：端口 8004
        PLATFORMS.add(new Sub2ApiMonitorConfig(
                "4号池",
                "https://qn-codex.tapsvc.com:8004/api/v1/auth/login",
                "https://qn-codex.tapsvc.com:8004/api/v1/admin/ops/dashboard/error-trend?time_range=5min",
                "admin@sub2api.local",
                "G50UMgoZZk4dVEAbH2Lm"
        ));
    }

    /**
     * 执行全部平台的错误监控
     */
    public void monitorAllPlatforms() {
        for (Sub2ApiMonitorConfig platform : PLATFORMS) {
            try {
                monitorSinglePlatform(platform);
            } catch (Exception e) {
                logger.error("[sub2api监控] 平台 {} 监控异常: {}", platform.getName(), e.getMessage(), e);
            }
        }
    }

    /**
     * 监控单个平台
     */
    private void monitorSinglePlatform(Sub2ApiMonitorConfig platform) throws Exception {
        logger.info("[sub2api监控] 开始监控平台: {}", platform.getName());

        // 1. 登录获取 token
        String accessToken = login(platform);
        if (accessToken == null) {
            recordFailureAndMaybeAlert(platform, "登录失败，无法获取access_token");
            return;
        }
        logger.info("[sub2api监控] 平台 {} 登录成功，token获取完成", platform.getName());

        // 2. 获取错误趋势数据
        JSONObject errorTrendData = fetchErrorTrend(platform, accessToken);
        if (errorTrendData == null) {
            recordFailureAndMaybeAlert(platform, "获取错误趋势数据失败");
            return;
        }
        logger.info("[sub2api监控] 平台 {} 错误趋势数据获取完成", platform.getName());

        // 3. 解析并检查错误数
        checkErrorCountAndAlert(platform, errorTrendData);
    }

    /**
     * 登录 sub2api 管理后台，返回 access_token
     */
    private String login(Sub2ApiMonitorConfig platform) throws IOException {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost httpPost = new HttpPost(platform.getLoginUrl());
            httpPost.setHeader("Content-Type", "application/json");

            JSONObject body = new JSONObject();
            body.put("email", platform.getEmail());
            body.put("password", platform.getPassword());
            httpPost.setEntity(new StringEntity(body.toString(), "UTF-8"));

            // 设置超时
            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(SOCKET_TIMEOUT)
                    .build();
            httpPost.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                logger.debug("[sub2api监控] 平台 {} 登录响应: {}", platform.getName(), responseBody);

                JSONObject json = JSONObject.fromObject(responseBody);
                int code = json.optInt("code", -1);
                if (code != 0) {
                    logger.error("[sub2api监控] 平台 {} 登录返回异常 code={}, msg={}",
                            platform.getName(), code, json.optString("message"));
                    return null;
                }
                JSONObject data = json.optJSONObject("data");
                if (data == null) {
                    return null;
                }
                return data.optString("access_token", null);
            }
        }
    }

    /**
     * 获取错误趋势数据
     */
    private JSONObject fetchErrorTrend(Sub2ApiMonitorConfig platform, String accessToken) throws IOException {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpGet httpGet = new HttpGet(platform.getErrorTrendUrl());
            httpGet.setHeader("Authorization", "Bearer " + accessToken);

            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(SOCKET_TIMEOUT)
                    .build();
            httpGet.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpGet)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                logger.debug("[sub2api监控] 平台 {} 错误趋势响应: {}", platform.getName(), responseBody);

                JSONObject json = JSONObject.fromObject(responseBody);
                int code = json.optInt("code", -1);
                if (code != 0) {
                    logger.error("[sub2api监控] 平台 {} 错误趋势接口返回异常 code={}, msg={}",
                            platform.getName(), code, json.optString("message"));
                    return null;
                }
                return json;
            }
        }
    }

    /**
     * 仅判断最新的时间桶数据（每30s采集一次，无需看历史桶）
     * 连续 CONSECUTIVE_ALERT_THRESHOLD 次拨测都有错误才告警
     */
    private void checkErrorCountAndAlert(Sub2ApiMonitorConfig platform, JSONObject errorTrendData) {
        JSONObject data = errorTrendData.optJSONObject("data");
        if (data == null) {
            logger.warn("[sub2api监控] 平台 {} 错误趋势数据中无 data 字段", platform.getName());
            recordFailureAndMaybeAlert(platform, "错误趋势数据中无 data 字段");
            return;
        }

        JSONArray points = data.optJSONArray("points");
        if (points == null || points.isEmpty()) {
            logger.info("[sub2api监控] 平台 {} 错误趋势无数据点", platform.getName());
            // 无数据点也算异常，计入连续失败
            recordFailureAndMaybeAlert(platform, "错误趋势无数据点");
            return;
        }

        // 只取最新的时间桶（最后一个）
        JSONObject latestPoint = points.getJSONObject(points.size() - 1);
        String bucketStart = latestPoint.optString("bucket_start", "");

        int errorCountTotal = latestPoint.optInt("error_count_total", 0);
        int businessLimitedCount = latestPoint.optInt("business_limited_count", 0);
        int errorCountSla = latestPoint.optInt("error_count_sla", 0);
        int upstreamErrorExcl429_529 = latestPoint.optInt("upstream_error_count_excl_429_529", 0);
        int upstream429Count = latestPoint.optInt("upstream_429_count", 0);
        int upstream529Count = latestPoint.optInt("upstream_529_count", 0);

        logger.info("[sub2api监控] 平台 {} 最新时间桶 {} 数据: error_count_total={}, business_limited={}, error_count_sla={}, upstream_error={}, upstream_429={}, upstream_529={}",
                platform.getName(), bucketStart, errorCountTotal, businessLimitedCount, errorCountSla,
                upstreamErrorExcl429_529, upstream429Count, upstream529Count);

        boolean hasError = errorCountTotal > 100 || businessLimitedCount > 100 || errorCountSla > 100
                || upstreamErrorExcl429_529 > 100 || upstream429Count > 100 || upstream529Count > 100;

        if (hasError) {
            // 有错误：累计连续失败次数
            String name = platform.getName();
            int consecutive = incrementConsecutiveFailure(name);
            logger.info("[sub2api监控] 平台 {} 当前时间桶有错误，连续失败次数: {}/{}", name, consecutive, CONSECUTIVE_ALERT_THRESHOLD);

            if (consecutive >= CONSECUTIVE_ALERT_THRESHOLD) {
                String alertMsg = buildAlertMessage(platform, bucketStart, errorCountTotal, businessLimitedCount,
                        errorCountSla, upstreamErrorExcl429_529, upstream429Count, upstream529Count, consecutive);
                if (!Sub2ApiAlertSwitch.isEnabled()) {
                    logger.info("[sub2api监控] 告警已关闭，跳过平台 {} 的错误告警", name);
                    return;
                }
                try {
                    sendWechatAlert(alertMsg);
                    logger.info("[sub2api监控] 平台 {} 告警已发送（连续{}次拨测均有错误）", name, consecutive);
                } catch (Exception e) {
                    logger.error("[sub2api监控] 平台 {} 发送企业微信告警失败: {}", name, e.getMessage(), e);
                }
            }
        } else {
            // 无错误：重置连续失败计数
            String name = platform.getName();
            Integer prev = consecutiveFailureMap.remove(name);
            if (prev != null) {
                logger.info("[sub2api监控] 平台 {} 错误已恢复，重置连续失败计数", name);
            }
            logger.info("[sub2api监控] 平台 {} 最新时间桶无错误，不告警", name);
        }
    }

    /**
     * 记录一次平台异常，连续 CONSECUTIVE_ALERT_THRESHOLD 次异常才发送告警
     */
    private void recordFailureAndMaybeAlert(Sub2ApiMonitorConfig platform, String reason) {
        String name = platform.getName();
        int consecutive = incrementConsecutiveFailure(name);
        logger.warn("[sub2api监控] 平台 {} 异常: {}，连续失败次数: {}/{}", name, reason, consecutive, CONSECUTIVE_ALERT_THRESHOLD);

        if (consecutive >= CONSECUTIVE_ALERT_THRESHOLD) {
            if (!Sub2ApiAlertSwitch.isEnabled()) {
                logger.info("[sub2api监控] 告警已关闭，跳过平台 {} 的异常告警", name);
                return;
            }
            String msg = buildErrorMessage(platform, reason + "（连续" + consecutive + "次异常）");
            try {
                sendWechatAlert(msg);
                logger.info("[sub2api监控] 平台 {} 告警已发送（连续{}次异常）", name, consecutive);
            } catch (Exception e) {
                logger.error("[sub2api监控] 平台 {} 发送企业微信告警失败: {}", name, e.getMessage(), e);
            }
        }
    }

    /**
     * 构造错误消息（用于登录失败或接口异常时的告警）
     */
    private String buildErrorMessage(Sub2ApiMonitorConfig platform, String reason) {
        StringBuilder msg = new StringBuilder();
        msg.append("**<font color='warning'>sub2api 错误监控异常</font>** \n");
        msg.append("> **平台：**").append(platform.getName()).append("\n");
        msg.append("> **异常原因：**").append(reason).append("\n");
        msg.append("> **时间：**").append(getCurrentTimeStr()).append("\n");
        return msg.toString();
    }

    /**
     * 构造告警消息，展示最新时间桶的错误详情
     */
    private String buildAlertMessage(Sub2ApiMonitorConfig platform, String bucketStart,
                                     int errorCountTotal, int businessLimitedCount,
                                     int errorCountSla, int upstreamErrorExcl429_529,
                                     int upstream429Count, int upstream529Count,
                                     int consecutiveCount) {
        StringBuilder msg = new StringBuilder();
        msg.append("**<font color='warning'>sub2api 错误率告警</font>** \n");
        msg.append("> **平台：**").append(platform.getName()).append("\n");
        msg.append("> **连续异常次数：**").append(consecutiveCount).append("\n");
        msg.append("> **时间桶：**").append(bucketStart).append("\n");
        msg.append("> **告警时间：**").append(getCurrentTimeStr()).append("\n");
        if (errorCountTotal > 0) msg.append("> - error_count_total: ").append(errorCountTotal).append("\n");
        if (businessLimitedCount > 0) msg.append("> - business_limited: ").append(businessLimitedCount).append("\n");
        if (errorCountSla > 0) msg.append("> - error_count_sla: ").append(errorCountSla).append("\n");
        if (upstreamErrorExcl429_529 > 0) msg.append("> - upstream_error: ").append(upstreamErrorExcl429_529).append("\n");
        if (upstream429Count > 0) msg.append("> - upstream_429: ").append(upstream429Count).append("\n");
        if (upstream529Count > 0) msg.append("> - upstream_529: ").append(upstream529Count).append("\n");
        return msg.toString();
    }

    /**
     * 发送企业微信机器人 markdown 消息告警
     */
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
                logger.debug("[sub2api监控] 企业微信告警响应: {}", respBody);
                JSONObject respJson = JSONObject.fromObject(respBody);
                int errcode = respJson.optInt("errcode", -1);
                if (errcode != 0) {
                    logger.warn("[sub2api监控] 企业微信告警返回异常 errcode={}, errmsg={}",
                            errcode, respJson.optString("errmsg"));
                }
            }
        }
    }

    /**
     * 获取当前中国时间 (Asia/Shanghai) 的可读字符串 yyyy-MM-dd HH:mm:ss
     */
    private String getCurrentTimeStr() {
        java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        sdf.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
        return sdf.format(new java.util.Date());
    }

    // ========== 供外部手动调用的快捷方法 ==========

    /** 获取两个平台的配置列表 */
    public static List<Sub2ApiMonitorConfig> getPlatforms() {
        return PLATFORMS;
    }

    /**
     * 原子递增连续失败次数（Java 1.7 兼容，不使用 Lambda）
     */
    private int incrementConsecutiveFailure(String key) {
        while (true) {
            Integer current = consecutiveFailureMap.get(key);
            int next = (current == null) ? 1 : current + 1;
            if (current == null) {
                Integer existing = consecutiveFailureMap.putIfAbsent(key, next);
                if (existing == null) {
                    return next;
                }
            } else {
                if (consecutiveFailureMap.replace(key, current, next)) {
                    return next;
                }
            }
        }
    }

    }