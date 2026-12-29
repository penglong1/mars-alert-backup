package com.mars.sub2api;

import com.mars.tools.WechatTool;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * sub2api 对话质量监控服务
 * 通过调用 chat/completions 接口检测大模型返回是否正常
 * 如果响应异常（HTTP错误、JSON解析失败、返回error、choices为空、内容为空等），
 * 通过企业微信群机器人告警
 * 支持多个平台并发检测
 */
@Service
public class Sub2ApiChatMonitorService {

    private static final Logger logger = LoggerFactory.getLogger(Sub2ApiChatMonitorService.class);

    /** 请求体模型 */
    private static final String MODEL = "gpt-5.5";

    /** 每轮每平台的并发请求数 */
    private static final int CONCURRENT_REQUESTS_PER_PLATFORM = 3;

    /** 企业微信群机器人 webhook */
    private static final String WECHAT_WEBHOOK_URL =
            "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=9d1a1a9e-16d0-490f-8474-08590171f70c";

    /** 请求超时（毫秒）*/
    private static final int CONNECT_TIMEOUT = 10000;
    private static final int SOCKET_TIMEOUT = 30000;

    /** 连续告警阈值：连续 N 次拨测都有失败才告警 */
    private static final int CONSECUTIVE_ALERT_THRESHOLD = 3;

    /** 各平台连续拨测失败次数计数器 */
    private final ConcurrentMap<String, Integer> consecutiveFailureMap = new ConcurrentHashMap<>();

    /** 并发控制线程池，最多 10 个并发请求 */
    private static final ExecutorService executor = Executors.newFixedThreadPool(10);

    /** 平台配置 */
    private static final List<PlatformConfig> PLATFORMS = new ArrayList<>();

    static {
        // 1号池：端口 443（不带端口）
        PLATFORMS.add(new PlatformConfig(
                "1号池",
                "https://qn-codex.tapsvc.com/v1/chat/completions",
                "Bearer sk-d7ab51bd845d89c83adebdca6468040fe2f92e91c885b00e849103be2fb3825a",
                "qn-codex.tapsvc.com"
        ));
        // 2号池：带端口 8002
        PLATFORMS.add(new PlatformConfig(
                "2号池",
                "https://qn-codex.tapsvc.com:8002/v1/chat/completions",
                "Bearer sk-4a475d0295295208a15458833d9205e576835542e2642962d4681e7e8e8ea160",
                "qn-codex.tapsvc.com:8002"
        ));
    }

    /**
     * 平台配置（URL、Token、Host头）
     */
    private static class PlatformConfig {
        private final String name;
        private final String url;
        private final String authToken;
        private final String hostHeader;

        public PlatformConfig(String name, String url, String authToken, String hostHeader) {
            this.name = name;
            this.url = url;
            this.authToken = authToken;
            this.hostHeader = hostHeader;
        }
    }

    /**
     * 提交一次所有平台的对话检测任务到线程池（非阻塞）
     * 每个平台一个独立任务，由线程池控制并发上限
     */
    public void executeCheck() {
        for (final PlatformConfig platform : PLATFORMS) {
            executor.submit(new Runnable() {
                @Override
                public void run() {
                    long startTime = System.currentTimeMillis();
                    try {
                        doCheckSinglePlatform(platform);
                    } catch (Exception e) {
                        logger.error("[sub2api对话监控] 平台 {} 执行异常: {}", platform.name, e.getMessage(), e);
                    }
                    long elapsed = System.currentTimeMillis() - startTime;
                    logger.info("[sub2api对话监控] 平台 {} 单次检测完成，耗时: {}ms", platform.name, elapsed);
                }
            });
        }
    }

    /**
     * 检测单个平台的对话接口 — 并发发送 CONCURRENT_REQUESTS_PER_PLATFORM 个请求，
     * 聚合成功/失败结果，有异常则发送一条聚合告警
     */
    private void doCheckSinglePlatform(final PlatformConfig platform) {
        logger.info("[sub2api对话监控] 开始检测平台 {} (并发{}个请求): {}", platform.name, CONCURRENT_REQUESTS_PER_PLATFORM, platform.url);

        // 提交所有并发请求
        List<Future<CheckResult>> futures = new ArrayList<>(CONCURRENT_REQUESTS_PER_PLATFORM);
        for (int i = 0; i < CONCURRENT_REQUESTS_PER_PLATFORM; i++) {
            final int seq = i + 1;
            futures.add(executor.submit(new Callable<CheckResult>() {
                @Override
                public CheckResult call() {
                    return doSingleRequest(platform, seq);
                }
            }));
        }

        // 收集结果
        List<CheckResult> allResults = new ArrayList<>(CONCURRENT_REQUESTS_PER_PLATFORM);
        for (Future<CheckResult> future : futures) {
            try {
                CheckResult result = future.get(60, TimeUnit.SECONDS);
                allResults.add(result);
            } catch (Exception e) {
                allResults.add(new CheckResult(false, "请求超时或异常: " + e.getMessage()));
            }
        }

        // 统计成功/失败数
        long successCount = 0;
        long failCount = 0;
        for (CheckResult result : allResults) {
            if (result.success) {
                successCount++;
            } else {
                failCount++;
            }
        }

        logger.info("[sub2api对话监控] 平台 {} 结果: 成功{}个, 失败{}个 (共{}个)",
                platform.name, successCount, failCount, CONCURRENT_REQUESTS_PER_PLATFORM);

        // 全部成功则不告警，重置连续失败计数
        if (failCount == 0) {
            Integer prev = consecutiveFailureMap.remove(platform.name);
            if (prev != null) {
                logger.info("[sub2api对话监控] 平台 {} 已恢复，重置连续失败计数", platform.name);
            }
            logger.info("[sub2api对话监控] 平台 {} 对话接口全部正常", platform.name);
            return;
        }

        // 有失败：累计连续失败次数，达到阈值才告警
        int consecutive = incrementConsecutiveFailure(platform.name);
        logger.info("[sub2api对话监控] 平台 {} 有请求失败 (成功{}个, 失败{}个)，连续失败次数: {}/{}",
                platform.name, successCount, failCount, consecutive, CONSECUTIVE_ALERT_THRESHOLD);

        if (consecutive >= CONSECUTIVE_ALERT_THRESHOLD) {
            if (!Sub2ApiAlertSwitch.isEnabled()) {
                logger.info("[sub2api对话监控] 告警已关闭，跳过平台 {} 的对话告警", platform.name);
                return;
            }
            sendAggregatedWechatAlert(platform, successCount, failCount, allResults, consecutive);
        }
    }

    /**
     * 执行一次单个请求，返回成功/失败及详情
     */
    private CheckResult doSingleRequest(PlatformConfig platform, int seq) {
        long start = System.currentTimeMillis();
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost httpPost = new HttpPost(platform.url);
            httpPost.setHeader("User-Agent", "Apifox/1.0.0 (https://apifox.com)");
            httpPost.setHeader("Content-Type", "application/json");
            httpPost.setHeader("Authorization", platform.authToken);
            httpPost.setHeader("Accept", "*/*");
            httpPost.setHeader("Host", platform.hostHeader);
            httpPost.setHeader("Connection", "keep-alive");

            // 构造请求体
            JSONObject body = new JSONObject();
            body.put("model", MODEL);

            JSONArray messages = new JSONArray();
            JSONObject userMessage = new JSONObject();
            userMessage.put("role", "user");

            JSONArray content = new JSONArray();
            JSONObject textContent = new JSONObject();
            textContent.put("type", "text");
            textContent.put("text", "hi");
            content.add(textContent);
            userMessage.put("content", content);
            messages.add(userMessage);
            body.put("messages", messages);

            httpPost.setEntity(new StringEntity(body.toString(), "UTF-8"));

            RequestConfig config = RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(SOCKET_TIMEOUT)
                    .build();
            httpPost.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                int statusCode = response.getStatusLine().getStatusCode();
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");

                String alertReason = validateResponse(statusCode, responseBody);
                if (alertReason != null) {
                    long elapsed = System.currentTimeMillis() - start;
                    logger.warn("[sub2api对话监控] 平台 {} 请求#{} 异常: {} (耗时: {}ms)",
                            platform.name, seq, alertReason, elapsed);
                    return new CheckResult(false,
                            String.format("请求#%d: %s (HTTP %d, 耗时 %dms)",
                                    seq, alertReason, statusCode, elapsed));
                }

                long elapsed = System.currentTimeMillis() - start;
                logger.info("[sub2api对话监控] 平台 {} 请求#{} 正常 (耗时: {}ms)", platform.name, seq, elapsed);
                return new CheckResult(true, null);
            }
        } catch (Exception e) {
            long elapsed = System.currentTimeMillis() - start;
            logger.error("[sub2api对话监控] 平台 {} 请求#{} HTTP异常: {} (耗时: {}ms)",
                    platform.name, seq, e.getMessage(), elapsed);
            return new CheckResult(false,
                    String.format("请求#%d: HTTP异常: %s (耗时 %dms)", seq, e.getMessage(), elapsed));
        }
    }

    /**
     * 发送聚合告警，标明成功/失败数及每个失败请求的详情
     */
    private void sendAggregatedWechatAlert(PlatformConfig platform, long successCount, long failCount, List<CheckResult> allResults, int consecutiveCount) {
        StringBuilder msg = new StringBuilder();
        msg.append("**<font color='warning'>sub2api 对话异常告警 local</font>** \n");
        msg.append("> **平台：**").append(platform.name).append("\n");
        msg.append("> **请求地址：**").append(platform.url).append("\n");
        msg.append("> **请求模型：**").append(MODEL).append("\n");
        msg.append("> **连续异常次数：**").append(consecutiveCount).append("\n");
        msg.append("> **结果：**成功 <font color='info'>").append(successCount).append("</font> 个，失败 <font color='comment'>").append(failCount).append("</font> 个（共 ").append(CONCURRENT_REQUESTS_PER_PLATFORM).append(" 个并发请求）\n");
        msg.append("> **告警时间：**").append(getCurrentTimeStr()).append("\n");

        // 列出每个失败请求详情
        msg.append("> **失败详情：**\n");
        int failIdx = 0;
        for (CheckResult result : allResults) {
            if (!result.success) {
                failIdx++;
                msg.append("> ").append(result.detail).append("\n");
            }
        }

        try {
            WechatTool.sendMarkdownMessageToGroup(msg.toString(), WECHAT_WEBHOOK_URL);
            logger.info("[sub2api对话监控] 平台 {} 聚合告警已发送 (失败{}个)", platform.name, failCount);
        } catch (Exception e) {
            logger.error("[sub2api对话监控] 平台 {} 发送企业微信告警失败: {}", platform.name, e.getMessage(), e);
        }
    }

    /**
     * 单次请求的结果记录
     */
    private static class CheckResult {
        private final boolean success;
        private final String detail;

        public CheckResult(boolean success, String detail) {
            this.success = success;
            this.detail = detail;
        }
    }

    /**
     * 校验响应是否正常
     *
     * @param statusCode  HTTP 状态码
     * @param responseBody 响应体
     * @return 如果正常返回 null，否则返回异常描述
     */
    private String validateResponse(int statusCode, String responseBody) {
        // 1. HTTP 状态码检查
        if (statusCode != 200) {
            return String.format("HTTP状态码异常: %d", statusCode);
        }

        // 2. 响应体为空
        if (responseBody == null || responseBody.trim().isEmpty()) {
            return "响应体为空";
        }

        // 3. JSON 解析
        JSONObject json;
        try {
            json = JSONObject.fromObject(responseBody);
        } catch (Exception e) {
            return "响应体JSON解析失败: " + e.getMessage();
        }

        // 4. 检查 error 字段（API 返回的错误）
        if (json.has("error")) {
            Object errorObj = json.get("error");
            if (errorObj instanceof JSONObject) {
                JSONObject error = (JSONObject) errorObj;
                String message = error.optString("message", "未知错误");
                return "API返回错误: " + message;
            }
            return "API返回错误: " + errorObj;
        }

        // 5. 检查 choices 是否存在且不为空
        if (!json.has("choices")) {
            return "响应中缺少 choices 字段";
        }

        JSONArray choices = json.optJSONArray("choices");
        if (choices == null || choices.isEmpty()) {
            return "choices 为空";
        }

        // 6. 检查第一个 choice 的内容
        JSONObject firstChoice = choices.optJSONObject(0);
        if (firstChoice == null) {
            return "第一个 choice 为空";
        }

        // 7. 检查 message 字段
        JSONObject message = firstChoice.optJSONObject("message");
        if (message == null) {
            return "choice 中缺少 message 字段";
        }

        String content = message.optString("content", "").trim();
        if (content.isEmpty()) {
            return "message content 为空";
        }

        // 8. 检查 finish_reason 是否为 error 或异常值
        String finishReason = firstChoice.optString("finish_reason", "");
        if ("error".equalsIgnoreCase(finishReason)) {
            return "finish_reason 为 error";
        }

        // 全部检查通过，响应正常
        return null;
    }

    /**
     * 获取当前中国时间 (Asia/Shanghai) 字符串 yyyy-MM-dd HH:mm:ss
     */
    private static String getCurrentTimeStr() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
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