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
import java.time.Instant;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * sub2api 账号自动恢复服务（静默模式）
 *
 * 规则：
 * 1. 扫描所有账号，检查 five_hour / seven_day 的 utilization
 * 2. 只要有一个 > 95%，设置 schedulable = false
 * 3. 都 ≤ 95% 且当前处于不可调度状态的，检测通过后立即启用
 * 注意：本服务仅执行恢复操作，不发送任何告警
 */
@Service
public class Sub2ApiAccountRecoveryService {

    private static final Logger logger = LoggerFactory.getLogger(Sub2ApiAccountRecoveryService.class);

    /** 请求超时时间（毫秒） */
    private static final int CONNECT_TIMEOUT = 10000;
    private static final int SOCKET_TIMEOUT = 30000;

    /** 四个平台的配置 */
    public static final List<Sub2ApiMonitorConfig> PLATFORMS = new ArrayList<>();

    static {
        // 平台1：443端口（1号池）
        PLATFORMS.add(new Sub2ApiMonitorConfig(
                "1号池",
                "https://qn-codex.tapsvc.com/api/v1/auth/login",
                "https://qn-codex.tapsvc.com/api/v1/admin/accounts?page=1&page_size=100&sort_by=name&sort_order=asc",
                "admin@sub2api.local",
                "LxOrtT8xTVcBtBd8"
        ));
        // 平台2：8002端口（2号池）
        PLATFORMS.add(new Sub2ApiMonitorConfig(
                "2号池-8002",
                "https://qn-codex.tapsvc.com:8002/api/v1/auth/login",
                "https://qn-codex.tapsvc.com:8002/api/v1/admin/accounts?page=1&page_size=100&sort_by=name&sort_order=asc",
                "admin@sub2api.local",
                "wmQd0UzDuu8jCVny"
        ));
        // 平台3：8003端口（3号池）
        PLATFORMS.add(new Sub2ApiMonitorConfig(
                "3号池-8003",
                "https://qn-codex.tapsvc.com:8003/api/v1/auth/login",
                "https://qn-codex.tapsvc.com:8003/api/v1/admin/accounts?page=1&page_size=100&sort_by=name&sort_order=asc",
                "admin@sub2api.local",
                "1Fsnj48Knrybgu5xgw5Y"
        ));
        // 平台4：8004端口（4号池）
        PLATFORMS.add(new Sub2ApiMonitorConfig(
                "4号池-8004",
                "https://qn-codex.tapsvc.com:8004/api/v1/auth/login",
                "https://qn-codex.tapsvc.com:8004/api/v1/admin/accounts?page=1&page_size=100&sort_by=name&sort_order=asc",
                "admin@sub2api.local",
                "G50UMgoZZk4dVEAbH2Lm"
        ));
    }

    // ---------------- 入口 ----------------

    /**
     * 执行全部平台的账号恢复检查（仅执行操作，不告警）
     */
    public void recoverAllPlatforms() {
        for (Sub2ApiMonitorConfig platform : PLATFORMS) {
            try {
                recoverSinglePlatform(platform);
            } catch (Exception e) {
                logger.error("[sub2api账号恢复] 平台 {} 处理异常: {}", platform.getName(), e.getMessage(), e);
            }
        }
    }

    // ---------------- 单平台处理 ----------------

    /**
     * 恢复单个平台的受限账号，仅执行操作不产生报告
     */
    private void recoverSinglePlatform(Sub2ApiMonitorConfig platform) throws Exception {
        logger.info("[sub2api账号恢复] 开始处理平台: {}", platform.getName());

        // 1. 登录获取 token
        String accessToken = login(platform);
        if (accessToken == null) {
            logger.error("[sub2api账号恢复] 平台 {} 登录失败", platform.getName());
            return;
        }
        logger.info("[sub2api账号恢复] 平台 {} 登录成功", platform.getName());

        // 2. 获取所有账号列表
        JSONArray accounts = fetchAllAccounts(platform, accessToken);
        if (accounts == null || accounts.isEmpty()) {
            logger.info("[sub2api账号恢复] 平台 {} 没有账号数据", platform.getName());
            return;
        }
        logger.info("[sub2api账号恢复] 平台 {} 共获取 {} 个账号", platform.getName(), accounts.size());

        // 3. 先扫描一遍，删除 free 计划的账号
        int deletedCount = 0;
        for (int i = accounts.size() - 1; i >= 0; i--) {
            JSONObject account = accounts.getJSONObject(i);
            String accountName = account.optString("name", "unknown");
            int accountId = account.optInt("id", -1);

            JSONObject credentials = account.optJSONObject("credentials");
            String planType = (credentials != null) ? credentials.optString("plan_type", "") : "";

            if ("free".equalsIgnoreCase(planType)) {
                logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 为 free 计划，删除该账号",
                        platform.getName(), accountName, accountId);
                boolean deleted = deleteAccount(platform, accessToken, accountId, accountName);
                if (deleted) {
                    deletedCount++;
                }
                accounts.remove(i);
            }
        }
        if (deletedCount > 0) {
            logger.info("[sub2api账号恢复] 平台 {} 共删除 {} 个 free 计划账号，剩余 {} 个账号待处理",
                    platform.getName(), deletedCount, accounts.size());
        }

        // 4. 逐个处理剩余账号
        for (int i = 0; i < accounts.size(); i++) {
            JSONObject account = accounts.getJSONObject(i);
            String accountName = account.optString("name", "unknown");
            int accountId = account.optInt("id", -1);

            // 3a. 获取使用率数据
            int fiveHourUtil;
            int sevenDayUtil;
            try {
                JSONObject usageData = getAccountUsageData(platform, accessToken, accountId, accountName);
                fiveHourUtil = extractUtilization(usageData, "five_hour");
                sevenDayUtil = extractUtilization(usageData, "seven_day");
            } catch (Exception e) {
                logger.warn("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 查询使用率失败: {}, 跳过",
                        platform.getName(), accountName, accountId, e.getMessage());
                continue;
            }

            logger.debug("[sub2api账号恢复] 平台 {} 账号 {} (id={}) five_hour_util={}%, seven_day_util={}%",
                    platform.getName(), accountName, accountId, fiveHourUtil, sevenDayUtil);

            boolean isHighUsage = fiveHourUtil > 95 || sevenDayUtil > 95;

            if (isHighUsage) {
                // ----- 利用率 > 95%，容量不足 → 先检查是否有重置机会，有则重置，无则禁用 -----
                // 注意：即使已禁用(schedulable=false)也要尝试重置，重置成功可恢复可用
                boolean resetApplied = tryResetQuotaForAccount(platform, accessToken, accountId, accountName);
                if (!resetApplied) {
                    // 无重置机会，走禁用流程
                    setSchedulable(platform, accessToken, accountId, accountName, false);
                }
            } else {
                // ----- 利用率都 ≤ 95%，检查是否需恢复 -----
                String tempUnschedulableUntil = account.optString("temp_unschedulable_until", "");
                boolean isTempUnschedulable = isFutureTime(tempUnschedulableUntil);
                boolean isSchedulableFalse = !account.optBoolean("schedulable", true);

                if (!isTempUnschedulable && !isSchedulableFalse) {
                    continue; // 账号正常，跳过
                }

                // 确定异常类型标签
                String anomalyLabel;
                if (isTempUnschedulable && isSchedulableFalse) {
                    anomalyLabel = "临时受限+手动禁用";
                } else if (isTempUnschedulable) {
                    anomalyLabel = "临时受限";
                } else {
                    anomalyLabel = "手动禁用(schedulable=false)";
                }

                logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 处于{}状态（利用率正常，尝试恢复）",
                        platform.getName(), accountName, accountId, anomalyLabel);

                // 测试账号可达性
                boolean testSuccess = testAccount(platform, accessToken, accountId, accountName);

                if (testSuccess) {
                    if (isTempUnschedulable && isSchedulableFalse) {
                        boolean step1 = setSchedulable(platform, accessToken, accountId, accountName, true);
                        if (step1) {
                            recoverAccount(platform, accessToken, accountId, accountName);
                        }
                    } else if (isSchedulableFalse) {
                        setSchedulable(platform, accessToken, accountId, accountName, true);
                    } else {
                        recoverAccount(platform, accessToken, accountId, accountName);
                    }
                } else {
                    logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 测试未通过，跳过恢复",
                            platform.getName(), accountName, accountId);
                }
            }
        }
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
                logger.debug("[sub2api账号恢复] 平台 {} 登录响应: {}", platform.getName(), responseBody);

                JSONObject json = JSONObject.fromObject(responseBody);
                int code = json.optInt("code", -1);
                if (code != 0) {
                    logger.error("[sub2api账号恢复] 平台 {} 登录返回异常 code={}, msg={}",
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
            logger.error("[sub2api账号恢复] 平台 {} 登录请求异常: {}", platform.getName(), e.getMessage(), e);
            return null;
        }
    }

    /**
     * 分页获取全部账号（支持超过100个账号的场景）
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
                    logger.debug("[sub2api账号恢复] 平台 {} 第{}页账号响应: {}", platform.getName(), page, responseBody);

                    JSONObject json = JSONObject.fromObject(responseBody);
                    int code = json.optInt("code", -1);
                    if (code != 0) {
                        logger.error("[sub2api账号恢复] 平台 {} 第{}页账号接口返回异常 code={}",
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
     * GET /api/v1/admin/accounts/{accountId}/usage?source=active
     * @return data 节点的 JSONObject，包含 five_hour / seven_day 等字段
     */
    private JSONObject getAccountUsageData(Sub2ApiMonitorConfig platform, String accessToken,
                                           int accountId, String accountName) throws IOException {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            String usageUrl = "https://" + extractHost(platform.getLoginUrl())
                    + "/api/v1/admin/accounts/" + accountId + "/usage?source=active";

            HttpGet httpGet = new HttpGet(usageUrl);
            httpGet.setHeader("Authorization", "Bearer " + accessToken);

            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(SOCKET_TIMEOUT)
                    .build();
            httpGet.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpGet)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                logger.debug("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 使用率响应: {}",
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

    /**
     * 测试指定账号是否可用
     * 发送 test 请求并检查响应中是否包含 error
     */
    private boolean testAccount(Sub2ApiMonitorConfig platform, String accessToken,
                                int accountId, String accountName) {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            String testUrl = "https://" + extractHost(platform.getLoginUrl())
                    + "/api/v1/admin/accounts/" + accountId + "/test";

            HttpPost httpPost = new HttpPost(testUrl);
            httpPost.setHeader("Authorization", "Bearer " + accessToken);
            httpPost.setHeader("Content-Type", "application/json");

            JSONObject body = new JSONObject();
            body.put("model_id", "gpt-5.5");
            body.put("prompt", "Hello");
            body.put("stream", false);
            httpPost.setEntity(new StringEntity(body.toString(), "UTF-8"));

            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(60000)
                    .build();
            httpPost.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 测试响应: {}",
                        platform.getName(), accountName, accountId,
                        responseBody.length() > 500 ? responseBody.substring(0, 500) + "..." : responseBody);

                if (responseBody.contains("\"type\":\"error\"")) {
                    logger.warn("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 测试失败: {}",
                            platform.getName(), accountName, accountId, extractErrorMessage(responseBody));
                    return false;
                }

                if (responseBody.contains("\"type\":\"test_complete\"") && responseBody.contains("\"success\":true")) {
                    logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 测试成功，账号可用",
                            platform.getName(), accountName, accountId);
                    return true;
                }

                logger.warn("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 测试响应异常，无法判断结果",
                        platform.getName(), accountName, accountId);
                return false;
            }
        } catch (Exception e) {
            logger.error("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 测试请求异常: {}",
                    platform.getName(), accountName, accountId, e.getMessage(), e);
            return false;
        }
    }

    /**
     * 调用 /schedulable 接口设置账号的 schedulable 状态
     * POST /api/v1/admin/accounts/{accountId}/schedulable
     * {"schedulable": true/false}
     */
    private boolean setSchedulable(Sub2ApiMonitorConfig platform, String accessToken,
                                   int accountId, String accountName, boolean schedulable) {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            String url = "https://" + extractHost(platform.getLoginUrl())
                    + "/api/v1/admin/accounts/" + accountId + "/schedulable";

            HttpPost httpPost = new HttpPost(url);
            httpPost.setHeader("Authorization", "Bearer " + accessToken);
            httpPost.setHeader("Content-Type", "application/json");

            JSONObject body = new JSONObject();
            body.put("schedulable", schedulable);
            httpPost.setEntity(new StringEntity(body.toString(), "UTF-8"));

            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(SOCKET_TIMEOUT)
                    .build();
            httpPost.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                String action = schedulable ? "启用" : "禁用";
                logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) {}schedulable响应: {}",
                        platform.getName(), accountName, accountId, action, responseBody);

                JSONObject json = JSONObject.fromObject(responseBody);
                int code = json.optInt("code", -1);
                if (code == 0) {
                    logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) {}schedulable成功",
                            platform.getName(), accountName, accountId, action);
                    return true;
                } else {
                    logger.warn("[sub2api账号恢复] 平台 {} 账号 {} (id={}) {}schedulable失败, code={}, msg={}",
                            platform.getName(), accountName, accountId, action, code, json.optString("message"));
                    return false;
                }
            }
        } catch (Exception e) {
            String action = schedulable ? "启用" : "禁用";
            logger.error("[sub2api账号恢复] 平台 {} 账号 {} (id={}) {}schedulable请求异常: {}",
                    platform.getName(), accountName, accountId, action, e.getMessage(), e);
            return false;
        }
    }

    /**
     * 调用 recover-state 接口恢复账号（清除 temp_unschedulable）
     */
    private boolean recoverAccount(Sub2ApiMonitorConfig platform, String accessToken,
                                   int accountId, String accountName) {
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            String recoverUrl = "https://" + extractHost(platform.getLoginUrl())
                    + "/api/v1/admin/accounts/" + accountId + "/recover-state";

            HttpPost httpPost = new HttpPost(recoverUrl);
            httpPost.setHeader("Authorization", "Bearer " + accessToken);
            httpPost.setHeader("Content-Type", "application/json");

            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
                    .setConnectTimeout(CONNECT_TIMEOUT)
                    .setSocketTimeout(SOCKET_TIMEOUT)
                    .build();
            httpPost.setConfig(config);

            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
                logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 恢复响应: {}",
                        platform.getName(), accountName, accountId, responseBody);

                JSONObject json = JSONObject.fromObject(responseBody);
                int code = json.optInt("code", -1);
                if (code == 0) {
                    logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 恢复成功",
                            platform.getName(), accountName, accountId);
                    return true;
                } else {
                    logger.warn("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 恢复失败, code={}, msg={}",
                            platform.getName(), accountName, accountId,
                            code, json.optString("message"));
                    return false;
                }
            }
        } catch (Exception e) {
            logger.error("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 恢复请求异常: {}",
                    platform.getName(), accountName, accountId, e.getMessage(), e);
            return false;
        }
    }

    // ---------------- Quota 重置方法 ----------------

	    /**
	     * 尝试为账号重置 quota
	     * 先查询 rate_limit_reset_credits.available_count，≥1 则调用 reset-quota 接口
	     * @return true 表示已执行重置；false 表示无重置机会或重置失败
	     */
	    private boolean tryResetQuotaForAccount(Sub2ApiMonitorConfig platform, String accessToken,
	                                            int accountId, String accountName) {
	        try {
	            JSONObject quotaData = fetchAccountQuota(platform, accessToken, accountId, accountName);
	            if (quotaData == null) {
	                return false;
	            }

	            JSONObject resetCredits = quotaData.optJSONObject("rate_limit_reset_credits");
	            int availableCount = (resetCredits != null) ? resetCredits.optInt("available_count", 0) : 0;

	            if (availableCount < 1) {
	                logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 无可用重置次数，跳过重置",
	                        platform.getName(), accountName, accountId);
	                return false;
	            }

	            logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 有 {} 次重置机会，开始重置 quota",
	                    platform.getName(), accountName, accountId, availableCount);
	            return resetAccountQuota(platform, accessToken, accountId, accountName);
	        } catch (Exception e) {
	            logger.warn("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 重置 quota 异常: {}",
	                    platform.getName(), accountName, accountId, e.getMessage(), e);
	            return false;
	        }
	    }

	    /**
	     * 查询账号 quota 信息
	     * GET /api/v1/admin/openai/accounts/{accountId}/quota
	     * @return data 节点的 JSONObject，含 rate_limit_reset_credits.available_count
	     */
	    private JSONObject fetchAccountQuota(Sub2ApiMonitorConfig platform, String accessToken,
	                                         int accountId, String accountName) throws IOException {
	        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
	            String quotaUrl = "https://" + extractHost(platform.getLoginUrl())
	                    + "/api/v1/admin/openai/accounts/" + accountId + "/quota";

	            HttpGet httpGet = new HttpGet(quotaUrl);
	            httpGet.setHeader("Authorization", "Bearer " + accessToken);

	            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
	                    .setConnectTimeout(CONNECT_TIMEOUT)
	                    .setSocketTimeout(SOCKET_TIMEOUT)
	                    .build();
	            httpGet.setConfig(config);

	            try (CloseableHttpResponse response = httpClient.execute(httpGet)) {
	                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
	                logger.debug("[sub2api账号恢复] 平台 {} 账号 {} (id={}) quota 响应: {}",
	                        platform.getName(), accountName, accountId, responseBody);

	                JSONObject json = JSONObject.fromObject(responseBody);
	                int code = json.optInt("code", -1);
	                if (code != 0) {
	                    logger.warn("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 查询 quota 返回异常 code={}, msg={}",
	                            platform.getName(), accountName, accountId, code, json.optString("message"));
	                    return null;
	                }
	                return json.optJSONObject("data");
	            }
	        }
	    }

	    /**
	     * 调用 reset-quota 接口重置账号 quota
	     * POST /api/v1/admin/openai/accounts/{accountId}/reset-quota
	     * @return true 表示重置成功
	     */
	    private boolean resetAccountQuota(Sub2ApiMonitorConfig platform, String accessToken,
	                                      int accountId, String accountName) {
	        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
	            String resetUrl = "https://" + extractHost(platform.getLoginUrl())
	                    + "/api/v1/admin/openai/accounts/" + accountId + "/reset-quota";

	            HttpPost httpPost = new HttpPost(resetUrl);
	            httpPost.setHeader("Authorization", "Bearer " + accessToken);
	            httpPost.setHeader("Content-Type", "application/json");

	            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
	                    .setConnectTimeout(CONNECT_TIMEOUT)
	                    .setSocketTimeout(SOCKET_TIMEOUT)
	                    .build();
	            httpPost.setConfig(config);

	            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
	                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
	                logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) reset-quota 响应: {}",
	                        platform.getName(), accountName, accountId, responseBody);

	                JSONObject json = JSONObject.fromObject(responseBody);
	                int code = json.optInt("code", -1);
	                if (code == 0) {
	                    logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) reset-quota 成功",
	                            platform.getName(), accountName, accountId);
	                    return true;
	                } else {
	                    logger.warn("[sub2api账号恢复] 平台 {} 账号 {} (id={}) reset-quota 失败, code={}, msg={}",
	                            platform.getName(), accountName, accountId, code, json.optString("message"));
	                    return false;
	                }
	            }
	        } catch (Exception e) {
	            logger.error("[sub2api账号恢复] 平台 {} 账号 {} (id={}) reset-quota 请求异常: {}",
	                    platform.getName(), accountName, accountId, e.getMessage(), e);
	            return false;
	        }
	    }

	    // ---------------- 删除账号 ----------------

	    /**
	     * 删除 sub2api 账号
	     * DELETE /api/v1/admin/accounts/{accountId}
	     * @return true 表示删除成功
	     */
	    private boolean deleteAccount(Sub2ApiMonitorConfig platform, String accessToken,
	                                  int accountId, String accountName) {
	        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
	            String deleteUrl = "https://" + extractHost(platform.getLoginUrl())
	                    + "/api/v1/admin/accounts/" + accountId;

	            org.apache.http.client.methods.HttpDelete httpDelete = new org.apache.http.client.methods.HttpDelete(deleteUrl);
	            httpDelete.setHeader("Authorization", "Bearer " + accessToken);

	            org.apache.http.client.config.RequestConfig config = org.apache.http.client.config.RequestConfig.custom()
	                    .setConnectTimeout(CONNECT_TIMEOUT)
	                    .setSocketTimeout(SOCKET_TIMEOUT)
	                    .build();
	            httpDelete.setConfig(config);

	            try (CloseableHttpResponse response = httpClient.execute(httpDelete)) {
	                String responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
	                logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 删除响应: {}",
	                        platform.getName(), accountName, accountId, responseBody);

	                JSONObject json = JSONObject.fromObject(responseBody);
	                int code = json.optInt("code", -1);
	                if (code == 0) {
	                    logger.info("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 删除成功",
	                            platform.getName(), accountName, accountId);
	                    return true;
	                } else {
	                    logger.warn("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 删除失败, code={}, msg={}",
	                            platform.getName(), accountName, accountId,
	                            code, json.optString("message"));
	                    return false;
	                }
	            }
	        } catch (Exception e) {
	            logger.error("[sub2api账号恢复] 平台 {} 账号 {} (id={}) 删除请求异常: {}",
	                    platform.getName(), accountName, accountId, e.getMessage(), e);
	            return false;
	        }
	    }

	    // ---------------- 工具方法 ----------------

    /**
     * 判断 temp_unschedulable_until 是否为未来时间
     */
    private boolean isFutureTime(String timeStr) {
        if (timeStr == null || timeStr.isEmpty() || "null".equalsIgnoreCase(timeStr)) {
            return false;
        }
        try {
            ZonedDateTime targetTime = ZonedDateTime.parse(timeStr);
            ZonedDateTime now = ZonedDateTime.now(targetTime.getZone());
            return targetTime.isAfter(now);
        } catch (Exception e) {
            try {
                Instant targetInstant = Instant.parse(timeStr);
                return targetInstant.isAfter(Instant.now());
            } catch (Exception e2) {
                logger.warn("[sub2api账号恢复] 解析时间失败: {} - {}", timeStr, e2.getMessage());
                return false;
            }
        }
    }

    /**
     * 从 loginUrl 中提取 host（包含端口）
     */
    public static String extractHost(String loginUrl) {
        String withoutProtocol = loginUrl.substring(loginUrl.indexOf("://") + 3);
        int pathIndex = withoutProtocol.indexOf("/");
        if (pathIndex > 0) {
            return withoutProtocol.substring(0, pathIndex);
        }
        return withoutProtocol;
    }

    /**
     * 从 SSE 响应中提取错误信息
     */
    private String extractErrorMessage(String responseBody) {
        try {
            String[] lines = responseBody.split("\n");
            for (String line : lines) {
                if (line.startsWith("data: ")) {
                    String jsonStr = line.substring(6).trim();
                    JSONObject json = JSONObject.fromObject(jsonStr);
                    if ("error".equals(json.optString("type"))) {
                        return json.optString("error", "未知错误");
                    }
                }
            }
        } catch (Exception e) {
            // ignore parse errors
        }
        return responseBody.length() > 200 ? responseBody.substring(0, 200) : responseBody;
    }
}
