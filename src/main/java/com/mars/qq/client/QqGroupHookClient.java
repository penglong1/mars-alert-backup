package com.mars.qq.client;

import com.mars.qq.entity.HandoverEmployee;
import com.mars.qq.entity.HandoverGroup;
import com.mars.qq.entity.HandoverInviteResult;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.HttpEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Component
public class QqGroupHookClient {

    // hook 地址直接硬编码，避免遗漏配置导致 hook 调用失败。
    private static final String INVITE_URL = "http://47.117.152.105:8090/api/v1/group/addMembers";
    private static final long INVITE_INTERVAL_MS = 5000L;
    private static final Object INVITE_RATE_LOCK = new Object();
    private static long lastInviteAt = 0L;

    private String getInviteUrl() {
        return INVITE_URL;
    }

    // addMembers 的请求字段名是 groupid，值直接使用 qq_groups.qq。
    // 不要沿用旧接口里的 group_id 字段名。
    // 现在只查企业微信群（qq 以 R: 开头），groupNumber 已自带 R: 前缀，直接使用不再拼接。
    private String buildGroupid(HandoverGroup group) {
        String groupNumber = group.getGroupNumber();
        if (groupNumber != null && groupNumber.startsWith("R:")) {
            return groupNumber;
        }
        // 兜底：旧数据中没有 R: 前缀时补上（当前 SQL 已过滤只取 R: 开头的数据，理论上不会走这里）
        return "R:" + groupNumber;
    }

    // userids 必须是外部机器人接口识别的成员 ID。当前只默认承接 users.qqs，不代表 username/fullname 可以直接传入。
    public List<String> collectInviteUserids(List<HandoverEmployee> employees) {
        return buildUserids(employees);
    }

    private List<String> buildUserids(List<HandoverEmployee> employees) {
        Set<String> useridSet = new LinkedHashSet<String>();
        if (employees == null) {
            return new ArrayList<String>(useridSet);
        }
        for (int i = 0; i < employees.size(); i++) {
            HandoverEmployee employee = employees.get(i);
            if (employee == null) {
                continue;
            }
            int before = useridSet.size();
            addInviteUserids(useridSet, employee.getInviteUserid());
            // users.qqs 为空或只有个人 QQ 号时，用 username 作为企微成员 ID 兜底。
            if (useridSet.size() == before) {
                addInviteUserids(useridSet, employee.getUsername());
            }
        }
        return new ArrayList<String>(useridSet);
    }

    // users.qqs 是杂糅字段，同时包含个人 QQ 号、企微成员 ID、用户名、wxid 等。
    // addMembers 只识别企微成员 ID（168885165332 开头的 16 位纯数字，
    // 或 username 格式的字母组合），过滤掉个人 QQ 号和 wxid，避免传给 hook 接口非预期的 userids。
    private void addInviteUserids(Set<String> useridSet, String rawValue) {
        if (rawValue == null || rawValue.trim().length() == 0) {
            return;
        }
        String[] parts = rawValue.split("[,;，；\\s]+");

        // 第一遍扫描：检查是否包含 16 位企微 ID
        boolean hasWecomId = false;
        for (int i = 0; i < parts.length; i++) {
            String userid = parts[i];
            if (userid != null && userid.trim().length() == 16 && isNumeric(userid.trim())) {
                hasWecomId = true;
                break;
            }
        }

        for (int i = 0; i < parts.length; i++) {
            String userid = parts[i];
            if (userid == null || userid.trim().length() == 0) {
                continue;
            }
            userid = userid.trim();
            // 跳过 wxid 开头的个人微信号
            if (userid.startsWith("wxid")) {
                continue;
            }
            // 16 位纯数字 → 企微外部联系人 ID，保留
            if (userid.length() == 16 && isNumeric(userid)) {
                useridSet.add(userid);
                continue;
            }
            // 纯数字但非 16 位 → 个人 QQ 号，跳过
            if (isNumeric(userid)) {
                continue;
            }
            // 其他非纯数字格式 → username 格式的企微成员 ID（如 lipeng、gebo）
            // 但如果该条记录已经包含 16 位企微 ID，则跳过 username，避免同一人的冗余值
            if (hasWecomId) {
                continue;
            }
            useridSet.add(userid);
        }
    }

    private boolean isNumeric(String str) {
        for (int i = 0; i < str.length(); i++) {
            if (!Character.isDigit(str.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    // 拉群失败不能抛出后中断整个批次；需要记录到每个群的结果，让调用方知道哪些群需要补偿。
    public HandoverInviteResult inviteMembers(HandoverGroup group,
                                              List<HandoverEmployee> employees) {
        HandoverInviteResult result = new HandoverInviteResult();
        result.setUid(group.getUid());
        result.setGroupNumber(group.getGroupNumber());
        result.setGroupName(group.getGroupName());

        if (group.getGroupNumber() == null || group.getGroupNumber().trim().length() == 0) {
            result.setStatus("skipped");
            result.setMessage("qq_groups.qq empty");
            return result;
        }

        // 微信群号带 @chatroom 后缀，不能传给 QQ hook 拉人接口；跳过并标记为 skipped。
        if (group.getGroupNumber().indexOf("@chatroom") >= 0) {
            result.setStatus("skipped");
            result.setMessage("WeChat group, cannot invite via QQ hook");
            return result;
        }

        String groupid = buildGroupid(group);
        List<String> userids = buildUserids(employees);
        result.setGroupid(groupid);
        result.setUserids(userids);

        if (userids.size() == 0) {
            result.setStatus("skipped");
            result.setMessage("invite userids empty");
            return result;
        }

        try {
            JSONObject request = new JSONObject();
            request.put("groupid", groupid);
            request.put("userids", JSONArray.fromObject(userids));

            String response = postJsonWithRateLimit(getInviteUrl(), request.toString());
            result.setStatus(parseInviteStatus(response));
            result.setMessage(response);
            return result;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            result.setStatus("failed");
            result.setMessage("invite rate wait interrupted");
            return result;
        } catch (Exception e) {
            result.setStatus("failed");
            result.setMessage(e.getMessage());
            return result;
        }
    }

    // 全局串行化 hook 调用，避免多个执行入口或多次点击在短时间内集中拉人。
    private void waitForInviteSlot() throws InterruptedException {
        synchronized (INVITE_RATE_LOCK) {
            long now = System.currentTimeMillis();
            long waitMs = lastInviteAt + INVITE_INTERVAL_MS - now;
            if (waitMs > 0) {
                Thread.sleep(waitMs);
            }
            lastInviteAt = System.currentTimeMillis();
        }
    }

    private String postJsonWithRateLimit(String url, String jsonBody) throws Exception {
        synchronized (INVITE_RATE_LOCK) {
            waitForInviteSlot();
            return postJson(url, jsonBody);
        }
    }

    private String postJson(String url, String jsonBody) throws Exception {
        CloseableHttpClient httpClient = null;
        CloseableHttpResponse response = null;

        try {
            httpClient = HttpClients.createDefault();
            HttpPost httpPost = new HttpPost(url);
            httpPost.setHeader("Content-Type", "application/json;charset=UTF-8");
            httpPost.setHeader("Accept", "application/json;charset=UTF-8");

            StringEntity stringEntity = new StringEntity(jsonBody, StandardCharsets.UTF_8);
            stringEntity.setContentType("application/json;charset=UTF-8");
            httpPost.setEntity(stringEntity);

            response = httpClient.execute(httpPost);
            HttpEntity responseEntity = response.getEntity();
            if (responseEntity == null) {
                return "";
            }
            return EntityUtils.toString(responseEntity, StandardCharsets.UTF_8);
        } finally {
            if (response != null) {
                response.close();
            }
            if (httpClient != null) {
                httpClient.close();
            }
        }
    }

    // parseInviteStatus 按 addMembers 的 success 字段判断，同时兼容旧 hook 的 ok/code=0/已在群。
    private String parseInviteStatus(String response) {
        if (response == null || response.trim().length() == 0) {
            return "failed";
        }
        JSONObject json = JSONObject.fromObject(response);
        if (json.containsKey("success") && json.optBoolean("success", false)) {
            return "success";
        }
        String msg = json.containsKey("msg") ? json.getString("msg") : "";
        String code = json.containsKey("code") ? json.getString("code") : "";
        if ("ok".equalsIgnoreCase(msg) || "success".equalsIgnoreCase(msg) || "0".equals(code)
                || (json.containsKey("errno") && json.optInt("errno", -1) == 0)) {
            return "success";
        }
        if (response.indexOf("already") >= 0 || response.indexOf("已在群") >= 0) {
            return "already_member";
        }
        return "failed";
    }
}
