package com.mars.qq.schedule;

import com.mars.qq.dao.QqGroupDao;
import com.mars.ticket.controller.TicketController;
import com.mars.tools.WechatTool;
import net.sf.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 定时任务：每天早上9点，检查27天前建群的客户等级状态。
 * 参考 getInfoFromRobot 中有消息进来更新群名的逻辑，先执行一遍更新群标识，
 * 然后对未达标且剩余到期时间不足5天的群，企业微信通知对应销售。
 * 处理完成后汇总结果推送至企业微信群。
 */
@Component
public class QqGroupExpirationCheckSchedule {

    private static final Logger logger = LoggerFactory.getLogger(QqGroupExpirationCheckSchedule.class);

    /** 群名标识正则：<levelTag-deadline-vip-sent>  levelTag: L0~L5→0, L6→1, L7→2, L8→3, L9→4, L10→5 */
    private static final Pattern TAG_PATTERN = Pattern.compile("<(\\d)-(\\d{6})-(\\d)-(\\d)>");

    private static final String GROUP_WEBHOOK = "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=5b2109ff-44ec-44dc-bbac-18dbb25b4190";

    @Autowired
    private QqGroupDao qqGroupDao;

    // ------------------------------------------------------------------
    // 每天早上9点执行
    // ------------------------------------------------------------------
    @Async
    @Scheduled(cron = "0 30 9 * * *")
    public void checkExpiringGroups() {
        logger.info("[checkExpiringGroups] 开始检查27天前建群的客户等级状态");

        // 汇总统计
        int totalProposals = 0;
        int totalGroups = 0;
        int updateNameCount = 0;
        int quitCount = 0;
        int saleNotifiedCount = 0;
        List<String> expiredGroups = new ArrayList<String>();
        List<String> saleNotifiedList = new ArrayList<String>();
        List<String> updatedNameList = new ArrayList<String>();

        try {
            // 1. 查询27天前建群的已开通记录
            List<Map<String, Object>> proposals = qqGroupDao.getActivatedProposalsFromDaysAgo(27);
            if (proposals.isEmpty()) {
                logger.info("[checkExpiringGroups] 27天前无建群记录");
                String summary = "**<font color='info'>【27天建群检查】</font>** \n"
                        + " > **检查日期：**" + getTodayStr() + "\n"
                        + " > **状态：** 27天前无建群记录";
                WechatTool.sendMarkdownMessageToGroup(summary, GROUP_WEBHOOK);
                return;
            }
            totalProposals = proposals.size();
            logger.info("[checkExpiringGroups] 查到 {} 条建群记录", totalProposals);

            // 2. 收集所有 uid（去重）
            List<String> uids = new ArrayList<String>();
            for (Map<String, Object> p : proposals) {
                String uid = (String) p.get("uid");
                if (uid != null && !uid.isEmpty() && !uids.contains(uid)) {
                    uids.add(uid);
                }
            }

            // 3. 查询这些 uid 对应的 qq_groups 群信息，按 uid 分组
            List<Map<String, Object>> groups = qqGroupDao.getGroupsByUids(uids);
            Map<String, List<Map<String, Object>>> groupsByUid = new HashMap<String, List<Map<String, Object>>>();
            for (Map<String, Object> g : groups) {
                String uid = (String) g.get("uid");
                List<Map<String, Object>> list = groupsByUid.get(uid);
                if (list == null) {
                    list = new ArrayList<Map<String, Object>>();
                    groupsByUid.put(uid, list);
                }
                list.add(g);
            }

            // 4. 遍历每个建群记录，处理群标识和通知（去重：同一 uid+groupNumber 只处理一次）
            Set<String> processedKeys = new HashSet<String>();

            for (Map<String, Object> proposal : proposals) {
                String uid = (String) proposal.get("uid");
                if (uid == null || uid.isEmpty()) {
                    continue;
                }

                // 获取该 uid 下的所有群
                List<Map<String, Object>> uidGroups = groupsByUid.get(uid);
                if (uidGroups == null || uidGroups.isEmpty()) {
                    logger.info("[checkExpiringGroups] uid={} 没有找到关联的群，通知销售", uid);
                    // 获取当前 level
                    String currentLevel;
                    try {
                        currentLevel = TicketController.getCurrentLevel(uid);
                    } catch (Exception e) {
                        logger.error("[checkExpiringGroups] 获取等级失败 uid={}", uid, e);
                        continue;
                    }
                    boolean isQualified = TicketController.isLevelQualified(currentLevel);
                    if (!isQualified) {
                        String saleName = TicketController.getSalesByUid(uid);
                        String message = "uid：" + uid + " 建群27天仍未创建群聊，请尽快核实处理。如有疑问联系葛波";
                        WechatTool.sendWechatMessageToPerson(message, saleName);
                        logger.info("[checkExpiringGroups] 已通知销售={}, uid={}（无关联群）", saleName, uid);
                        saleNotifiedCount++;
                        saleNotifiedList.add("uid:" + uid + "（无关联群） -> " + saleName);
                    }
                    continue;
                }

                // 获取当前 level（用于标记位第一段）
                String currentLevel;
                try {
                    currentLevel = TicketController.getCurrentLevel(uid);
                } catch (Exception e) {
                    logger.error("[checkExpiringGroups] 获取等级失败 uid={}", uid, e);
                    continue;
                }
                int levelTag = TicketController.levelToTagValue(currentLevel);
                boolean isQualified = TicketController.isLevelQualified(currentLevel);
                logger.info("[checkExpiringGroups] uid={}, level={}, levelTag={}, 达标={}", uid, currentLevel, levelTag, isQualified);

                // 逐个处理该 uid 下的群
                for (Map<String, Object> group : uidGroups) {
                    String groupNumber = (String) group.get("group_number");
                    String groupName  = (String) group.get("group_name");
                    if (groupNumber == null || groupName == null) {
                        continue;
                    }

                    // 去重：同一 uid+groupNumber 只处理一次
                    String key = uid + ":" + groupNumber;
                    if (processedKeys.contains(key)) {
                        logger.info("[checkExpiringGroups] 跳过重复 uid={}, group={}", uid, groupNumber);
                        continue;
                    }
                    processedKeys.add(key);

                    totalGroups++;

                    Map<String, Object> result = processGroup(uid, groupNumber, groupName, isQualified, levelTag);
                    if (result != null) {
                        boolean updated = (Boolean) result.get("updatedName");
                        boolean quit = (Boolean) result.get("quitGroup");
                        boolean notified = (Boolean) result.get("notifiedSale");
                        if (updated) {
                            updateNameCount++;
                            updatedNameList.add((String) result.get("group_number") + " " + (String) result.get("group_name_base"));
                        }
                        if (quit) {
                            quitCount++;
                            expiredGroups.add((String) result.get("group_number") + " " + (String) result.get("group_name_base"));
                        }
                        if (notified) {
                            saleNotifiedCount++;
                            saleNotifiedList.add((String) result.get("group_number") + " " + (String) result.get("group_name_base") + " -> " + (String) result.get("sale_name"));
                        }
                    }
                }
            }

        } catch (Exception e) {
            logger.error("[checkExpiringGroups] 执行异常", e);
        }

        logger.info("[checkExpiringGroups] 执行完毕，总建群={}, 总群数={}, 更新群名={}, 清退={}, 通知销售={}",
                totalProposals, totalGroups, updateNameCount, quitCount, saleNotifiedCount);

        // 5. 推送汇总到企业微信群
        sendSummary(totalProposals, totalGroups, updateNameCount, quitCount, saleNotifiedCount,
                    updatedNameList, expiredGroups, saleNotifiedList);
    }

    // ------------------------------------------------------------------
    // 处理单个群：更新群标识 + 到期通知，返回结果统计
    // ------------------------------------------------------------------
    private Map<String, Object> processGroup(String uid, String groupNumber, String groupName, boolean isQualified, int levelTag) {
        Map<String, Object> result = new HashMap<String, Object>();
        result.put("updatedName", false);
        result.put("quitGroup", false);
        result.put("notifiedSale", false);
        result.put("sale_name", "");
        result.put("group_number", groupNumber);
        String baseName = removeTag(groupName);
        result.put("group_name_base", baseName);

        try {
            // 1. 解析现有群名标识
            String tagInfo = getInfoFromGroupName(groupName);
            boolean hasTag = (tagInfo != null && !tagInfo.isEmpty());
            String valid    = "-1";
            String deadline = "000000";
            String vip      = "-1";
            String sent     = "-1";

            if (hasTag) {
                String[] parts = tagInfo.split("-");
                valid    = parts[0];
                deadline = parts[1];
                vip      = parts[2];
                sent     = parts[3];
            }

            // 2. 参考 getInfoFromRobot 的达标/未达标逻辑，计算新标识
            String newValid    = valid;
            String newDeadline = deadline;
            String newVip      = vip;
            String newSent     = sent;
            boolean ifUpdateGroupName = false;

            String generateDeadLine = getNextMonthDate();

            if (isQualified) {
                // 达标（L6+）：更新标记位为 level 对应值（1~5）
                String targetValid = Integer.toString(levelTag);
                if (!hasTag || !targetValid.equals(valid)) {
                    newValid    = targetValid;
                    newDeadline = "000000";
                    newVip      = "0";
                    newSent     = "0";
                    ifUpdateGroupName = true;
                }
            } else {
                if (!hasTag) {
                    // 群名没有标识 -> 建群后从未说过话，按未达标处理，到期通知销售
                    logger.info("[checkExpiringGroups] 群无标识，按未达标处理 group={}, uid={}", groupNumber, uid);
                    newValid    = "0";
                    newDeadline = generateDeadLine;
                    newVip      = "0";
                    newSent     = "1";
                    ifUpdateGroupName = true;
                } else if ("-1".equals(valid)) {
                    // 群名没带信息，刚建群新客户
                    newValid    = "0";
                    newDeadline = generateDeadLine;
                    newVip      = "0";
                    newSent     = "1";
                    ifUpdateGroupName = true;
                } else if ("0".equals(valid)) {
                    // 群名已标记为不达标
                    if ("0".equals(vip)) {
                        // 如果已过期，清退
                        if (isExpired(deadline)) {
                            logger.info("[checkExpiringGroups] 群已过期，准备清退 group={}, uid={}", groupNumber, uid);
                            quitGroup(groupNumber, groupName);
                            result.put("quitGroup", true);
                            return result;
                        } else {
                            // 未过期，若 sent=0 则标记为已通知
                            if ("0".equals(sent)) {
                                newValid    = "0";
                                newDeadline = deadline;
                                newVip      = "0";
                                newSent     = "1";
                                ifUpdateGroupName = true;
                            }
                        }
                    }
                } else if (Integer.parseInt(valid) > 0) {
                    // 从达标（valid=1~5）变为未达标
                    if ("0".equals(vip)) {
                        newValid    = "0";
                        newDeadline = generateDeadLine;
                        newVip      = "0";
                        newSent     = "1";
                        ifUpdateGroupName = true;
                    }
                }
            }

            // 3. 如果有变更，更新群名
            if (ifUpdateGroupName) {
                String newGroupName = baseName + "<" + newValid + "-" + newDeadline + "-" + newVip + "-" + newSent + ">";
                updateGroupName(groupNumber, newGroupName);
                logger.info("[checkExpiringGroups] 更新群名 group={}, name={} -> {}", groupNumber, groupName, newGroupName);
                result.put("updatedName", true);
            }

            // 4. 未达标时，检查到期时间，剩余<5天通知销售
            if (!isQualified) {
                // 取最终生效的 deadline
                String effectiveDeadline = ifUpdateGroupName ? newDeadline : deadline;
                int remainingDays = calculateRemainingDays(effectiveDeadline);
                logger.info("[checkExpiringGroups] uid={}, group={}, deadline={}, 剩余{}天", uid, groupNumber, effectiveDeadline, remainingDays);

                if (remainingDays >= 0 && remainingDays < 5) {
                    // 通知销售
                    String saleName = TicketController.getSalesByUid(uid);
                    String message = "群：" + baseName + " 将在 " + effectiveDeadline
                            + " 终止建群服务（剩余" + remainingDays + "天），"
                            + "后续请引导客户走工单提交问题。如有疑问联系葛波";
                    WechatTool.sendWechatMessageToPerson(message, saleName);
                    logger.info("[checkExpiringGroups] 已通知销售={}, uid={}, group={}", saleName, uid, groupNumber);
                    result.put("notifiedSale", true);
                    result.put("sale_name", saleName);
                }
            }

        } catch (Exception e) {
            logger.error("[checkExpiringGroups] 处理群异常 group={}, uid={}", groupNumber, uid, e);
        }

        return result;
    }

    // ------------------------------------------------------------------
    // 推送汇总到企业微信群
    // ------------------------------------------------------------------
    private void sendSummary(int totalProposals, int totalGroups,
                             int updateNameCount, int quitCount, int saleNotifiedCount,
                             List<String> updatedNameList, List<String> expiredGroups,
                             List<String> saleNotifiedList) {
        try {
            StringBuilder sb = new StringBuilder();
            sb.append("**<font color='warning'>【27天建群检查汇总】</font>** \n");
            sb.append(" > **检查日期：**").append(getTodayStr()).append("\n");
            sb.append(" > **建群记录数：**").append(totalProposals).append("\n");
            sb.append(" > **关联群数：**").append(totalGroups).append("\n");
            sb.append(" > **更新群标识：**").append(updateNameCount).append(" 个\n");
            sb.append(" > **清退群：**").append(quitCount).append(" 个\n");
            sb.append(" > **通知销售：**").append(saleNotifiedCount).append(" 个\n");

            // 清退明细
            if (quitCount > 0) {
                sb.append("\n**<font color='comment'>【清退群明细】</font>** \n");
                for (String item : expiredGroups) {
                    sb.append(" > ").append(item).append("\n");
                }
            }

            // 更新群名明细
            if (updateNameCount > 0) {
                sb.append("\n**<font color='comment'>【更新群标识明细】</font>** \n");
                for (String item : updatedNameList) {
                    sb.append(" > ").append(item).append("\n");
                }
            }

            // 通知销售明细
            if (saleNotifiedCount > 0) {
                sb.append("\n**<font color='comment'>【通知销售明细】</font>** \n");
                for (String item : saleNotifiedList) {
                    sb.append(" > ").append(item).append("\n");
                }
            }

            WechatTool.sendMarkdownMessageToGroup(sb.toString(), GROUP_WEBHOOK);
            logger.info("[checkExpiringGroups] 已推送汇总到企微群");
        } catch (Exception e) {
            logger.error("[checkExpiringGroups] 推送汇总异常", e);
        }
    }

    // ------------------------------------------------------------------
    // 获取当天日期字符串 yyyy-MM-dd
    // ------------------------------------------------------------------
    private static String getTodayStr() {
        return new SimpleDateFormat("yyyy-MM-dd").format(new Date());
    }

    // ------------------------------------------------------------------
    // 解析群名中的标识 <levelTag-deadline-vip-sent>
    //   levelTag: L0~L5→0, L6→1, L7→2, L8→3, L9→4, L10→5
    // ------------------------------------------------------------------
    private static String getInfoFromGroupName(String input) {
        if (input == null || input.trim().isEmpty()) {
            return null;
        }
        Matcher matcher = TAG_PATTERN.matcher(input);
        if (!matcher.find()) {
            return "";
        }
        return matcher.group(1) + "-" + matcher.group(2) + "-" + matcher.group(3) + "-" + matcher.group(4);
    }

    // ------------------------------------------------------------------
    // 移除群名中的标识标签
    // ------------------------------------------------------------------
    private static String removeTag(String str) {
        if (str == null) {
            return "";
        }
        return TAG_PATTERN.matcher(str).replaceAll("");
    }

    // ------------------------------------------------------------------
    // 生成下个月当天的日期（yyMMdd）
    // ------------------------------------------------------------------
    private static String getNextMonthDate() {
        Calendar calendar = Calendar.getInstance();
        calendar.add(Calendar.MONTH, 1);
        SimpleDateFormat sdf = new SimpleDateFormat("yyMMdd");
        return sdf.format(calendar.getTime());
    }

    // ------------------------------------------------------------------
    // 获取当天日期（yyMMdd），用于无标识群直接过期
    // ------------------------------------------------------------------
    private static String getTodayDeadline() {
        return new SimpleDateFormat("yyMMdd").format(new Date());
    }

    // ------------------------------------------------------------------
    // 判断 deadline（yyMMdd）是否已过期
    // ------------------------------------------------------------------
    private static boolean isExpired(String deadline) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyMMdd");
            String today = sdf.format(new Date());
            return deadline.compareTo(today) < 0;
        } catch (Exception e) {
            return true;
        }
    }

    // ------------------------------------------------------------------
    // 计算 deadline（yyMMdd）到今天的剩余天数
    // ------------------------------------------------------------------
    private static int calculateRemainingDays(String deadline) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat("yyMMdd");
            Date deadlineDate = sdf.parse(deadline);
            Date today = sdf.parse(sdf.format(new Date()));
            long diffMs = deadlineDate.getTime() - today.getTime();
            return (int) (diffMs / (1000 * 60 * 60 * 24));
        } catch (Exception e) {
            logger.error("[checkExpiringGroups] 计算剩余天数异常 deadline={}", deadline, e);
            return -1;
        }
    }

    // ------------------------------------------------------------------
    // 调用 API 更新群名
    // ------------------------------------------------------------------
    private void updateGroupName(String groupNumber, String newGroupName) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("group_id", "R:" + groupNumber);
            obj.put("group_name", newGroupName);
            String response = sendPostJsonRequest("http://47.117.152.105:8090/api/v1/group/updateGroupName", obj.toString());
            logger.info("[checkExpiringGroups] updateGroupName response: {}", response);
        } catch (Exception e) {
            logger.error("[checkExpiringGroups] updateGroupName 失败 group={}", groupNumber, e);
        }
    }

    // ------------------------------------------------------------------
    // 调用 API 退群
    // ------------------------------------------------------------------
    private void quitGroup(String groupNumber, String groupName) {
        try {
            JSONObject obj = new JSONObject();
            obj.put("group_id", "R:" + groupNumber);
            String response = sendPostJsonRequest("http://47.117.152.105:9000/quitGroup", obj.toString());
            logger.info("[checkExpiringGroups] quitGroup response: {}", response);
        } catch (Exception e) {
            logger.error("[checkExpiringGroups] quitGroup 失败 group={}", groupNumber, e);
        }
    }

    // ------------------------------------------------------------------
    // 发送 HTTP POST JSON 请求
    // ------------------------------------------------------------------
    private static String sendPostJsonRequest(String urlStr, String jsonBody) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type", "application/json;charset=UTF-8");
        conn.setDoOutput(true);

        OutputStreamWriter writer = new OutputStreamWriter(conn.getOutputStream(), StandardCharsets.UTF_8);
        try {
            writer.write(jsonBody);
            writer.flush();
        } finally {
            writer.close();
        }

        int responseCode = conn.getResponseCode();
        BufferedReader reader;
        if (responseCode == 200) {
            reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
        } else {
            reader = new BufferedReader(new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8));
        }

        StringBuilder sb = new StringBuilder();
        String line;
        try {
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        } finally {
            reader.close();
        }
        conn.disconnect();
        return sb.toString();
    }
}