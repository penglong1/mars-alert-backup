package com.mars.qq.controller;

import com.mars.qq.client.QqGroupHookClient;
import com.mars.qq.dao.QqDao;
import com.mars.qq.entity.ActiveLowRankGroup;
import com.mars.qq.entity.HandoverEmployee;
import com.mars.qq.entity.HandoverGroup;
import com.mars.qq.entity.HandoverInviteResult;
import com.mars.ticket.controller.TicketController;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

@RestController
public class ActiveLowRankInviteController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    private static final int DEFAULT_LIMIT = 500;
    private static final long DEFAULT_WINDOW_SECONDS = 7L * 24L * 60L * 60L;
    private static final String TARGET_AD_NAME = "技术支持-AD";
    private static final String TARGET_AD_USERID = "1688851854837434";
    private static final AtomicBoolean EXECUTE_RUNNING = new AtomicBoolean(false);

    @Autowired
    private QqDao qqDao;

    @Autowired
    private QqGroupHookClient qqGroupHookClient;

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/activeLowRankInvitePreview", produces = "application/json;charset=UTF-8")
    public String preview(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                          HttpServletResponse response) {
        logger.info("[api/mars_alert/qq/activeLowRankInvitePreview] body:" + body);
        try {
            InviteRequest inviteRequest = parseInviteRequest(parseBody(body), false);
            FilterResult filterResult = queryAndFilterGroups(inviteRequest);

            JSONObject data = new JSONObject();
            data.put("candidate_group_count", filterResult.groups.size());
            data.put("target_ad", buildTargetAdJson());
            data.put("groups", JSONArray.fromObject(filterResult.groups));
            data.put("warnings", filterResult.warnings);

            JSONObject ret = new JSONObject();
            ret.put("msg", "ok");
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/activeLowRankInvitePreview] err", e);
            return error(e);
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/activeLowRankInviteExecute", produces = "application/json;charset=UTF-8")
    public String execute(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                          HttpServletResponse response) {
        logger.info("[api/mars_alert/qq/activeLowRankInviteExecute] body:" + body);
        if (!EXECUTE_RUNNING.compareAndSet(false, true)) {
            return error(new IllegalStateException("activeLowRankInviteExecute is running, please retry later"));
        }
        try {
            InviteRequest inviteRequest = parseInviteRequest(parseBody(body), true);
            FilterResult filterResult = queryAndFilterGroups(inviteRequest);
            List<HandoverInviteResult> inviteResults = inviteGroups(filterResult.groups, buildTargetEmployees());

            JSONObject data = new JSONObject();
            data.put("candidate_group_count", filterResult.groups.size());
            data.put("target_ad", buildTargetAdJson());
            data.put("success_count", countSuccess(inviteResults));
            data.put("skipped_count", countStatus(inviteResults, "skipped"));
            data.put("failed_count", countFailed(inviteResults));
            data.put("groups", JSONArray.fromObject(filterResult.groups));
            data.put("warnings", filterResult.warnings);
            data.put("invite_results", JSONArray.fromObject(inviteResults));

            logger.info("[api/mars_alert/qq/activeLowRankInviteExecute] operator:" + inviteRequest.operator +
                    ", groups:" + filterResult.groups.size() + ", targetAd:" + TARGET_AD_USERID);

            JSONObject ret = new JSONObject();
            ret.put("msg", "ok");
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/activeLowRankInviteExecute] err", e);
            return error(e);
        } finally {
            EXECUTE_RUNNING.set(false);
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/activeLowRankInviteExecuteOne", produces = "application/json;charset=UTF-8")
    public String executeOne(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                             HttpServletResponse response) {
        logger.info("[api/mars_alert/qq/activeLowRankInviteExecuteOne] body:" + body);
        if (!EXECUTE_RUNNING.compareAndSet(false, true)) {
            return error(new IllegalStateException("activeLowRankInviteExecute is running, please retry later"));
        }
        try {
            JSONObject bodyJson = parseBody(body);
            InviteRequest inviteRequest = parseInviteRequest(bodyJson, true);
            String groupNumber = getRequiredString(bodyJson, "group_number");
            FilterResult filterResult = queryAndFilterGroups(inviteRequest);
            ActiveLowRankGroup targetGroup = findGroupByNumber(filterResult.groups, groupNumber);
            if (targetGroup == null) {
                throw new IllegalArgumentException("group_number not in current candidate groups");
            }

            List<ActiveLowRankGroup> groups = new ArrayList<ActiveLowRankGroup>();
            groups.add(targetGroup);
            List<HandoverInviteResult> inviteResults = inviteGroups(groups, buildTargetEmployees());

            JSONObject data = new JSONObject();
            data.put("candidate_group_count", groups.size());
            data.put("target_ad", buildTargetAdJson());
            data.put("success_count", countSuccess(inviteResults));
            data.put("skipped_count", countStatus(inviteResults, "skipped"));
            data.put("failed_count", countFailed(inviteResults));
            data.put("group", JSONObject.fromObject(targetGroup));
            data.put("groups", JSONArray.fromObject(groups));
            data.put("warnings", filterResult.warnings);
            data.put("invite_results", JSONArray.fromObject(inviteResults));

            logger.info("[api/mars_alert/qq/activeLowRankInviteExecuteOne] operator:" + inviteRequest.operator +
                    ", groupNumber:" + groupNumber + ", targetAd:" + TARGET_AD_USERID);

            JSONObject ret = new JSONObject();
            ret.put("msg", "ok");
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/activeLowRankInviteExecuteOne] err", e);
            return error(e);
        } finally {
            EXECUTE_RUNNING.set(false);
        }
    }

    private FilterResult queryAndFilterGroups(InviteRequest inviteRequest) throws Exception {
        List<ActiveLowRankGroup> activeGroups = qqDao.getActiveCustomerGroupsForInvite(
                inviteRequest.startTs, inviteRequest.endTs, inviteRequest.limit);
        FilterResult filterResult = new FilterResult();
        Map<String, String> levelCache = new HashMap<String, String>();
        Map<String, String> levelErrorCache = new HashMap<String, String>();

        for (int i = 0; i < activeGroups.size(); i++) {
            ActiveLowRankGroup group = activeGroups.get(i);
            String uid = group.getUid();
            String level = levelCache.get(uid);
            String levelError = levelErrorCache.get(uid);

            if (!levelCache.containsKey(uid) && !levelErrorCache.containsKey(uid)) {
                try {
                    level = TicketController.getCurrentLevel(uid);
                    if (level == null || level.trim().length() == 0) {
                        levelError = "level empty";
                        levelErrorCache.put(uid, levelError);
                    } else {
                        levelCache.put(uid, level);
                    }
                } catch (Exception e) {
                    levelError = e.getMessage();
                    if (levelError == null || levelError.trim().length() == 0) {
                        levelError = e.getClass().getName();
                    }
                    levelErrorCache.put(uid, levelError);
                }
            }

            group.setCurrentLevel(level);
            group.setLevelError(levelError);
            if (levelError == null && isL5OrBelow(level)) {
                filterResult.groups.add(group);
            } else if (levelError != null) {
                filterResult.warnings.add("uid " + uid + " group " + group.getGroupNumber() +
                        " skipped: " + levelError);
            }
        }

        if (filterResult.groups.size() == 0) {
            filterResult.warnings.add("no active L5-or-below customer groups found");
        }
        return filterResult;
    }

    private List<HandoverInviteResult> inviteGroups(List<ActiveLowRankGroup> groups,
                                                    List<HandoverEmployee> employees) {
        List<HandoverInviteResult> results = new ArrayList<HandoverInviteResult>();
        for (int i = 0; i < groups.size(); i++) {
            results.add(qqGroupHookClient.inviteMembers(toHandoverGroup(groups.get(i)), employees));
        }
        return results;
    }

    private HandoverGroup toHandoverGroup(ActiveLowRankGroup activeGroup) {
        HandoverGroup group = new HandoverGroup();
        group.setUid(activeGroup.getUid());
        group.setGroupNumber(activeGroup.getGroupNumber());
        group.setGroupName(activeGroup.getGroupName());
        return group;
    }

    private ActiveLowRankGroup findGroupByNumber(List<ActiveLowRankGroup> groups, String groupNumber) {
        if (groupNumber == null) {
            return null;
        }
        for (int i = 0; i < groups.size(); i++) {
            ActiveLowRankGroup group = groups.get(i);
            if (groupNumber.equals(group.getGroupNumber())) {
                return group;
            }
        }
        return null;
    }

    private boolean isL5OrBelow(String level) {
        if (level == null || level.trim().length() == 0) {
            return false;
        }
        return TicketController.levelToTagValue(level) == 0;
    }

    private List<HandoverEmployee> buildTargetEmployees() {
        List<HandoverEmployee> employees = new ArrayList<HandoverEmployee>();
        HandoverEmployee employee = new HandoverEmployee();
        employee.setUsername(TARGET_AD_NAME);
        employee.setFullname(TARGET_AD_NAME);
        employee.setInviteUserid(TARGET_AD_USERID);
        employees.add(employee);
        return employees;
    }

    private JSONObject buildTargetAdJson() {
        JSONObject targetAd = new JSONObject();
        targetAd.put("name", TARGET_AD_NAME);
        targetAd.put("userid", TARGET_AD_USERID);
        return targetAd;
    }

    private InviteRequest parseInviteRequest(JSONObject bodyJson, boolean requireOperator) {
        InviteRequest request = new InviteRequest();
        long nowTs = System.currentTimeMillis() / 1000L;
        request.endTs = bodyJson.containsKey("end_ts") ? bodyJson.getLong("end_ts") : nowTs;
        request.startTs = bodyJson.containsKey("start_ts") ? bodyJson.getLong("start_ts") : request.endTs - DEFAULT_WINDOW_SECONDS;
        request.limit = bodyJson.containsKey("limit") ? bodyJson.getInt("limit") : DEFAULT_LIMIT;
        if (request.startTs <= 0 || request.endTs <= 0 || request.startTs > request.endTs) {
            throw new IllegalArgumentException("invalid start_ts/end_ts");
        }
        if (request.limit <= 0 || request.limit > 5000) {
            throw new IllegalArgumentException("limit must be 1..5000");
        }
        if (requireOperator) {
            request.operator = getRequiredString(bodyJson, "operator");
        }
        return request;
    }

    private JSONObject parseBody(String body) {
        if (body == null || body.trim().length() == 0) {
            return new JSONObject();
        }
        return JSONObject.fromObject(body);
    }

    private String getRequiredString(JSONObject bodyJson, String key) {
        if (!bodyJson.containsKey(key)) {
            throw new IllegalArgumentException(key + " required");
        }
        String value = bodyJson.getString(key);
        if (value == null || value.trim().length() == 0) {
            throw new IllegalArgumentException(key + " required");
        }
        return value.trim();
    }

    private int countSuccess(List<HandoverInviteResult> results) {
        int count = 0;
        for (int i = 0; i < results.size(); i++) {
            String status = results.get(i).getStatus();
            if ("success".equals(status) || "already_member".equals(status)) {
                count++;
            }
        }
        return count;
    }

    private int countFailed(List<HandoverInviteResult> results) {
        int count = 0;
        for (int i = 0; i < results.size(); i++) {
            String status = results.get(i).getStatus();
            if (!"success".equals(status) && !"already_member".equals(status) && !"skipped".equals(status)) {
                count++;
            }
        }
        return count;
    }

    private int countStatus(List<HandoverInviteResult> results, String status) {
        int count = 0;
        for (int i = 0; i < results.size(); i++) {
            if (status.equals(results.get(i).getStatus())) {
                count++;
            }
        }
        return count;
    }

    private String error(Exception e) {
        JSONObject ret = new JSONObject();
        ret.put("msg", "err");
        ret.put("error", e.getMessage());
        return ret.toString();
    }

    private static class FilterResult {
        private List<ActiveLowRankGroup> groups = new ArrayList<ActiveLowRankGroup>();
        private JSONArray warnings = new JSONArray();
    }

    private static class InviteRequest {
        private long startTs;
        private long endTs;
        private int limit;
        private String operator;
    }
}
