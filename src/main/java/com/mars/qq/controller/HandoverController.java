package com.mars.qq.controller;

import com.mars.qq.client.QqGroupHookClient;
import com.mars.qq.dao.HandoverDao;
import com.mars.qq.entity.HandoverEmployee;
import com.mars.qq.entity.HandoverGroup;
import com.mars.qq.entity.HandoverInviteResult;
import com.mars.qq.entity.HandoverManagerRow;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

// 单独建 Controller，避免继续扩大 QqController#createGroup 的副作用范围。
@RestController
public class HandoverController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    private static final ExecutorService BATCH_INVITE_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final String BATCH_INVITE_SUBMITTED_MSG = "拉人需求已经提交了请耐心等待";

    @Autowired
    private HandoverDao handoverDao;

    @Autowired
    private QqGroupHookClient qqGroupHookClient;

    // 预览接口不能更新 developer_managers，也不能调用拉群 hook。
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/employeeHandoverPreview", produces = "application/json;charset=UTF-8")
    public String preview(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                          HttpServletResponse response) {
        logger.info("[api/mars_alert/qq/employeeHandoverPreview] in");
        logger.info("[api/mars_alert/qq/employeeHandoverPreview] body:" + body);

        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String leavingUsername = getRequiredString(bodyJson, "leaving_username");
            // new_main_tam 和 new_backup_tam 在预览接口中可选，前端逐行编辑场景不需要传。
            String newMainTam = getOptionalString(bodyJson, "new_main_tam");
            String newBackupTam = getOptionalString(bodyJson, "new_backup_tam");

            JSONObject ret = new JSONObject();
            ret.put("msg", "ok");
            ret.put("data", buildPreview(leavingUsername, newMainTam, newBackupTam));
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/employeeHandoverPreview] err", e);
            JSONObject ret = new JSONObject();
            ret.put("msg", "err");
            ret.put("error", e.getMessage());
            return ret.toString();
        }
    }

    // 交接接口是批量高风险操作，必填字段不能静默置空继续执行。
    private String getRequiredString(JSONObject bodyJson, String key) {
        if (!bodyJson.containsKey(key)) {
            throw new IllegalArgumentException(key + " required");
        }
        Object raw = bodyJson.get(key);
        String value = raw == null ? "" : String.valueOf(raw);
        if (value.trim().length() == 0 || "null".equalsIgnoreCase(value.trim())) {
            throw new IllegalArgumentException(key + " required");
        }
        return value.trim();
    }

    private String normalizeUid(String uid) {
        if (uid == null) {
            return "";
        }
        String value = uid.trim();
        if (value.endsWith(".0") && value.matches("\\d+\\.0")) {
            return value.substring(0, value.length() - 2);
        }
        return value;
    }

    private Set<String> lookupUsernamesByUid(Map<String, Set<String>> uidUsernames, String groupUid) {
        if (uidUsernames == null || groupUid == null) {
            return null;
        }
        String key = normalizeUid(groupUid);
        Set<String> found = uidUsernames.get(key);
        if (found != null) {
            return found;
        }
        for (Map.Entry<String, Set<String>> entry : uidUsernames.entrySet()) {
            if (key.equals(normalizeUid(entry.getKey()))) {
                return entry.getValue();
            }
        }
        return null;
    }

    // 可选字段：不传或为空时返回 null，不报错。预览接口的 new_main_tam / new_backup_tam 用此方法。
    private String getOptionalString(JSONObject bodyJson, String key) {
        if (!bodyJson.containsKey(key)) {
            return null;
        }
        String value = bodyJson.getString(key);
        if (value == null || value.trim().length() == 0) {
            return null;
        }
        return value.trim();
    }

    private JSONObject buildPreview(String leavingUsername,
                                    String newMainTam,
                                    String newBackupTam) throws Exception {
        List<HandoverManagerRow> leavingRows = handoverDao.getManagerRowsByUsername(leavingUsername);
        List<String> uids = collectDistinctUids(leavingRows);
        List<HandoverManagerRow> allManagerRows = handoverDao.getManagerRowsByUids(uids);
        List<HandoverGroup> groups = handoverDao.getGroupsByUids(uids);

        // 根据 allManagerRows 给每个 group 填充当前主/备 TAM，方便用户判断新 TAM 是否已在群里。
        fillGroupCurrentTams(groups, allManagerRows);

        HandoverEmployee leavingEmployee = handoverDao.getEmployeeByUsername(leavingUsername);
        // 只有传了 new_main_tam / new_backup_tam 时才查员工信息，否则返回 null。
        HandoverEmployee newMainEmployee = newMainTam != null ? handoverDao.getEmployeeByUsername(newMainTam) : null;
        HandoverEmployee newBackupEmployee = newBackupTam != null ? handoverDao.getEmployeeByUsername(newBackupTam) : null;

        JSONObject data = new JSONObject();
        data.put("leaving_employee", JSONObject.fromObject(leavingEmployee));
        data.put("new_main_employee", JSONObject.fromObject(newMainEmployee));
        data.put("new_backup_employee", JSONObject.fromObject(newBackupEmployee));
        data.put("affected_uid_count", uids.size());
        data.put("affected_group_count", groups.size());
        data.put("manager_rows", JSONArray.fromObject(allManagerRows));
        data.put("groups", JSONArray.fromObject(groups));
        data.put("warnings", buildWarnings(leavingRows, allManagerRows, newMainTam, newMainEmployee, newBackupTam, newBackupEmployee, groups));
        return data;
    }

    // 从 allManagerRows 中按 uid+level 查找对应 username，填充到 group 的 currentMainTam / currentBackupTam。
    private void fillGroupCurrentTams(List<HandoverGroup> groups, List<HandoverManagerRow> allManagerRows) {
        for (int i = 0; i < groups.size(); i++) {
            HandoverGroup group = groups.get(i);
            String uid = group.getUid();
            String mainTam = "";
            String backupTam = "";
            for (int j = 0; j < allManagerRows.size(); j++) {
                HandoverManagerRow row = allManagerRows.get(j);
                if (uid.equals(row.getUid())) {
                    if (HandoverDao.LEVEL_MAIN.equals(row.getLevel())) {
                        mainTam = row.getUsername();
                    } else if (HandoverDao.LEVEL_BACKUP.equals(row.getLevel())) {
                        backupTam = row.getUsername();
                    }
                }
            }
            group.setCurrentMainTam(mainTam);
            group.setCurrentBackupTam(backupTam);
        }
    }

    // 使用 LinkedHashSet 去重并保留查询顺序，便于预览和执行结果对齐。
    private List<String> collectDistinctUids(List<HandoverManagerRow> rows) {
        Set<String> uidSet = new LinkedHashSet<String>();
        for (int i = 0; i < rows.size(); i++) {
            String uid = rows.get(i).getUid();
            if (uid != null && uid.trim().length() > 0) {
                uidSet.add(uid);
            }
        }
        return new ArrayList<String>(uidSet);
    }

    // warnings 只提示风险，不阻断预览；执行接口再做强校验。
    // newMainTam/newBackupTam 为 null 时表示前端没传（逐行编辑场景），跳过相关检查。
    private JSONArray buildWarnings(List<HandoverManagerRow> leavingRows,
                                    List<HandoverManagerRow> allManagerRows,
                                    String newMainTam,
                                    HandoverEmployee newMainEmployee,
                                    String newBackupTam,
                                    HandoverEmployee newBackupEmployee,
                                    List<HandoverGroup> groups) {
        JSONArray warnings = new JSONArray();

        if (leavingRows == null || leavingRows.size() == 0) {
            warnings.add("leaving_username has no developer_managers rows");
        }
        // 只有前端传了 new_main_tam 时才检查
        if (newMainTam != null) {
            if (newMainEmployee == null) {
                warnings.add("new_main_tam not found in users");
            } else if (newMainEmployee.getInviteUserid() == null || newMainEmployee.getInviteUserid().trim().length() == 0) {
                warnings.add("new_main_tam invite userid empty");
            }
        }
        // 只有前端传了 new_backup_tam 时才检查
        if (newBackupTam != null) {
            if (newBackupEmployee == null) {
                warnings.add("new_backup_tam not found in users");
            } else if (newBackupEmployee.getInviteUserid() == null || newBackupEmployee.getInviteUserid().trim().length() == 0) {
                warnings.add("new_backup_tam invite userid empty");
            }
        }
        if (groups == null || groups.size() == 0) {
            warnings.add("affected uid has no qq_groups rows");
        }

        for (int i = 0; i < leavingRows.size(); i++) {
            String level = leavingRows.get(i).getLevel();
            if (!HandoverDao.LEVEL_MAIN.equals(level) && !HandoverDao.LEVEL_BACKUP.equals(level)) {
                warnings.add("unsupported developer_managers.level: " + level);
            }
        }

        // 不再为缺少主/备 TAM 的 uid 生成 warning，因为前端表格会直接显示空位，用户可以点击编辑新增。
        // 之前的 warnings 如 "uid 1381379596 has no backup TAM (level=2)" 已被移除。

        return warnings;
    }

    // 数据库更新和外部 hook 不是同一个事务。这里先完成主备更新，再返回每个群的拉人结果供补偿。
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/employeeHandoverExecute", produces = "application/json;charset=UTF-8")
    public String execute(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                          HttpServletResponse response) {
        logger.info("[api/mars_alert/qq/employeeHandoverExecute] in");
        logger.info("[api/mars_alert/qq/employeeHandoverExecute] body:" + body);

        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String leavingUsername = getRequiredString(bodyJson, "leaving_username");
            String newMainTam = getRequiredString(bodyJson, "new_main_tam");
            String newBackupTam = getRequiredString(bodyJson, "new_backup_tam");
            String operator = getRequiredString(bodyJson, "operator");

            List<HandoverManagerRow> leavingRows = handoverDao.getManagerRowsByUsername(leavingUsername);
            List<String> uids = collectDistinctUids(leavingRows);
            List<HandoverGroup> groups = handoverDao.getGroupsByUids(uids);

            HandoverEmployee newMainEmployee = handoverDao.getEmployeeByUsername(newMainTam);
            HandoverEmployee newBackupEmployee = handoverDao.getEmployeeByUsername(newBackupTam);
            validateEmployeesForExecute(newMainEmployee, newBackupEmployee);

            int updatedRows = handoverDao.replaceLeavingManagerRows(leavingRows, leavingUsername, newMainTam, newBackupTam);
            List<HandoverInviteResult> inviteResults = inviteForGroups(groups, newMainEmployee, newBackupEmployee);

            logger.info("[api/mars_alert/qq/employeeHandoverExecute] operator:" + operator +
                    ", leaving:" + leavingUsername + ", updatedRows:" + updatedRows);

            JSONObject data = new JSONObject();
            data.put("affected_uid_count", uids.size());
            data.put("affected_group_count", groups.size());
            data.put("updated_rows", updatedRows);
            data.put("invite_results", JSONArray.fromObject(inviteResults));

            JSONObject ret = new JSONObject();
            ret.put("msg", "ok");
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/employeeHandoverExecute] err", e);
            JSONObject ret = new JSONObject();
            ret.put("msg", "err");
            ret.put("error", e.getMessage());
            return ret.toString();
        }
    }

    private void validateEmployeesForExecute(HandoverEmployee newMainEmployee,
                                             HandoverEmployee newBackupEmployee) {
        if (newMainEmployee == null) {
            throw new IllegalArgumentException("new_main_tam not found in users");
        }
        if (newBackupEmployee == null) {
            throw new IllegalArgumentException("new_backup_tam not found in users");
        }
        if (newMainEmployee.getInviteUserid() == null || newMainEmployee.getInviteUserid().trim().length() == 0) {
            throw new IllegalArgumentException("new_main_tam invite userid empty");
        }
        if (newBackupEmployee.getInviteUserid() == null || newBackupEmployee.getInviteUserid().trim().length() == 0) {
            throw new IllegalArgumentException("new_backup_tam invite userid empty");
        }
    }

    // 群组分配查询接口：支持按 UID 或群信息（群名/群号模糊查询）查询群组及当前主/备负责人。
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/groupAssignmentQuery", produces = "application/json;charset=UTF-8")
    public String groupAssignmentQuery(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                       HttpServletResponse response) {
        logger.info("[api/mars_alert/qq/groupAssignmentQuery] in");
        logger.info("[api/mars_alert/qq/groupAssignmentQuery] body:" + body);

        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String queryType = getRequiredString(bodyJson, "query_type");  // "uid" or "group"
            String queryValue = getRequiredString(bodyJson, "query_value");

            List<String> uids = new ArrayList<String>();
            List<HandoverGroup> groups = null;
            List<HandoverManagerRow> allManagerRows = null;

            if ("uid".equals(queryType)) {
                // 按 UID 精确查询（支持多个 UID，逗号或空格分隔）
                String[] uidParts = queryValue.trim().split("[,\\s]+");
                for (String uid : uidParts) {
                    if (uid.trim().length() > 0) {
                        uids.add(uid.trim());
                    }
                }
                groups = handoverDao.getGroupsByUids(uids);
                allManagerRows = handoverDao.getManagerRowsByUids(uids);
            } else if ("group".equals(queryType)) {
                // 按群信息模糊查询
                groups = handoverDao.getGroupsByKeyword(queryValue.trim());
                // 从查询到的群中提取 UID 列表
                for (int i = 0; i < groups.size(); i++) {
                    String uid = groups.get(i).getUid();
                    if (uid != null && uid.trim().length() > 0) {
                        uids.add(uid);
                    }
                }
                allManagerRows = handoverDao.getManagerRowsByUids(uids);
            } else {
                throw new IllegalArgumentException("query_type must be 'uid' or 'group'");
            }

            // 填充每个 group 的当前主/备 TAM
            fillGroupCurrentTams(groups, allManagerRows);

            JSONObject data = new JSONObject();
            data.put("affected_uid_count", uids.size());
            data.put("affected_group_count", groups != null ? groups.size() : 0);
            data.put("manager_rows", JSONArray.fromObject(allManagerRows));
            data.put("groups", JSONArray.fromObject(groups));

            JSONObject ret = new JSONObject();
            ret.put("msg", "ok");
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/groupAssignmentQuery] err", e);
            JSONObject ret = new JSONObject();
            ret.put("msg", "err");
            ret.put("error", e.getMessage());
            return ret.toString();
        }
    }

    // 批量拉人入群接口：接收前端保存后的 rows，按 uid 查群，按 username 查员工，调 hook 拉人。
    // DB 更新和 hook 调用不在同一个事务，每个群的 hook 调用独立，一个失败不影响其他群。
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/batchInviteGroups", produces = "application/json;charset=UTF-8")
    public String batchInviteGroups(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                     HttpServletResponse response) {
        logger.info("[api/mars_alert/qq/batchInviteGroups] in");
        logger.info("[api/mars_alert/qq/batchInviteGroups] body:" + body);

        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            JSONArray rowsJson = bodyJson.getJSONArray("rows");
            if (rowsJson == null || rowsJson.size() == 0) {
                throw new IllegalArgumentException("rows required");
            }

            // 1. 收集 uid → usernames 映射关系，同时去重
            Set<String> uidSet = new LinkedHashSet<String>();
            Set<String> usernameSet = new LinkedHashSet<String>();
            Map<String, Set<String>> uidUsernames = new HashMap<String, Set<String>>();
            for (int i = 0; i < rowsJson.size(); i++) {
                JSONObject row = rowsJson.getJSONObject(i);
                String uid = normalizeUid(getRequiredString(row, "uid"));
                String newUsername = getRequiredString(row, "new_username");
                uidSet.add(uid);
                usernameSet.add(newUsername);

                Set<String> usernamesForUid = uidUsernames.get(uid);
                if (usernamesForUid == null) {
                    usernamesForUid = new LinkedHashSet<String>();
                    uidUsernames.put(uid, usernamesForUid);
                }
                usernamesForUid.add(newUsername);
            }
            final List<String> asyncUids = new ArrayList<String>(uidSet);
            final Map<String, Set<String>> asyncUidUsernames = uidUsernames;
            final Set<String> asyncUsernameSet = usernameSet;
            logger.info("[api/mars_alert/qq/batchInviteGroups] submit async uid_count={}, username_count={}",
                    asyncUids.size(), asyncUsernameSet.size());
            BATCH_INVITE_EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        runBatchInvite(asyncUids, asyncUidUsernames, asyncUsernameSet);
                    } catch (Exception e) {
                        logger.error("[api/mars_alert/qq/batchInviteGroups] async err", e);
                    }
                }
            });

            JSONObject data = new JSONObject();
            data.put("uid_count", asyncUids.size());
            data.put("username_count", asyncUsernameSet.size());

            JSONObject ret = new JSONObject();
            ret.put("msg", "ok");
            ret.put("code", 0);
            ret.put("accepted", true);
            ret.put("message", BATCH_INVITE_SUBMITTED_MSG);
            ret.put("info", BATCH_INVITE_SUBMITTED_MSG);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/batchInviteGroups] err", e);
            JSONObject ret = new JSONObject();
            ret.put("msg", "err");
            ret.put("error", e.getMessage());
            return ret.toString();
        }
    }

    // 单行更新接口：修改指定 uid 的主/备负责人，不触发 hook 拉人。
    // 用于前端逐行编辑场景。
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/employeeHandoverUpdateRow", produces = "application/json;charset=UTF-8")
    public String updateRow(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                            HttpServletResponse response) {
        logger.info("[api/mars_alert/qq/employeeHandoverUpdateRow] in");
        logger.info("[api/mars_alert/qq/employeeHandoverUpdateRow] body:" + body);

        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String uid = getRequiredString(bodyJson, "uid");
            String level = getRequiredString(bodyJson, "level");
            // old_username 可选：为空时表示原来没有记录，会 INSERT 新行
            String oldUsername = getOptionalString(bodyJson, "old_username");
            String newUsername = getRequiredString(bodyJson, "new_username");
            String operator = getRequiredString(bodyJson, "operator");

            int updatedRows = handoverDao.updateManagerRow(uid, level, oldUsername, newUsername);

            logger.info("[api/mars_alert/qq/employeeHandoverUpdateRow] operator:" + operator +
                    ", uid:" + uid + ", level:" + level + ", " + oldUsername + " -> " + newUsername +
                    ", updatedRows:" + updatedRows);

            JSONObject data = new JSONObject();
            data.put("uid", uid);
            data.put("level", level);
            data.put("old_username", oldUsername);
            data.put("new_username", newUsername);
            data.put("updated_rows", updatedRows);

            JSONObject ret = new JSONObject();
            ret.put("msg", "ok");
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/employeeHandoverUpdateRow] err", e);
            JSONObject ret = new JSONObject();
            ret.put("msg", "err");
            ret.put("error", e.getMessage());
            return ret.toString();
        }
    }

    // 和看板 handleCustomerManagerChange 同一套：按 uid 查群，把该 uid 下新增负责人拉进这些群。
    private void runBatchInvite(List<String> uids,
                                Map<String, Set<String>> uidUsernames,
                                Set<String> usernameSet) throws Exception {
        Map<String, HandoverEmployee> employeeMap = new HashMap<String, HandoverEmployee>();
        List<String> usernames = new ArrayList<String>(usernameSet);
        for (int i = 0; i < usernames.size(); i++) {
            String username = usernames.get(i);
            employeeMap.put(username, loadInviteEmployee(username));
        }

        int successCount = 0;
        int skippedCount = 0;
        int failedCount = 0;
        int totalGroups = 0;
        for (int u = 0; u < uids.size(); u++) {
            String uid = uids.get(u);
            Set<String> namesForUid = lookupUsernamesByUid(uidUsernames, uid);
            List<HandoverEmployee> addedEmployees = new ArrayList<HandoverEmployee>();
            if (namesForUid != null) {
                for (String name : namesForUid) {
                    HandoverEmployee emp = employeeMap.get(name);
                    if (emp != null) {
                        addedEmployees.add(emp);
                    }
                }
            }

            List<String> oneUid = new ArrayList<String>();
            oneUid.add(uid);
            List<HandoverGroup> groups = handoverDao.getGroupsByUids(oneUid);
            totalGroups += groups.size();
            logger.info("[api/mars_alert/qq/batchInviteGroups] uid={} groups={} added={} employees={}",
                    uid, groups.size(), namesForUid, addedEmployees.size());

            if (addedEmployees.size() == 0 || groups.size() == 0) {
                logger.warn("[api/mars_alert/qq/batchInviteGroups] skip invite uid={} groups={} addedEmployees={}",
                        uid, groups.size(), addedEmployees.size());
                continue;
            }

            for (int i = 0; i < groups.size(); i++) {
                HandoverInviteResult result = qqGroupHookClient.inviteMembers(groups.get(i), addedEmployees);
                String status = result.getStatus();
                if ("success".equals(status) || "already_member".equals(status)) {
                    successCount++;
                } else if ("skipped".equals(status)) {
                    skippedCount++;
                } else {
                    failedCount++;
                }
                logger.info("[api/mars_alert/qq/batchInviteGroups] invite uid={} group={} status={} message={}",
                        uid, groups.get(i).getGroupNumber(), status, result.getMessage());
            }
        }
        logger.info("[api/mars_alert/qq/batchInviteGroups] async done groups={}, success={}, skipped={}, failed={}",
                totalGroups, successCount, skippedCount, failedCount);
    }

    private HandoverEmployee loadInviteEmployee(String username) throws Exception {
        HandoverEmployee emp = handoverDao.getEmployeeByUsername(username);
        if (emp != null) {
            return emp;
        }
        emp = new HandoverEmployee();
        emp.setUsername(username);
        emp.setInviteUserid(username);
        logger.warn("[api/mars_alert/qq/batchInviteGroups] user not found, fallback username={}", username);
        return emp;
    }

    private List<HandoverInviteResult> inviteForGroups(List<HandoverGroup> groups,
                                                       HandoverEmployee newMainEmployee,
                                                       HandoverEmployee newBackupEmployee) {
        List<HandoverEmployee> employees = new ArrayList<HandoverEmployee>();
        employees.add(newMainEmployee);
        employees.add(newBackupEmployee);
        return inviteForGroups(groups, employees);
    }

    // 批量拉人版本：接收员工列表，对每个群调 hook，调用间隔 500ms 避免触发外部接口限流
    private List<HandoverInviteResult> inviteForGroups(List<HandoverGroup> groups,
                                                       List<HandoverEmployee> employees) {
        List<HandoverInviteResult> allResults = new ArrayList<HandoverInviteResult>();

        for (int i = 0; i < groups.size(); i++) {
            HandoverGroup group = groups.get(i);

            // 除第一个群外，每次调用间隔 500ms
            if (i > 0) {
                try {
                    Thread.sleep(5000L);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    logger.warn("[inviteForGroups] sleep interrupted at index " + i);
                }
            }

            HandoverInviteResult result = qqGroupHookClient.inviteMembers(group, employees);
            allResults.add(result);
        }
        return allResults;
    }
}