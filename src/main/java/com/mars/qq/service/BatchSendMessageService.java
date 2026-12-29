package com.mars.qq.service;

import com.mars.qq.dao.QqGroupDao;
import com.mars.util.MarsUtil;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 模型通知批量发送。
 * updatemodel 且只有 uids：按 UID 反查群。
 * updatemodel 且只有 name：直接查该节点名单。
 * updatemodel 同时带 uids 和 name：节点名单和 UID 反查结果做并集，按群号去重。
 * updatemodeltoka：忽略 name，按 UID 发送，并额外补查 ka。
 * 群消息一次只发一个群，群与群之间随机等待 1000–3000 毫秒。
 */
public class BatchSendMessageService {
    private static final Logger logger = LoggerFactory.getLogger(BatchSendMessageService.class);
    public static final String TYPE_UPDATE = "updatemodel";
    public static final String TYPE_UPDATE_KA = "updatemodeltoka";
    public static final String ALL_AUDIENCE = "ka";
    static final int MIN_GAP_MS = 1000;
    static final int MAX_GAP_MS = 3000;
    private static final String DEFAULT_CONTACTS_URL =
            "https://ts.qiniu.io/api/middle-platform-contacts";
    private static final String LOCAL_SEND_MESSAGE_URL = "http://47.117.152.105:8090/api/v1/group/sendMessage";
    private static final int LOCAL_SEND_TIMEOUT_MS = 5 * 60 * 1000;

    private final QqGroupDao qqGroupDao;

    public BatchSendMessageService(QqGroupDao qqGroupDao) {
        this.qqGroupDao = qqGroupDao;
    }

    public void run(List<String> uids, String message, String audience) {
        String name = audience == null ? "" : audience.trim();
        try {
            JSONObject contacts;
            if (name.isEmpty()) {
                contacts = new JSONObject();
                contacts.put("groups", new JSONArray());
                contacts.put("webhooks", new JSONArray());
            } else {
                contacts = fetchContacts(name);
            }
            Plan plan = planTargets(contacts, uids, qqGroupDao);
            JSONArray webhooks = contacts.optJSONArray("webhooks");
            logger.info("[batchsendMessage] audience={} productUids={} coveredUids={} lookupUids={} groups={} webhooks={}",
                    name, uids.size(), plan.coveredUids.size(), plan.lookupUids, plan.targets.size(),
                    webhooks == null ? 0 : webhooks.size());
            sendWebhooks(webhooks, message);
            sendGroups(plan.targets, message);
            logger.info("[batchsendMessage] done uids={} groups={}", uids.size(), plan.targets.size());
        } catch (Exception e) {
            logger.error("[batchsendMessage] failed, no fallback lookup", e);
        }
    }

    public static List<String> normalizeUids(JSONArray raw) {
        LinkedHashSet<String> uids = new LinkedHashSet<String>();
        if (raw == null) {
            return new ArrayList<String>();
        }
        for (int i = 0; i < raw.size(); i++) {
            String uid = String.valueOf(raw.get(i)).trim();
            if (uid.isEmpty() || "null".equals(uid)) {
                continue;
            }
            uids.add(uid);
        }
        return new ArrayList<String>(uids);
    }

    static Plan planTargets(JSONObject contacts, List<String> productUids, QqGroupDao dao) throws Exception {
        LinkedHashMap<String, GroupTarget> byGroup = new LinkedHashMap<String, GroupTarget>();
        LinkedHashSet<String> coveredUids = new LinkedHashSet<String>();
        JSONArray groups = contacts.optJSONArray("groups");
        if (groups != null) {
            for (int i = 0; i < groups.size(); i++) {
                JSONObject group = groups.getJSONObject(i);
                String groupId = toLocalGroupId(group.optString("group_no", ""));
                if (groupId.isEmpty()) {
                    continue;
                }
                GroupTarget target = byGroup.get(groupId);
                if (target == null) {
                    target = new GroupTarget(groupId);
                    byGroup.put(groupId, target);
                }
                JSONArray uids = group.optJSONArray("uid");
                if (uids != null) {
                    for (int j = 0; j < uids.size(); j++) {
                        String uid = String.valueOf(uids.get(j)).trim();
                        if (isPositiveUid(uid)) {
                            coveredUids.add(uid);
                        }
                    }
                }
                JSONArray nicknames = group.optJSONArray("nickname");
                if (nicknames != null) {
                    for (int j = 0; j < nicknames.size(); j++) {
                        String nickname = String.valueOf(nicknames.get(j)).trim();
                        if (!nickname.isEmpty() && !target.mentions.contains(nickname)) {
                            target.mentions.add(nickname);
                        }
                    }
                }
            }
        }

        List<String> lookupUids = new ArrayList<String>();
        for (String uid : productUids) {
            if (coveredUids.contains(uid) || dao == null) {
                continue;
            }
            lookupUids.add(uid);
            List<Map<String, Object>> found = dao.getExternalGroupsByUid(uid);
            for (Map<String, Object> group : found) {
                String groupId = toLocalGroupId(group.get("group_number") == null ? "" : String.valueOf(group.get("group_number")));
                if (groupId.isEmpty() || byGroup.containsKey(groupId)) {
                    continue;
                }
                byGroup.put(groupId, new GroupTarget(groupId));
            }
        }
        Plan plan = new Plan();
        plan.targets = new ArrayList<GroupTarget>(byGroup.values());
        plan.coveredUids = new ArrayList<String>(coveredUids);
        plan.lookupUids = lookupUids;
        return plan;
    }

    static String toLocalGroupId(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.isEmpty() || value.contains("@chatroom")) {
            return "";
        }
        if (value.startsWith("R:")) {
            String body = value.substring(2).trim();
            return body.matches("\\d+") ? "R:" + body : "";
        }
        return value.matches("\\d+") ? "R:" + value : "";
    }

    static String webhookPlatform(String address) {
        try {
            String host = new URI(address).getHost();
            if (host == null) {
                return "";
            }
            host = host.toLowerCase();
            if ("open.feishu.cn".equals(host)) {
                return "feishu";
            }
            if ("oapi.dingtalk.com".equals(host)) {
                return "dingtalk";
            }
            if ("kim-robot.kwaitalk.com".equals(host)) {
                return "kim";
            }
            return "";
        } catch (Exception e) {
            return "";
        }
    }

    static JSONObject webhookPayload(String platform, String message) {
        JSONObject payload = new JSONObject();
        if ("feishu".equals(platform)) {
            JSONObject content = new JSONObject();
            content.put("text", message);
            payload.put("msg_type", "text");
            payload.put("content", content);
            return payload;
        }
        JSONObject text = new JSONObject();
        text.put("content", message);
        payload.put("msgtype", "text");
        payload.put("text", text);
        return payload;
    }

    static int nextGapMs() {
        return ThreadLocalRandom.current().nextInt(MIN_GAP_MS, MAX_GAP_MS + 1);
    }

    public static String resolveAudience(String type, String requestedName) {
        if (TYPE_UPDATE_KA.equals(type)) {
            return ALL_AUDIENCE;
        }
        return requestedName == null ? "" : requestedName.trim();
    }

    public static String validateRequest(String message, String type, String name, List<String> uids) {
        if (message == null || message.trim().isEmpty()) {
            return "message 不能为空";
        }
        if (!TYPE_UPDATE.equals(type) && !TYPE_UPDATE_KA.equals(type)) {
            return "type 只能是 updatemodel 或 updatemodeltoka";
        }
        boolean hasUids = uids != null && !uids.isEmpty();
        boolean hasName = name != null && !name.trim().isEmpty();
        if (TYPE_UPDATE_KA.equals(type) && !hasUids) {
            return "uids 不能为空";
        }
        if (TYPE_UPDATE.equals(type) && !hasUids && !hasName) {
            return "uids 和 name 不能同时为空";
        }
        return "";
    }

    static String contactsUrl(String configuredUrl, String audience) {
        String base = firstNonEmpty(configuredUrl, DEFAULT_CONTACTS_URL);
        return replaceQueryName(base, audience == null ? "" : audience.trim());
    }

    static String replaceQueryName(String url, String name) {
        String encoded;
        try {
            encoded = URLEncoder.encode(name, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            encoded = name;
        }
        int queryStart = url.indexOf('?');
        String path = queryStart < 0 ? url : url.substring(0, queryStart);
        String query = queryStart < 0 ? "" : url.substring(queryStart + 1);
        StringBuilder next = new StringBuilder();
        boolean replaced = false;
        if (!query.isEmpty()) {
            String[] parts = query.split("&");
            for (int i = 0; i < parts.length; i++) {
                String part = parts[i];
                if (part.isEmpty()) {
                    continue;
                }
                if (next.length() > 0) {
                    next.append('&');
                }
                if (part.startsWith("name=") || "name".equals(part)) {
                    next.append("name=").append(encoded);
                    replaced = true;
                } else {
                    next.append(part);
                }
            }
        }
        if (!replaced) {
            if (next.length() > 0) {
                next.append('&');
            }
            next.append("name=").append(encoded);
        }
        return path + "?" + next.toString();
    }

    private JSONObject fetchContacts(String audience) throws Exception {
        String configured = MarsUtil.getPropertiesValue("params.BatchSend.contactsUrl");
        String url = contactsUrl(configured, audience);
        RequestConfig config = RequestConfig.custom().setConnectTimeout(10000)
                .setConnectionRequestTimeout(10000).setSocketTimeout(30000).build();
        try (CloseableHttpClient client = HttpClients.custom().setDefaultRequestConfig(config).build()) {
            HttpGet get = new HttpGet(url);
            get.setHeader("Authorization", "Bearer dr-b9719b810e459da5e78d689f7d3af5b15e75f5ad876d9036b17158f3c8bbd229");
            try (CloseableHttpResponse response = client.execute(get)) {
                int status = response.getStatusLine().getStatusCode();
                String body = response.getEntity() == null ? "" : EntityUtils.toString(response.getEntity(), "UTF-8");
                if (status < 200 || status >= 300) {
                    throw new IllegalStateException("拉取补充名单失败 HTTP " + status);
                }
                JSONObject json = JSONObject.fromObject(body);
                if (json.has("error")) {
                    throw new IllegalStateException("拉取补充名单失败: " + json.optString("error"));
                }
                return json;
            }
        }
    }

    private void sendWebhooks(JSONArray webhooks, String message) {
        if (webhooks == null) {
            return;
        }
        LinkedHashSet<String> seen = new LinkedHashSet<String>();
        for (int i = 0; i < webhooks.size(); i++) {
            JSONObject item = webhooks.getJSONObject(i);
            String address = item.optString("address", "").trim();
            if (address.isEmpty() || !seen.add(address)) {
                continue;
            }
            String platform = webhookPlatform(address);
            if (platform.isEmpty()) {
                logger.warn("[batchsendMessage] skip unknown webhook host");
                continue;
            }
            try {
                postJson(address, webhookPayload(platform, message).toString(), 15000);
                logger.info("[batchsendMessage] webhook sent platform={}", platform);
            } catch (Exception e) {
                logger.error("[batchsendMessage] webhook failed platform=" + platform, e);
            }
        }
    }

    private void sendGroups(List<GroupTarget> targets, String message) {
        for (int i = 0; i < targets.size(); i++) {
            GroupTarget target = targets.get(i);
            JSONObject payload = new JSONObject();
            JSONArray groupIDs = new JSONArray();
            groupIDs.add(target.groupId);
            payload.put("groupIDs", groupIDs);
            payload.put("message", message);
            if (!target.mentions.isEmpty()) {
                payload.put("mentions", JSONArray.fromObject(target.mentions));
            }
            try {
                String remote = postJson(LOCAL_SEND_MESSAGE_URL, payload.toString(), LOCAL_SEND_TIMEOUT_MS);
                logger.info("[batchsendMessage] group={} mentions={} response {}",
                        target.groupId, target.mentions.size(), remote);
            } catch (Exception e) {
                logger.error("[batchsendMessage] group failed " + target.groupId, e);
            }
            if (i < targets.size() - 1) {
                sleepGap();
            }
        }
    }

    private void sleepGap() {
        int gap = nextGapMs();
        try {
            Thread.sleep(gap);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static String postJson(String url, String jsonBody, int timeoutMs) throws Exception {
        RequestConfig config = RequestConfig.custom().setConnectTimeout(timeoutMs)
                .setConnectionRequestTimeout(timeoutMs).setSocketTimeout(timeoutMs).build();
        try (CloseableHttpClient client = HttpClients.custom().setDefaultRequestConfig(config).build()) {
            HttpPost post = new HttpPost(url);
            post.setHeader("Content-Type", "application/json; charset=UTF-8");
            post.setEntity(new StringEntity(jsonBody, "UTF-8"));
            try (CloseableHttpResponse response = client.execute(post)) {
                return response.getEntity() == null ? "" : EntityUtils.toString(response.getEntity(), "UTF-8");
            }
        }
    }

    private static boolean isPositiveUid(String uid) {
        return uid != null && uid.matches("[1-9]\\d*");
    }

    private static String firstNonEmpty(String... values) {
        if (values == null) {
            return "";
        }
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) {
                return value.trim();
            }
        }
        return "";
    }

    static final class GroupTarget {
        final String groupId;
        final List<String> mentions = new ArrayList<String>();

        GroupTarget(String groupId) {
            this.groupId = groupId;
        }
    }

    static final class Plan {
        List<GroupTarget> targets = new ArrayList<GroupTarget>();
        List<String> coveredUids = new ArrayList<String>();
        List<String> lookupUids = new ArrayList<String>();
    }
}
