package com.mars.qq.controller;

import com.mars.qq.client.QqGroupHookClient;
import com.mars.qq.dao.HandoverDao;
import com.mars.qq.dao.QqGroupExtensionDao;
import com.mars.qq.entity.HandoverEmployee;
import com.mars.qq.entity.HandoverGroup;
import com.mars.qq.entity.HandoverInviteResult;
import com.mars.ticket.dao.TicketDao;
import com.mars.ticket.entity.Tam;
import com.mars.tools.WechatTool;
import com.mars.util.MarsUtil;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.commons.codec.binary.Base64;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@CrossOrigin
public class QqGroupExtensionController {
    private static final Logger logger = LoggerFactory.getLogger(QqGroupExtensionController.class);
    private static final ExecutorService EXTENSION_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final String CHECK_GROUP_URL = "http://47.117.152.105:8090/api/v1/group/checkGroupExists";
    private static final int CHECK_GROUP_TIMEOUT_MS = 100 * 1000;
    private static final String INVITE_AND_RENAME_URL = "http://47.117.152.105:8090/api/v1/group/inviteAndRename";
    private static final int INVITE_AND_RENAME_TIMEOUT_MS = 5 * 60 * 1000;
    private static final String APPROVAL_BASE = "https://ts.qiniu.io/qq/proposals?extension_token=";
    private static final Pattern TAG = Pattern.compile("<(\\d)-(\\d{6})-(\\d)-(\\d)>$");
    private static final Pattern LEGACY_TAG = Pattern.compile("<\\d+>$");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final TimeZone BUSINESS_TIMEZONE = TimeZone.getTimeZone("Asia/Shanghai");
    private static final String[] EXTRA_USERIDS = {
            "1688851854837434", "1688851653324444", "1688851136652705"
    };

    @Autowired private QqGroupExtensionDao extensionDao;
    @Autowired private TicketDao ticketDao;
    @Autowired private HandoverDao handoverDao;
    @Autowired private QqGroupHookClient hookClient;

    @RequestMapping(value = "api/mars_alert/qq/groupExtension/request", method = RequestMethod.POST,
            produces = "application/json;charset=UTF-8")
    public String requestExtension(@RequestBody String body) {
        try {
            JSONObject input = JSONObject.fromObject(body);
            String groupNumber = input.optString("group_number", "").trim();
            String proposer = input.optString("proposer", "").trim();
            if (groupNumber.isEmpty() || proposer.isEmpty() || groupNumber.contains("@chatroom")) {
                return error("群号或申请人无效");
            }
            Map<String, String> group = extensionDao.findSalesGroup(groupNumber, proposer);
            if (group == null) return error("该群不在当前销售名下");
            String groupId = normalizeGroupId(groupNumber);
            JSONObject presence = checkGroup(groupId);
            if (!presence.optBoolean("exists", false)) return error("请销售先把 tsbot 拉进群内，再申请延期");
            String currentName = presence.optString("nick_name", "").trim();
            if (currentName.isEmpty()) return error("机器人未返回当前群名，请稍后重试");
            if (!isExpired(currentName)) {
                inviteOwners(group.get("uid"), groupNumber, currentName);
                return error("销售群没有过期，无需延期");
            }

            byte[] secret = new byte[32];
            RANDOM.nextBytes(secret);
            String token = Base64.encodeBase64URLSafeString(secret);
            long id;
            try {
                id = extensionDao.create(groupNumber, group.get("uid"), currentName, proposer, hash(token));
            } catch (java.sql.SQLIntegrityConstraintViolationException e) {
                return error("该群已有待审批的延期申请，请勿重复提交");
            }
            String message = "**销售群延期审批**\n> UID：" + group.get("uid") + "\n> 群名：" + currentName
                    + "\n> 申请人：" + proposer + "\n> [点击审批（同意/不同意）](" + APPROVAL_BASE + token + ")";
            try {
                sendApprovalMessage(message);
            } catch (Exception e) {
                extensionDao.finishPendingNotification(id, "企业微信审批通知发送失败");
                throw e;
            }
            JSONObject result = ok("延期申请已提交，等待审批");
            result.put("id", id);
            return result.toString();
        } catch (Exception e) {
            logger.error("[groupExtension/request] failed", e);
            return error("延期申请失败，请联系管理员查看日志");
        }
    }

    @RequestMapping(value = "api/mars_alert/qq/groupExtension/review", method = RequestMethod.GET,
            produces = "application/json;charset=UTF-8")
    public String reviewDetail(HttpServletRequest request) {
        try {
            String token = request.getParameter("token");
            if (!validToken(token)) return error("审批链接无效");
            Map<String, Object> record = extensionDao.findByToken(hash(token));
            if (record == null) return error("审批链接无效");
            record.put("history", extensionDao.listHistoryByGroup((String) record.get("group_number"), ((Number) record.get("id")).longValue()));
            JSONObject result = ok("ok");
            result.put("data", JSONObject.fromObject(record));
            return result.toString();
        } catch (Exception e) {
            logger.error("[groupExtension/review] detail failed", e);
            return error("加载审批信息失败");
        }
    }

    @RequestMapping(value = "api/mars_alert/qq/groupExtension/review", method = RequestMethod.POST,
            produces = "application/json;charset=UTF-8")
    public String review(@RequestBody String body) {
        long id = 0;
        Map<String, Object> record = null;
        try {
            JSONObject input = JSONObject.fromObject(body);
            String token = input.optString("token", "");
            String decision = input.optString("decision", "");
            if (!validToken(token) || !("approve".equals(decision) || "reject".equals(decision))) {
                return error("审批参数无效");
            }
            String tokenHash = hash(token);
            record = extensionDao.findByToken(tokenHash);
            if (record == null) return error("审批链接无效");
            if (!extensionDao.claim(tokenHash)) return error("申请已处理或审批链接已过期");
            id = ((Number) record.get("id")).longValue();
            if ("reject".equals(decision)) {
                extensionDao.finish(id, "rejected", null, "审批人不同意延期");
                notifyProposer(record, "rejected", "审批人不同意延期", null);
                return ok("已拒绝延期").toString();
            }
            String groupNumber = (String) record.get("group_number");
            JSONObject presence = checkGroup(normalizeGroupId(groupNumber));
            if (!presence.optBoolean("exists", false)) throw new IllegalStateException("tsbot 已不在群内，请重新申请");
            String currentName = presence.optString("nick_name", "").trim();
            if (currentName.isEmpty()) throw new IllegalStateException("无法获取当前群名");
            String uid = (String) record.get("uid");
            List<String> userids = hookClient.collectInviteUserids(loadInviteEmployees(uid));
            if (userids.isEmpty()) throw new IllegalStateException("拉群成员为空");
            String newName = renewedName(currentName);
            final JSONObject payload = new JSONObject();
            payload.put("group_id", normalizeGroupId(groupNumber));
            payload.put("userids", JSONArray.fromObject(userids));
            payload.put("group_name", newName);
            final long asyncId = id;
            final Map<String, Object> asyncRecord = record;
            final String asyncGroupNumber = groupNumber;
            final String asyncNewName = newName;
            logger.info("[groupExtension/review] submit inviteAndRename group={} name={}", asyncGroupNumber, asyncNewName);
            EXTENSION_EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        JSONObject remote = postJson(INVITE_AND_RENAME_URL, payload, INVITE_AND_RENAME_TIMEOUT_MS);
                        logger.info("[groupExtension/review] inviteAndRename group={} response={}", asyncGroupNumber, remote);
                        String note = "已拉主备负责人及指定成员入群，续期一个月";
                        extensionDao.finish(asyncId, "approved", asyncNewName, note);
                        notifyProposer(asyncRecord, "approved", note, asyncNewName);
                    } catch (Exception e) {
                        logger.error("[groupExtension/review] async inviteAndRename failed id=" + asyncId, e);
                        try { extensionDao.finish(asyncId, "failed", null, e.getMessage()); }
                        catch (Exception updateError) { logger.error("[groupExtension/review] status update failed", updateError); }
                        try { notifyProposer(asyncRecord, "failed", e.getMessage(), null); }
                        catch (Exception notifyError) { logger.error("[groupExtension/review] notify failed", notifyError); }
                    }
                }
            });
            JSONObject result = ok("正在处理，请耐心等待");
            result.put("accepted", true);
            result.put("message", "正在处理，请耐心等待");
            result.put("group_name", newName);
            return result.toString();
        } catch (Exception e) {
            logger.error("[groupExtension/review] approval failed id=" + id, e);
            if (id != 0) {
                try { extensionDao.finish(id, "failed", null, e.getMessage()); }
                catch (Exception updateError) { logger.error("[groupExtension/review] status update failed", updateError); }
                try { notifyProposer(record, "failed", e.getMessage(), null); }
                catch (Exception notifyError) { logger.error("[groupExtension/review] notify failed", notifyError); }
            }
            return error(e instanceof IllegalStateException ? e.getMessage() : "延期执行失败，请联系管理员查看日志");
        }
    }

    private void inviteOwners(String uid, String groupNumber, String currentName) throws Exception {
        List<HandoverEmployee> employees = loadInviteEmployees(uid);
        HandoverGroup group = new HandoverGroup();
        group.setUid(uid);
        group.setGroupNumber(groupNumber);
        group.setGroupName(currentName);
        HandoverInviteResult invite = hookClient.inviteMembers(group, employees);
        if (!("success".equals(invite.getStatus()) || "already_member".equals(invite.getStatus()))) {
            throw new IllegalStateException("拉群失败：" + invite.getMessage());
        }
    }

    private List<HandoverEmployee> loadInviteEmployees(String uid) throws Exception {
        Tam tam = ticketDao.getTam(uid);
        if (tam.getTam() == null || tam.getTam().trim().isEmpty() || tam.getTamB() == null || tam.getTamB().trim().isEmpty()) {
            throw new IllegalStateException("客户主备负责人不完整，无法拉群");
        }
        List<HandoverEmployee> employees = new ArrayList<HandoverEmployee>();
        employees.add(loadEmployee(tam.getTam()));
        employees.add(loadEmployee(tam.getTamB()));
        for (String userid : EXTRA_USERIDS) {
            HandoverEmployee employee = new HandoverEmployee();
            employee.setInviteUserid(userid);
            employees.add(employee);
        }
        return employees;
    }

    private HandoverEmployee loadEmployee(String username) throws Exception {
        HandoverEmployee employee = handoverDao.getEmployeeByUsername(username);
        if (employee == null || !hasInviteUserid(employee.getInviteUserid())) {
            throw new IllegalStateException("负责人 " + username + " 缺少企微成员 ID");
        }
        return employee;
    }

    private static boolean hasInviteUserid(String raw) {
        if (raw == null) return false;
        for (String part : raw.split("[,;，；\\s]+")) {
            if (part.matches("[0-9]{16}") || part.matches("[A-Za-z][A-Za-z0-9_]*")) return true;
        }
        return false;
    }

    private static void notifyProposer(Map<String, Object> record, String status, String note, String newName) {
        if (record == null) return;
        String proposer = String.valueOf(record.get("proposer"));
        if (proposer == null || proposer.trim().isEmpty() || "null".equals(proposer)) return;
        String title;
        if ("approved".equals(status)) title = "销售群延期已通过";
        else if ("rejected".equals(status)) title = "销售群延期未通过";
        else title = "销售群延期处理失败";
        StringBuilder message = new StringBuilder();
        message.append("**").append(title).append("**\n");
        message.append("> UID：").append(valueOf(record.get("uid"))).append("\n");
        message.append("> 群号：").append(valueOf(record.get("group_number"))).append("\n");
        message.append("> 群名：").append(valueOf(record.get("group_name"))).append("\n");
        if (newName != null && !newName.trim().isEmpty()) {
            message.append("> 延期后群名：").append(newName).append("\n");
        }
        if (note != null && !note.trim().isEmpty()) {
            message.append("> 处理结果：").append(note);
        }
        try {
            WechatTool.sendMarkDownToPerson(message.toString(), proposer);
        } catch (Exception e) {
            logger.error("[groupExtension] notify proposer={} failed", proposer, e);
        }
    }

    private static String valueOf(Object value) {
        return value == null ? "-" : String.valueOf(value);
    }

    private static void sendApprovalMessage(String message) throws Exception {
        JSONObject markdown = new JSONObject();
        markdown.put("content", message);
        JSONObject payload = new JSONObject();
        payload.put("touser", "gebo|lipeng");
        payload.put("msgtype", "markdown");
        payload.put("agentid", MarsUtil.getPropertiesValue("params.WechatTool.agentid"));
        payload.put("markdown", markdown);
        JSONObject response = postJson("https://qyapi.weixin.qq.com/cgi-bin/message/send?access_token="
                + WechatTool.getWechatToken(), payload);
        if (response.optInt("errcode", -1) != 0) {
            throw new IllegalStateException("企业微信通知失败：" + response.toString());
        }
    }

    private static String normalizeGroupId(String groupNumber) {
        return groupNumber.startsWith("R:") ? groupNumber : "R:" + groupNumber;
    }

    private static boolean isExpired(String name) {
        Matcher match = TAG.matcher(name);
        if (!match.find()) return true;
        if (!"0".equals(match.group(1)) || !"0".equals(match.group(3))) return false;
        String deadline = match.group(2);
        try {
            SimpleDateFormat dateFormat = new SimpleDateFormat("yyMMdd");
            dateFormat.setTimeZone(BUSINESS_TIMEZONE);
            dateFormat.setLenient(false);
            dateFormat.parse(deadline);
            return deadline.compareTo(dateFormat.format(Calendar.getInstance(BUSINESS_TIMEZONE).getTime())) < 0;
        } catch (Exception e) {
            return true;
        }
    }

    private static String renewedName(String name) {
        String base = TAG.matcher(name).replaceFirst("");
        base = LEGACY_TAG.matcher(base).replaceFirst("");
        Calendar nextMonth = Calendar.getInstance(BUSINESS_TIMEZONE);
        nextMonth.add(Calendar.MONTH, 1);
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyMMdd");
        dateFormat.setTimeZone(BUSINESS_TIMEZONE);
        return base.trim() + "<0-" + dateFormat.format(nextMonth.getTime()) + "-0-1>";
    }

    private static JSONObject checkGroup(String groupId) throws Exception {
        JSONObject request = new JSONObject();
        request.put("group_id", groupId);
        JSONObject response = postJson(CHECK_GROUP_URL, request, CHECK_GROUP_TIMEOUT_MS);
        if (!response.containsKey("exists")) {
            throw new IllegalStateException("机器人群检查失败：" + response.toString());
        }
        return response;
    }

    static void ensureUpdateGroupNameOk(JSONObject response) {
        if (response == null || response.isNullObject() || response.isEmpty()) {
            throw new IllegalStateException("修改群标记失败：空响应");
        }
        if (!response.containsKey("errno")) {
            throw new IllegalStateException("修改群标记失败：缺少 errno，响应=" + response);
        }
        int errno = response.optInt("errno", -1);
        if (errno == 0) return;
        String errmsg = response.optString("errmsg", "").trim();
        throw new IllegalStateException("修改群标记失败：" + (errmsg.isEmpty() ? response.toString() : errmsg));
    }

    private static JSONObject postJson(String url, JSONObject payload) throws Exception {
        return postJson(url, payload, 15000);
    }

    private static JSONObject postJson(String url, JSONObject payload, int socketTimeoutMs) throws Exception {
        RequestConfig config = RequestConfig.custom().setConnectTimeout(5000).setSocketTimeout(socketTimeoutMs).build();
        try (CloseableHttpClient client = HttpClients.custom().setDefaultRequestConfig(config).build()) {
            HttpPost request = new HttpPost(url);
            request.setHeader("Content-Type", "application/json;charset=UTF-8");
            request.setEntity(new StringEntity(payload.toString(), StandardCharsets.UTF_8));
            try (CloseableHttpResponse response = client.execute(request)) {
                int status = response.getStatusLine().getStatusCode();
                String body = response.getEntity() == null ? "" : EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
                String trimmed = body == null ? "" : body.trim();
                if (status != 200) {
                    throw new IllegalStateException("机器人接口不可用：" + response.getStatusLine() + " body=" + trimmed);
                }
                if (trimmed.isEmpty() || trimmed.charAt(0) != '{') {
                    throw new IllegalStateException("机器人接口返回非 JSON：" + trimmed);
                }
                return JSONObject.fromObject(trimmed);
            }
        }
    }

    private static boolean validToken(String token) {
        return token != null && token.matches("[A-Za-z0-9_-]{43}");
    }

    private static String hash(String token) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte value : digest) hex.append(String.format("%02x", value & 0xff));
        return hex.toString();
    }

    private static JSONObject ok(String info) {
        JSONObject result = new JSONObject();
        result.put("msg", "ok");
        result.put("info", info);
        return result;
    }

    private static String error(String info) {
        JSONObject result = new JSONObject();
        result.put("msg", "err");
        result.put("info", info);
        return result.toString();
    }
}
