package com.mars.qq.controller;

import com.mars.dutyandholiday.DutyRobot;
import com.mars.qq.client.QqGroupHookClient;
import com.mars.qq.dao.HandoverDao;
import com.mars.qq.dao.QqGroupDao;
import com.mars.qq.schedule.MonthlyRankSnapshotSchedule;
import com.mars.qq.dao.QqDao;
import com.mars.qq.entity.Emp;
import com.mars.qq.entity.HandoverEmployee;
import com.mars.qq.entity.HandoverGroup;
import com.mars.qq.entity.HandoverInviteResult;
import com.mars.qq.entity.HandoverManagerRow;
import com.mars.qq.entity.MonthlyRankSnapshot;
import com.mars.qq.entity.QqGroupProposal;
import com.mars.ticket.controller.TicketController;
import com.mars.ticket.dao.TicketDao;
import com.mars.ticket.entity.Tam;
import com.mars.tools.WechatTool;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.HttpEntity;
import org.apache.http.client.ClientProtocolException;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.utils.URIBuilder;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

@RestController
public class QqController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());
    private static final Set<String> PROPOSAL_ALL_VIEWERS = new HashSet<String>(Arrays.asList(
            "gebo", "liangchao", "lipeng", "chentao"
    ));
    @Autowired
    private QqDao qqDao;

    @Autowired
    private QqGroupDao qqGroupDao;

    @Autowired
    private TicketDao ticketDao;

    @Autowired
    private MonthlyRankSnapshotSchedule monthlyRankSnapshotSchedule;

    @Autowired
    private HandoverDao handoverDao;

    @Autowired
    private QqGroupHookClient qqGroupHookClient;

    private static final Pattern EXACT_TEN_DIGITS_PATTERN = Pattern.compile("(?<!\\d)\\d{10}(?!\\d)");
    private static final ExecutorService CUSTOMER_SALE_EXECUTOR = Executors.newFixedThreadPool(10);
    private static final ExecutorService CREATE_GROUP_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final ExecutorService SEND_MESSAGE_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final ExecutorService CUSTOMER_MANAGER_CHANGE_EXECUTOR = Executors.newFixedThreadPool(2);
    private static final String CUSTOMER_MANAGER_INVITE_SUBMITTED_MSG = "拉人需求已经提交了请耐心等待";
    private static final String LOCAL_CREATE_GROUP_URL = "http://47.117.152.105:8090/api/v1/group/create";
    private static final String LOCAL_SEND_MESSAGE_URL = "http://47.117.152.105:8090/api/v1/group/sendMessage";
    private static final String FIND_USER_ID_BY_DEPT_URL = "http://47.117.152.105:8090/api/v1/user/findUserIdByDept";
    private static final int LOCAL_CREATE_GROUP_TIMEOUT_MS = 5 * 60 * 1000;
    private static final int LOCAL_SEND_MESSAGE_TIMEOUT_MS = 5 * 60 * 1000;
    private static final String LOCAL_CREATE_GROUP_FIXED_MEMBER = "拉群专用";
    private static final String[] LOCAL_CREATE_GROUP_DEFAULT_MEMBERS = {
            "七牛在线客服1", "七牛在线客服2", "tsbot", "技术支持-AD"
    };
    private String[] NAMES  = {"wangwang","penglong","zhouyeling","yusunjie","shenyuanqiang","lingminghui","wangliuqing"};
    //private String[] NAMES  = {"wangliuqing","gebo"};
    /**
     * @param cmd
     * @param body
     * @param request
     * @param response
     * @return
     */
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/createGroup", produces = "application/json;charset=UTF-8")
    public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/qq/createGroup] in");
        logger.info("[api/mars_alert/qq/createGroup] body:" + body);
        JSONObject bodyJson = null;
        String group_name = "";
        String proposer = "";
        String uid = "";
        String finalTamA = "";
        String finalTamB = "";
        String from = "mars";
        String services =  "";
        String support_category = "";
        String remark = "";
        String need_internal_group = "";
        String need_internal_alarm_group = "";
        String company = "";
        String has_group = "false";
        JSONObject ret = new JSONObject();
        try {
            if (body == null || body.trim().isEmpty()) {
                // 从URL参数获取
                group_name = firstNonEmpty(request.getParameter("name"), request.getParameter("group_name"));
                proposer = request.getParameter("proposer");
                uid = request.getParameter("uid");
                support_category = request.getParameter("support_category");
                services =  request.getParameter("services");
                remark =   request.getParameter("remark");
                need_internal_group  = request.getParameter("need_internal_group");
                need_internal_alarm_group = request.getParameter("need_internal_alarm_group");
                company = request.getParameter("company");
                has_group = request.getParameter("has_group");
                from = "wechat";
            } else {
                // 从JSON请求体获取
                bodyJson = JSONObject.fromObject(body);
                group_name = firstNonEmpty(bodyJson.optString("name", ""), bodyJson.optString("group_name", ""));
                proposer = bodyJson.getString("proposer");
                uid = bodyJson.getString("uid");
                support_category = bodyJson.getString("support_category");
                services =  bodyJson.getString("services");
                remark =   bodyJson.getString("remark");
                need_internal_group  = bodyJson.getString("need_internal_group");
                need_internal_alarm_group = bodyJson.getString("need_internal_alarm_group");
                company = bodyJson.getString("company");
                has_group = bodyJson.optString("has_group", "false");
            }
            logger.info("[api/mars_alert/qq/createGroup] parsed uid={}, proposer={}, group_name={}, from={}, has_group={}, company={}, need_internal_group={}, need_internal_alarm_group={}",
                    uid, proposer, group_name, from, has_group, company, need_internal_group, need_internal_alarm_group);


            //判断uid是否有实名
            logger.info("[api/mars_alert/qq/createGroup] check identity uid={}", uid);
            String overview = getOverviewByUid(uid);
            JSONObject overviewJson = JSONObject.fromObject(overview);
            logger.info("[api/mars_alert/qq/createGroup] overviewJson:" + overviewJson.toString());
            String checkStatus = overviewJson.getString("identity_status");
            String  contracting_body= overviewJson.getString("contracting_body");
            logger.info("[api/mars_alert/qq/createGroup] identity_status={}, contracting_body={}", checkStatus, contracting_body);

            if(!"3".equals(checkStatus) && !"4".equals(checkStatus) &&!"5".equals(checkStatus)){
                //海外用户
                if(!"2".equals(contracting_body) && !"3".equals(contracting_body) &&!"6".equals(contracting_body)){
                    logger.warn("[api/mars_alert/qq/createGroup] identity check failed uid={}, identity_status={}, contracting_body={}", uid, checkStatus, contracting_body);
                    return JSONObject.fromObject("{msg:'err',info:'实名异常'}").toString();
                }
            }
            logger.info("[api/mars_alert/qq/createGroup] identity check passed uid={}", uid);

            QqGroupProposal proposalRecord = new QqGroupProposal();


            //根据uid获取主备
            Tam tam = ticketDao.getTam(uid);
            finalTamA = tam.getTam();
            finalTamB = tam.getTamB();
            logger.info("[api/mars_alert/qq/createGroup] current tamA={}, tamB={}", tam.getTam(), tam.getTamB());
            //查看主备是否在列表中
            if((tam.getTam()==null || "".equalsIgnoreCase(tam.getTam()) || !tamContains(tam.getTam(),NAMES)) && (tam.getTamB()!=null && !"".equalsIgnoreCase(tam.getTamB()) && tamContains(tam.getTamB(),NAMES))){ //A没有B有
                logger.info("[api/mars_alert/qq/createGroup] A没有B有");
                String tamA = randomTam(tam.getTamB());
                finalTamA = tamA;
                logger.info("[api/mars_alert/qq/createGroup] assigned tamA={}", finalTamA);
                if(tam.getTam()==null || "".equalsIgnoreCase(tam.getTam())){
                    ticketDao.insertOrUpdateTam("insert",uid,tamA,"1","","");
                }else{
                    ticketDao.insertOrUpdateTam("update",uid,tamA,"1",tam.getTam(),"1");
                }
            } else if ((tam.getTam()!=null && !"".equalsIgnoreCase(tam.getTam()) && tamContains(tam.getTam(),NAMES)) && (tam.getTamB()==null || "".equalsIgnoreCase(tam.getTamB()) || !tamContains(tam.getTamB(),NAMES))) { //A有B没有
                logger.info("[api/mars_alert/qq/createGroup] A有B没有");
                String tamB = randomTam(tam.getTam());
                finalTamB = tamB;
                logger.info("[api/mars_alert/qq/createGroup] assigned tamB={}", finalTamB);
                if(tam.getTamB()==null || "".equalsIgnoreCase(tam.getTamB())){
                    ticketDao.insertOrUpdateTam("insert",uid,tamB,"2","","");
                }else{
                    ticketDao.insertOrUpdateTam("update",uid,tamB,"2",tam.getTamB(),"2");
                }

            }else if ((tam.getTam()==null || "".equalsIgnoreCase(tam.getTam()) || !tamContains(tam.getTam(),NAMES)) && (tam.getTamB()==null || "".equalsIgnoreCase(tam.getTamB()) || !tamContains(tam.getTamB(),NAMES))) { //A没有B没有
                logger.info("[api/mars_alert/qq/createGroup] A没有B没有");
                List<String> tams = randomTam(2);
                finalTamA = tams.get(0);
                if(tam.getTam()==null || "".equalsIgnoreCase(tam.getTam())){
                    ticketDao.insertOrUpdateTam("insert",uid,tams.get(0),"1","","");
                }else{
                    ticketDao.insertOrUpdateTam("update",uid,tams.get(0),"1",tam.getTam(),"1");
                }
                finalTamB =  tams.get(1);
                if(tam.getTamB()==null || "".equalsIgnoreCase(tam.getTamB())){
                    ticketDao.insertOrUpdateTam("insert",uid,tams.get(1),"2","","");
                }else{
                    ticketDao.insertOrUpdateTam("update",uid,tams.get(1),"2",tam.getTam(),"2");
                }

                 }
            logger.info("[api/mars_alert/qq/createGroup] resolved tamA={}, tamB={}", finalTamA, finalTamB);

            if("true".equalsIgnoreCase(need_internal_group) ){
                Set<String> userids = new HashSet<>();
                userids.add(proposer);
                userids.add(finalTamA);
                userids.add("13248002440");
                userids.add("18616803359");
                userids.add("tsbot");
                logger.info("[api/mars_alert/qq/createGroup] create internal group name={}, members={}", "【内】"+group_name, userids);
                WechatTool.createGroup(userids,"【内】"+group_name,proposer);
                logger.info("[api/mars_alert/qq/createGroup] internal group submitted");
            }
            if("true".equalsIgnoreCase(need_internal_alarm_group)){
                Set<String> userids = new HashSet<>();
                userids.add(proposer);
                userids.add(finalTamA);
                userids.add("13248002440");
                userids.add("18616803359");
                logger.info("[api/mars_alert/qq/createGroup] create internal alarm group name={}, members={}", "【内】告警群-"+group_name, userids);
                WechatTool.createGroup(userids,"【内】告警群-"+group_name,proposer);
                logger.info("[api/mars_alert/qq/createGroup] internal alarm group submitted");
            }
            //拉群（修改群名）
            Emp empForSales = qqDao.getEmp(proposer);


            Emp empForTam1 = qqDao.getEmp(finalTamA);
            Emp empForTam2 = qqDao.getEmp(finalTamB);
            logger.info("[api/mars_alert/qq/createGroup] emp sales={}@{}, tam1={}@{}, tam2={}@{}",
                    empForSales == null ? "" : empForSales.getName(), empForSales == null ? "" : empForSales.getDeptName(),
                    empForTam1 == null ? "" : empForTam1.getName(), empForTam1 == null ? "" : empForTam1.getDeptName(),
                    empForTam2 == null ? "" : empForTam2.getName(), empForTam2 == null ? "" : empForTam2.getDeptName());

            if(!hasExactTenDigits(group_name)){
                logger.info("[api/mars_alert/qq/createGroup] append uid to group_name, before={}", group_name);
                group_name = group_name+ " uid:"+uid;
            }

            JSONObject createGroupRequest = buildLocalCreateGroupRequest(group_name, empForSales, empForTam1, empForTam2);
            logger.info("[api/mars_alert/qq/createGroup] local create payload:" + createGroupRequest.toString());
            if ("mars".equalsIgnoreCase(from) && empForSales.getDivision().indexOf("SMB") >= 0) {
                logger.info("[api/mars_alert/qq/createGroup] take SMB path, uid={}, proposer={}, division={}", uid, proposer, empForSales.getDivision());
                proposalRecord.setUid(uid);
                proposalRecord.setCompany(company);
                proposalRecord.setGroupName(group_name);
                proposalRecord.setProposer(proposer);
                proposalRecord.setSupportCategory(support_category);
                proposalRecord.setServices(services);
                proposalRecord.setRemark(remark);
                proposalRecord.setNeedInternalGroup("true".equalsIgnoreCase(need_internal_group) ? 1 : 0);
                proposalRecord.setNeedInternalAlarmGroup("true".equalsIgnoreCase(need_internal_alarm_group) ? 1 : 0);

                try {
                    long numericUid = Long.parseLong(uid.trim());
                    int proposalId = qqDao.insertProposal(proposalRecord);
                    JSONObject smbRequest = new JSONObject();
                    smbRequest.put("group_name", group_name);
                    JSONArray members = new JSONArray();
                    members.add(proposer);
                    smbRequest.put("members", members);
                    smbRequest.put("bot_type", "smb");
                    smbRequest.put("uid", numericUid);
                    smbRequest.put("proposal_id", proposalId);
                    logger.info("[api/mars_alert/qq/createGroup] SMB group request: {}", smbRequest);
                    logger.info("[api/mars_alert/qq/createGroup] call SMB create url=https://ts.qiniu.io/api/qq/tasks/groups");

                    JSONObject smbResponse = JSONObject.fromObject(sendPostJsonRequest(
                            "https://ts.qiniu.io/api/qq/tasks/groups", smbRequest.toString()));
                    logger.info("[api/mars_alert/qq/createGroup] SMB group response: {}", smbResponse);
                    boolean ok = smbResponse.optBoolean("ok", false);
                    int taskId = smbResponse.optInt("task_id", -1);
                    if (!ok || taskId <= 0) {
                        logger.error("[api/mars_alert/qq/createGroup] SMB group request failed: {}", smbResponse);
                        ret.put("msg", "err");
                        ret.put("info", getCreateGroupErrorInfo(smbResponse, "SMB建群任务创建失败"));
                        ret.put("proposal_id", proposalId);
                        return ret.toString();
                    }

                    qqDao.updateProposalSmbTaskId(proposalId, taskId);
                    ret.put("msg", "ok");
                    ret.put("task_id", taskId);
                    ret.put("proposal_id", proposalId);
                    ret.put("task_duplicated", smbResponse.optBoolean("task_duplicated", false));
                    ret.put("tam1_internal_id", finalTamA);
                    ret.put("tam2_internal_id", finalTamB);
                    logger.info("[api/mars_alert/qq/createGroup] SMB group task created, proposalId={}, taskId={}", proposalId, taskId);
                    return ret.toString();
                } catch (Exception e) {
                    logger.error("[api/mars_alert/qq/createGroup] save proposal or create SMB group failed", e);
                    return createGroupError("保存建群申请或创建SMB建群任务失败，请联系管理员查看日志");
                }
            } else {
                logger.info("[api/mars_alert/qq/createGroup] take local wecom path, uid={}, has_group={}", uid, has_group);
                // 如果已有群，则不调用建群接口
                if(!"true".equalsIgnoreCase(has_group)){
                    if (createGroupRequest.getJSONArray("members").size() < 2) {
                        logger.warn("[api/mars_alert/qq/createGroup] members insufficient, payload={}", createGroupRequest);
                        return createGroupError("建群成员不足，请检查销售和主备 TAM 的姓名部门信息");
                    }
                    final JSONObject asyncRequest = createGroupRequest;
                    final String asyncUid = uid;
                    final String asyncGroupName = group_name;
                    logger.info("[api/mars_alert/qq/createGroup] submit async create uid={}, name={}, url={}", asyncUid, asyncGroupName, LOCAL_CREATE_GROUP_URL);
                    CREATE_GROUP_EXECUTOR.execute(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                logger.info("[api/mars_alert/qq/createGroup] async start uid={}, name={}, request={}", asyncUid, asyncGroupName, asyncRequest);
                                JSONObject obj = parseJsonObject(sendPostJsonRequest(LOCAL_CREATE_GROUP_URL, asyncRequest.toString(), LOCAL_CREATE_GROUP_TIMEOUT_MS));
                                                logger.info("[api/mars_alert/qq/createGroup] async sendrequest uid={}, response={}", asyncUid, obj);
                                if (!(obj.optBoolean("success", false) || "ok".equalsIgnoreCase(obj.optString("msg")))) {
                                    logger.error("[api/mars_alert/qq/createGroup] async create failed uid={}, info={}", asyncUid, getCreateGroupErrorInfo(obj, "建群服务创建失败"));
                                } else {
                                    logger.info("[api/mars_alert/qq/createGroup] async create success uid={}, name={}", asyncUid, asyncGroupName);
                                }
                            } catch (Exception e) {
                                logger.error("[api/mars_alert/qq/createGroup] async create error uid=" + asyncUid, e);
                            }
                        }
                    });
                    ret.put("msg", "ok");
                    ret.put("accepted", true);
                    logger.info("[api/mars_alert/qq/createGroup] async accepted uid={}, name={}", uid, group_name);
                } else {
                    JSONObject tam1_ret = findUserIdByDept(empForTam1);
                    logger.info("[api/mars_alert/qq/createGroup] tam1 findUserIdByDept response={}", tam1_ret);
                    JSONObject tam2_ret = findUserIdByDept(empForTam2);
                    logger.info("[api/mars_alert/qq/createGroup] tam2 findUserIdByDept response={}", tam2_ret);

                    String tam1Id = extractExternalUserId(tam1_ret);
                    String tam2Id = extractExternalUserId(tam2_ret);
                    if (tam1Id.isEmpty()) {
                        logger.error("[api/mars_alert/qq/createGroup] resolve tam1 failed: {}", tam1_ret);
                        return createGroupError(getCreateGroupErrorInfo(tam1_ret, "无法获取主 TAM 的 QQ 内部 ID"));
                    }
                    if (tam2Id.isEmpty()) {
                        logger.error("[api/mars_alert/qq/createGroup] resolve tam2 failed: {}", tam2_ret);
                        return createGroupError(getCreateGroupErrorInfo(tam2_ret, "无法获取备 TAM 的 QQ 内部 ID"));
                    }
                    ret.put("msg","ok");
                    ret.put("tam1_id", tam1Id);
                    ret.put("tam2_id", tam2Id);
                    logger.info("[api/mars_alert/qq/createGroup] has_group=true, skip createGroup request, tam1_id={}, tam2_id={}", tam1Id, tam2Id);
                }
            }

            ret.put("tam1_internal_id", finalTamA);
            ret.put("tam2_internal_id", finalTamB);

            if ("mars".equalsIgnoreCase(from)) {
                proposalRecord.setUid(uid);
                proposalRecord.setCompany(company);
                proposalRecord.setGroupName(group_name);
                proposalRecord.setProposer(proposer);
                proposalRecord.setSupportCategory(support_category);
                proposalRecord.setServices(services);
                proposalRecord.setRemark(remark);
                proposalRecord.setNeedInternalGroup("true".equalsIgnoreCase(need_internal_group) ? 1 : 0);
                proposalRecord.setNeedInternalAlarmGroup("true".equalsIgnoreCase(need_internal_alarm_group) ? 1 : 0);
                try {
                    int proposalId = qqDao.insertProposal(proposalRecord);
                    logger.info("[api/mars_alert/qq/createGroup] proposal saved, id={}, uid={}", proposalId, uid);
                } catch (Exception e) {
                    logger.error("[api/mars_alert/qq/createGroup] save proposal failed", e);
                }
            }
            logger.info("[api/mars_alert/qq/createGroup] done uid={}, proposer={}, ret={}", uid, proposer, ret);
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/createGroup] err", e);
            return createGroupError("建群申请处理失败，请联系管理员查看日志");
        }

        return  ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/sendMessage", produces = "application/json;charset=UTF-8")
    public String sendMessage(@RequestBody(required = false) String body, HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/sendMessage] in");
        logger.info("[api/mars_alert/qq/sendMessage] body:" + body);
        JSONObject ret = new JSONObject();
        try {
            String uid = "";
            String message = "";
            if (body == null || body.trim().isEmpty()) {
                uid = firstNonEmpty(request.getParameter("uid"));
                message = firstNonEmpty(request.getParameter("message"));
            } else {
                JSONObject bodyJson = JSONObject.fromObject(body);
                uid = firstNonEmpty(bodyJson.optString("uid", ""));
                message = firstNonEmpty(bodyJson.optString("message", ""));
            }
            if (uid.isEmpty() || message.isEmpty()) {
                ret.put("code", 1);
                ret.put("msg", "uid 和 message 不能为空");
                return ret.toString();
            }

            List<Map<String, Object>> groups = qqGroupDao.getExternalGroupsByUid(uid);
            LinkedHashSet<String> groupIdSet = new LinkedHashSet<String>();
            JSONArray groupsJson = new JSONArray();
            for (Map<String, Object> group : groups) {
                String groupId = toLocalGroupId((String) group.get("group_number"));
                if (groupId.isEmpty() || !groupIdSet.add(groupId)) {
                    continue;
                }
                JSONObject item = new JSONObject();
                item.put("group_number", group.get("group_number"));
                item.put("group_name", group.get("group_name") == null ? "" : group.get("group_name"));
                item.put("group_id", groupId);
                groupsJson.add(item);
            }

            JSONArray groupIDs = JSONArray.fromObject(groupIdSet);
            ret.put("code", 0);
            ret.put("uid", uid);
            ret.put("groupIDs", groupIDs);
            ret.put("groups", groupsJson);
            if (groupIdSet.isEmpty()) {
                ret.put("msg", "没有可发送的非内部群");
                ret.put("message", "没有可发送的非内部群");
                logger.info("[api/mars_alert/qq/sendMessage] uid={} no external groups", uid);
                return ret.toString();
            }

            final JSONObject payload = new JSONObject();
            payload.put("groupIDs", groupIDs);
            payload.put("message", message);
            final String asyncUid = uid;
            logger.info("[api/mars_alert/qq/sendMessage] submit async uid={} groups={}", asyncUid, groupIDs);
            SEND_MESSAGE_EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        String remote = sendPostJsonRequest(LOCAL_SEND_MESSAGE_URL, payload.toString(), LOCAL_SEND_MESSAGE_TIMEOUT_MS);
                        logger.info("[api/mars_alert/qq/sendMessage] async remote uid={} response {}", asyncUid, remote);
                    } catch (Exception e) {
                        logger.error("[api/mars_alert/qq/sendMessage] async error uid=" + asyncUid, e);
                    }
                }
            });
            ret.put("accepted", true);
            ret.put("msg", "任务已经提交，请耐心等待");
            ret.put("message", "任务已经提交，请耐心等待");
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/sendMessage] err", e);
            ret.put("code", 1);
            ret.put("msg", "发送失败，请联系管理员查看日志");
            return ret.toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/batchsendMessage", produces = "application/json;charset=UTF-8")
    public String batchSendMessage(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/batchsendMessage] in");
        JSONObject ret = new JSONObject();
        try {
            if (body == null || body.trim().isEmpty()) {
                ret.put("code", 1);
                ret.put("msg", "message 不能为空");
                return ret.toString();
            }
            JSONObject bodyJson = JSONObject.fromObject(body);
            String message = firstNonEmpty(bodyJson.optString("message", ""));
            JSONArray rawUids = bodyJson.optJSONArray("uids");
            final String type = bodyJson.optString("type", "").trim();
            final String name = bodyJson.optString("name", "").trim();
            final List<String> uids = com.mars.qq.service.BatchSendMessageService.normalizeUids(rawUids);
            String invalid = com.mars.qq.service.BatchSendMessageService.validateRequest(message, type, name, uids);
            if (!invalid.isEmpty()) {
                ret.put("code", 1);
                ret.put("msg", invalid);
                return ret.toString();
            }
            final String audience = com.mars.qq.service.BatchSendMessageService.resolveAudience(type, name);
            final String asyncMessage = message;
            final QqGroupDao dao = qqGroupDao;
            SEND_MESSAGE_EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    new com.mars.qq.service.BatchSendMessageService(dao).run(uids, asyncMessage, audience);
                }
            });
            ret.put("code", 0);
            ret.put("accepted", true);
            ret.put("msg", "任务已经提交，请耐心等待");
            ret.put("message", "任务已经提交，请耐心等待");
            ret.put("uids", JSONArray.fromObject(uids));
            ret.put("type", type);
            ret.put("audience", audience);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/batchsendMessage] err", e);
            ret.put("code", 1);
            ret.put("msg", "发送失败，请联系管理员查看日志");
            return ret.toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/chatRecords", produces = "application/json;charset=UTF-8")
    public String getChatRecords(@RequestBody(required = false) String body, HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/chatRecords] in");
        logger.info("[api/mars_alert/qq/chatRecords] body:" + body);
        JSONObject ret = new JSONObject();
        try {
            String uid = "";
            String start = "";
            String end = "";
            String dateRange = "";
            if (body == null || body.trim().isEmpty()) {
                uid = firstNonEmpty(request.getParameter("uid"));
                start = firstNonEmpty(request.getParameter("start"), request.getParameter("start_date"), request.getParameter("start_ts"));
                end = firstNonEmpty(request.getParameter("end"), request.getParameter("end_date"), request.getParameter("end_ts"));
                dateRange = firstNonEmpty(request.getParameter("date_range"), request.getParameter("range"));
            } else {
                JSONObject bodyJson = JSONObject.fromObject(body);
                uid = firstNonEmpty(bodyJson.optString("uid", ""));
                start = firstNonEmpty(bodyJson.optString("start", ""), bodyJson.optString("start_date", ""), bodyJson.optString("start_ts", ""));
                end = firstNonEmpty(bodyJson.optString("end", ""), bodyJson.optString("end_date", ""), bodyJson.optString("end_ts", ""));
                dateRange = firstNonEmpty(bodyJson.optString("date_range", ""), bodyJson.optString("range", ""));
            }
            String[] range = parseDateTimeRange(start, end, dateRange);
            if (range[0].isEmpty() || range[1].isEmpty()) {
                ret.put("code", 1);
                ret.put("msg", "起止时间不能为空");
                return ret.toString();
            }
            if (range[0].compareTo(range[1]) >= 0) {
                ret.put("code", 1);
                ret.put("msg", "开始时间不能晚于结束时间");
                return ret.toString();
            }

            List<Map<String, Object>> records = qqDao.getChatRecordsByTimeRange(uid, range[0], range[1]);
            LinkedHashMap<String, JSONObject> grouped = new LinkedHashMap<String, JSONObject>();
            for (Map<String, Object> record : records) {
                String groupNumber = record.get("group_number") == null ? "" : String.valueOf(record.get("group_number"));
                JSONObject group = grouped.get(groupNumber);
                if (group == null) {
                    group = new JSONObject();
                    group.put("group_number", groupNumber);
                    group.put("group_name", record.get("group_name") == null ? "" : record.get("group_name"));
                    group.put("uid", record.get("uid") == null ? "" : record.get("uid"));
                    group.put("records", new JSONArray());
                    grouped.put(groupNumber, group);
                }
                group.getJSONArray("records").add(JSONObject.fromObject(record));
            }

            JSONArray groupsJson = new JSONArray();
            int total = 0;
            for (JSONObject group : grouped.values()) {
                int count = group.getJSONArray("records").size();
                group.put("total", count);
                total += count;
                groupsJson.add(group);
            }

            ret.put("code", 0);
            ret.put("msg", "ok");
            if (!uid.isEmpty()) {
                ret.put("uid", uid);
            }
            ret.put("start", range[0]);
            ret.put("end", range[1]);
            ret.put("total", total);
            ret.put("groups", groupsJson);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/chatRecords] err", e);
            ret.put("code", 1);
            ret.put("msg", "查询聊天记录失败，请联系管理员查看日志");
            return ret.toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/tam", produces = "application/json;charset=UTF-8")
    public String getTamByUid(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/tam] in");
        JSONObject ret = new JSONObject();
        try {
            String uid = request.getParameter("uid");
            if (uid == null || uid.trim().isEmpty()) {
                ret.put("code", 1);
                ret.put("msg", "uid is required");
                return ret.toString();
            }

            String normalizedUid = uid.trim();
            Tam tam = ticketDao.getTam(normalizedUid);
            JSONObject data = new JSONObject();
            data.put("uid", normalizedUid);
            data.put("tam", tam.getTam() == null ? "" : tam.getTam());
            data.put("tam_b", tam.getTamB() == null ? "" : tam.getTamB());

            ret.put("code", 0);
            ret.put("data", data);
            logger.info("[api/mars_alert/qq/tam] uid={}, tam={}, tam_b={}", normalizedUid, tam.getTam(), tam.getTamB());
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/tam] err", e);
            ret.put("code", 1);
            ret.put("msg", "err");
        }
        return ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/level", produces = "application/json;charset=UTF-8")
    public String getLevelByUid(@RequestBody(required = false) String body, HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/level] in");
        JSONObject ret = new JSONObject();
        try {
            String uid = "";
            if (body == null || body.trim().isEmpty()) {
                uid = firstNonEmpty(request.getParameter("uid"));
            } else {
                JSONObject bodyJson = JSONObject.fromObject(body);
                uid = firstNonEmpty(bodyJson.optString("uid", ""));
            }
            if (uid.isEmpty()) {
                ret.put("code", 1);
                ret.put("msg", "uid is required");
                return ret.toString();
            }

            String rank = "";
            String level = "L0";
            try {
                rank = TicketController.getCurrentRank(uid);
            } catch (Exception e) {
                logger.warn("[api/mars_alert/qq/level] getCurrentRank failed, uid={}", uid, e);
            }
            try {
                level = TicketController.getCurrentLevel(uid);
            } catch (Exception e) {
                logger.warn("[api/mars_alert/qq/level] getCurrentLevel failed, uid={}", uid, e);
            }

            JSONObject data = new JSONObject();
            data.put("uid", uid);
            data.put("rank", rank == null ? "" : rank);
            data.put("level", (level == null || level.trim().isEmpty()) ? "L0" : level);
            ret.put("code", 0);
            ret.put("msg", "ok");
            ret.put("data", data);
            logger.info("[api/mars_alert/qq/level] uid={}, rank={}, level={}", uid, rank, level);
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/level] err", e);
            ret.put("code", 1);
            ret.put("msg", "err");
        }
        return ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/searchGroups", produces = "application/json;charset=UTF-8")
    public String searchGroupsByName(@RequestBody(required = false) String body, HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/searchGroups] in");
        JSONObject ret = new JSONObject();
        try {
            String keyword = "";
            if (body == null || body.trim().isEmpty()) {
                keyword = firstNonEmpty(request.getParameter("keyword"), request.getParameter("name"));
            } else {
                JSONObject bodyJson = JSONObject.fromObject(body);
                keyword = firstNonEmpty(bodyJson.optString("keyword", ""), bodyJson.optString("name", ""));
            }
            if (keyword.isEmpty()) {
                ret.put("code", 1);
                ret.put("msg", "keyword 不能为空");
                return ret.toString();
            }

            List<Map<String, Object>> groups = qqGroupDao.searchGroupsByName(keyword);
            JSONArray arr = new JSONArray();
            for (Map<String, Object> group : groups) {
                arr.add(JSONObject.fromObject(group));
            }
            ret.put("code", 0);
            ret.put("msg", "ok");
            ret.put("keyword", keyword);
            ret.put("total", arr.size());
            ret.put("groups", arr);
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/searchGroups] err", e);
            ret.put("code", 1);
            ret.put("msg", "搜索群失败，请联系管理员查看日志");
        }
        return ret.toString();
    }

    @RequestMapping(value = "api/mars_alert/qq/proposals", produces = "application/json;charset=UTF-8")
    public String listProposals(HttpServletRequest request) {
        int page = 1;
        int limit = 20;
        try {
            String pageStr = request.getParameter("page");
            String limitStr = request.getParameter("limit");
            if (pageStr != null && !pageStr.isEmpty()) {
                page = Integer.parseInt(pageStr);
            }
            if (limitStr != null && !limitStr.isEmpty()) {
                limit = Integer.parseInt(limitStr);
            }
            String proposer = request.getParameter("proposer");
            if (proposer == null || proposer.trim().isEmpty()) {
                JSONObject result = new JSONObject();
                result.put("items", new JSONArray());
                result.put("total", 0);
                result.put("current_page", page);
                result.put("limit", limit);
                return result.toString();
            }
            String normalizedProposer = proposer.trim().toLowerCase();
            Map<String, Object> resultMap = PROPOSAL_ALL_VIEWERS.contains(normalizedProposer)
                    ? qqDao.listProposals(page, limit, null)
                    : qqDao.listProposals(page, limit, proposer.trim());
            List<QqGroupProposal> list = (List<QqGroupProposal>) resultMap.get("items");
            int total = (int) resultMap.get("total");
            List<String> proposalUids = new ArrayList<String>();
            for (QqGroupProposal p : list) {
                proposalUids.add(p.getUid());
            }
            Map<String, Tam> proposalTams = ticketDao.getTamsByUids(proposalUids);

            JSONArray itemsJson = new JSONArray();
            for (QqGroupProposal p : list) {
                JSONObject item = new JSONObject();
                item.put("id", p.getId());
                item.put("uid", p.getUid());
                item.put("company", p.getCompany());
                item.put("group_name", p.getGroupName());
                item.put("proposer", p.getProposer());
                item.put("support_category", p.getSupportCategory());
                item.put("services", p.getServices());
                item.put("remark", p.getRemark());
                item.put("need_internal_group", p.getNeedInternalGroup());
                item.put("need_internal_alarm_group", p.getNeedInternalAlarmGroup());
                item.put("created_at", p.getCreatedAt());
                Tam proposalTam = proposalTams.get(p.getUid());
                item.put("tam1", proposalTam == null || proposalTam.getTam() == null ? "" : proposalTam.getTam());
                item.put("tam2", proposalTam == null || proposalTam.getTamB() == null ? "" : proposalTam.getTamB());
                itemsJson.add(item);
            }
            JSONObject result = new JSONObject();
            result.put("items", itemsJson);
            result.put("total", total);
            result.put("current_page", page);
            result.put("limit", limit);
            return result.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/proposals] err", e);
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/groups", produces = "application/json;charset=UTF-8")
    public String listGroupsByProposer(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/groups] in");
        try {
            int page = parsePositiveInt(request.getParameter("page"), 1);
            int limit = Math.min(parsePositiveInt(request.getParameter("limit"), 20), 100);
            String proposer = request.getParameter("proposer");
            if (proposer == null || proposer.trim().isEmpty()) {
                return createPagedResult(new JSONArray(), 0, page, limit).toString();
            }
            String keyword = request.getParameter("keyword");
            Map<String, Object> resultMap = qqDao.listGroupsByProposer(page, limit, proposer.trim(), keyword);
            JSONObject result = new JSONObject();
            result.put("items", JSONArray.fromObject(resultMap.get("items")));
            result.put("total", resultMap.get("total"));
            result.put("current_page", resultMap.get("current_page"));
            result.put("limit", resultMap.get("limit"));
            return result.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/groups] err", e);
            return createGroupError("获取销售名下群列表失败，请联系管理员查看日志");
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/activeGroupAndMessageCount", produces = "application/json;charset=UTF-8")
    public String getActiveGroupAndMessageCount(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/activeGroupAndMessageCount] in");
        try {
            String startStr = request.getParameter("start_ts");
            String endStr = request.getParameter("end_ts");
            String tam = request.getParameter("tam");

            if (startStr == null || endStr == null ||
                startStr.isEmpty() || endStr.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_ts and end_ts are required'}").toString();
            }

            long startTs = Long.parseLong(startStr);
            long endTs = Long.parseLong(endStr);

            // tam 可选，不传则统计全部
            String tamParam = (tam != null && !tam.isEmpty()) ? tam : null;

            Map<String, Object> countMap = qqDao.getActiveGroupAndMessageCount(startTs, endTs, tamParam);

            JSONObject data = new JSONObject();
            data.put("active_group_count", countMap.get("active_group_count"));
            data.put("total_message_count", countMap.get("total_message_count"));

            List<Map<String, Object>> groups = (List<Map<String, Object>>) countMap.get("groups");
            JSONArray groupsJson = new JSONArray();
            for (Map<String, Object> g : groups) {
                JSONObject item = new JSONObject();
                item.put("group_number", g.get("group_number"));
                item.put("group_name", g.get("group_name"));
                item.put("message_count", g.get("message_count"));
                groupsJson.add(item);
            }
            data.put("groups", groupsJson);

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            logger.info("[api/mars_alert/qq/activeGroupAndMessageCount] tam=" + tam + ", start=" + startStr + ", end=" + endStr +
                        ", groups=" + countMap.get("active_group_count") + ", msgs=" + countMap.get("total_message_count"));
            return ret.toString();
        } catch (NumberFormatException e) {
            logger.error("[api/mars_alert/qq/activeGroupAndMessageCount] invalid timestamp", e);
            return JSONObject.fromObject("{code:1, msg:'invalid timestamp format'}").toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/activeGroupAndMessageCount] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/activeCustomerCount", produces = "application/json;charset=UTF-8")
    public String getActiveCustomerCount(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/activeCustomerCount] in");
        try {
            String startStr = request.getParameter("start_ts");
            String endStr = request.getParameter("end_ts");
            String tam = request.getParameter("tam");

            if (startStr == null || endStr == null ||
                startStr.isEmpty() || endStr.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_ts and end_ts are required'}").toString();
            }

            long startTs = Long.parseLong(startStr);
            long endTs = Long.parseLong(endStr);

            // tam 可选，不传则统计全部活跃客户
            String tamParam = (tam != null && !tam.isEmpty()) ? tam : null;

            Map<String, Object> resultMap = qqDao.getActiveCustomerCount(startTs, endTs, tamParam);

            JSONObject data = new JSONObject();
            data.put("active_customer_count", resultMap.get("active_customer_count"));

            List<Map<String, Object>> customers = (List<Map<String, Object>>) resultMap.get("customers");
            JSONArray customersJson = new JSONArray();
            for (Map<String, Object> c : customers) {
                JSONObject item = new JSONObject();
                item.put("uid", c.get("uid"));
                List<String> groupNames = (List<String>) c.get("group_names");
                JSONArray groupsJson = new JSONArray();
                for (String gn : groupNames) {
                    groupsJson.add(gn);
                }
                item.put("group_names", groupsJson);
                customersJson.add(item);
            }
            data.put("customers", customersJson);

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            logger.info("[api/mars_alert/qq/activeCustomerCount] tam=" + tam + ", start=" + startStr + ", end=" + endStr + ", count=" + resultMap.get("active_customer_count"));
            return ret.toString();
        } catch (NumberFormatException e) {
            logger.error("[api/mars_alert/qq/activeCustomerCount] invalid timestamp", e);
            return JSONObject.fromObject("{code:1, msg:'invalid timestamp format'}").toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/activeCustomerCount] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/accessCycle", produces = "application/json;charset=UTF-8")
    public String getAccessCycle(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/accessCycle] in");
        try {
            String startStr = request.getParameter("start_ts");
            String endStr = request.getParameter("end_ts");
            String tam = request.getParameter("tam");

            if (startStr == null || endStr == null ||
                startStr.isEmpty() || endStr.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_ts and end_ts are required'}").toString();
            }

            long startTs = Long.parseLong(startStr);
            long endTs = Long.parseLong(endStr);

            String tamParam = (tam != null && !tam.isEmpty()) ? tam : null;

            List<Map<String, Object>> records = qqDao.getAccessCycleRecords(startTs, endTs, tamParam);

            // 计算平均接入成功周期
            double totalDays = 0;
            JSONArray recordsJson = new JSONArray();
            for (Map<String, Object> r : records) {
                JSONObject item = new JSONObject();
                item.put("uid", r.get("uid"));
                item.put("group_name", r.get("group_name"));
                item.put("created_at", r.get("created_at"));
                item.put("access_time", r.get("access_time"));
                item.put("access_cycle_days", r.get("access_cycle_days"));
                recordsJson.add(item);
                totalDays += (Double) r.get("access_cycle_days");
            }

            double avgCycleDays = records.size() > 0 ? totalDays / records.size() : 0;
            // 保留两位小数
            avgCycleDays = Math.round(avgCycleDays * 100.0) / 100.0;

            JSONObject data = new JSONObject();
            data.put("total_count", records.size());
            data.put("avg_access_cycle_days", avgCycleDays);
            data.put("records", recordsJson);

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            logger.info("[api/mars_alert/qq/accessCycle] tam=" + tam + ", start=" + startStr + ", end=" + endStr + ", count=" + records.size() + ", avg=" + avgCycleDays);
            return ret.toString();
        } catch (NumberFormatException e) {
            logger.error("[api/mars_alert/qq/accessCycle] invalid timestamp", e);
            return JSONObject.fromObject("{code:1, msg:'invalid timestamp format'}").toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/accessCycle] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/rankCompare", produces = "application/json;charset=UTF-8")
    public String getRankCompare() {
        logger.info("[api/mars_alert/qq/rankCompare] in");
        try {
            // 获取所有快照，按月份分组
            List<MonthlyRankSnapshot> all = qqDao.getAllRankSnapshots();

            // 按月份分组
            Map<String, List<MonthlyRankSnapshot>> monthMap = new LinkedHashMap<String, List<MonthlyRankSnapshot>>();
            for (MonthlyRankSnapshot s : all) {
                String month = s.getSnapshotMonth();
                if (!monthMap.containsKey(month)) {
                    monthMap.put(month, new ArrayList<MonthlyRankSnapshot>());
                }
                monthMap.get(month).add(s);
            }

            // 取最近两个月
            List<String> months = new ArrayList<String>(monthMap.keySet());
            if (months.size() < 2) {
                return JSONObject.fromObject("{code:1, msg:'需要至少两个月的快照数据才能对比'}").toString();
            }

            String lastMonth = months.get(0);  // 最新的
            String prevMonth = months.get(1);  // 上个月的

            List<MonthlyRankSnapshot> currentList = monthMap.get(lastMonth);
            List<MonthlyRankSnapshot> previousList = monthMap.get(prevMonth);

            // 建立 uid -> level 映射
            Map<String, String> prevMap = new HashMap<String, String>();
            Map<String, String> prevCompanyMap = new HashMap<String, String>();
            for (MonthlyRankSnapshot s : previousList) {
                prevMap.put(s.getUid(), s.getLevel());
                prevCompanyMap.put(s.getUid(), s.getCompanyName());
            }

            JSONArray newCustomers = new JSONArray();
            JSONArray upgraded = new JSONArray();
            JSONArray downgraded = new JSONArray();
            JSONArray churned = new JSONArray();

            // 遍历本月：新客户 vs 等级变化
            for (MonthlyRankSnapshot s : currentList) {
                String uid = s.getUid();
                String currentLevel = s.getLevel();
                JSONObject item = new JSONObject();
                item.put("uid", uid);
                item.put("company_name", s.getCompanyName());
                item.put("current_level", currentLevel);

                String prevLevel = prevMap.get(uid);
                if (prevLevel == null) {
                    // 不在上月快照中 -> 新增达标客户
                    newCustomers.add(item);
                } else {
                    int currentWeight = TicketController.levelToTagValue(currentLevel);
                    int prevWeight = TicketController.levelToTagValue(prevLevel);
                    if (currentWeight > prevWeight) {
                        // 等级上升
                        item.put("previous_level", prevLevel);
                        upgraded.add(item);
                    } else if (currentWeight < prevWeight) {
                        // 等级下降
                        item.put("previous_level", prevLevel);
                        downgraded.add(item);
                    }
                }
            }

            // 上月有但本月没有 -> 流失
            Set<String> currentUids = new HashSet<String>();
            for (MonthlyRankSnapshot s : currentList) {
                currentUids.add(s.getUid());
            }
            for (MonthlyRankSnapshot s : previousList) {
                if (!currentUids.contains(s.getUid())) {
                    JSONObject item = new JSONObject();
                    item.put("uid", s.getUid());
                    item.put("company_name", s.getCompanyName());
                    item.put("previous_level", s.getLevel());
                    item.put("current_level", "");
                    churned.add(item);
                }
            }

            JSONObject data = new JSONObject();
            data.put("last_month", lastMonth);
            data.put("previous_month", prevMonth);
            data.put("new_customers", newCustomers);
            data.put("upgraded_customers", upgraded);
            data.put("downgraded_customers", downgraded);
            data.put("churned_customers", churned);
            data.put("new_count", newCustomers.size());
            data.put("upgraded_count", upgraded.size());
            data.put("downgraded_count", downgraded.size());
            data.put("churned_count", churned.size());

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            logger.info("[api/mars_alert/qq/rankCompare] lastMonth=" + lastMonth + ", prevMonth=" + prevMonth);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/rankCompare] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customerleveltrend", produces = "application/json;charset=UTF-8")
    public String getCustomerLevelTrend(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/statistics/customerleveltrend] in");
        try {
            String startDay = request.getParameter("start_date");
            String endDay = request.getParameter("end_date");
            if (startDay == null || startDay.isEmpty()) {
                startDay = request.getParameter("start_day");
            }
            if (endDay == null || endDay.isEmpty()) {
                endDay = request.getParameter("end_day");
            }
            String tam = request.getParameter("tam");

            if (startDay == null || startDay.isEmpty() || endDay == null || endDay.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_date and end_date are required'}").toString();
            }

            List<Map<String, Object>> rows = qqDao.getCustomerLevelTrend(startDay, endDay, tam);
            Map<String, Map<String, Integer>> dayLevelCountMap = new LinkedHashMap<String, Map<String, Integer>>();
            for (Map<String, Object> row : rows) {
                String day = String.valueOf(row.get("snapshot_day"));
                String level = String.valueOf(row.get("level"));
                int cnt = ((Number) row.get("cnt")).intValue();
                if (!dayLevelCountMap.containsKey(day)) {
                    dayLevelCountMap.put(day, new LinkedHashMap<String, Integer>());
                }
                dayLevelCountMap.get(day).put(level, cnt);
            }

            List<String> days = buildDateRange(startDay, endDay);
            JSONArray labels = new JSONArray();
            for (String day : days) {
                labels.add(day);
            }

            JSONArray series = new JSONArray();
            String[] levels = new String[]{"L6", "L7", "L8", "L9", "L10"};
            for (String level : levels) {
                JSONArray data = new JSONArray();
                for (String day : days) {
                    Map<String, Integer> levelCountMap = dayLevelCountMap.get(day);
                    int value = 0;
                    if (levelCountMap != null && levelCountMap.containsKey(level)) {
                        value = levelCountMap.get(level);
                    }
                    data.add(value);
                }
                JSONObject item = new JSONObject();
                item.put("name", level);
                item.put("data", data);
                series.add(item);
            }

            JSONObject data = new JSONObject();
            data.put("labels", labels);
            data.put("series", series);

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customerleveltrend] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    private List<String> buildDateRange(String startDay, String endDay) throws Exception {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        Date start = sdf.parse(startDay);
        Date end = sdf.parse(endDay);
        if (start.after(end)) {
            throw new IllegalArgumentException("start_date must not be after end_date");
        }
        List<String> days = new ArrayList<String>();
        Calendar cal = Calendar.getInstance();
        cal.setTime(start);
        while (!cal.getTime().after(end)) {
            days.add(sdf.format(cal.getTime()));
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        return days;
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customerleveltambars", produces = "application/json;charset=UTF-8")
    public String getCustomerLevelTamBars(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/statistics/customerleveltambars] in");
        try {
            String startDay = request.getParameter("start_date");
            String endDay = request.getParameter("end_date");
            String tam = request.getParameter("tam");

            if (startDay == null || startDay.isEmpty() || endDay == null || endDay.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_date and end_date are required'}").toString();
            }

            Map<String, Object> barData = qqDao.getCustomerLevelTamBars(startDay, endDay, tam);
            List<Map<String, Object>> items = (List<Map<String, Object>>) barData.get("items");
            String[] levels = new String[]{"L6", "L7", "L8", "L9", "L10"};
            Map<String, Map<String, Integer>> tamLevelCountMap = new LinkedHashMap<String, Map<String, Integer>>();
            for (Map<String, Object> item : items) {
                String mainTam = String.valueOf(item.get("main_tam"));
                String level = String.valueOf(item.get("level"));
                int cnt = Integer.parseInt(String.valueOf(item.get("cnt")));
                if (!tamLevelCountMap.containsKey(mainTam)) {
                    tamLevelCountMap.put(mainTam, new LinkedHashMap<String, Integer>());
                }
                tamLevelCountMap.get(mainTam).put(level, cnt);
            }

            JSONArray labels = new JSONArray();
            for (String mainTam : tamLevelCountMap.keySet()) {
                labels.add(mainTam);
            }

            JSONArray series = new JSONArray();
            JSONArray totalData = new JSONArray();
            for (String mainTam : tamLevelCountMap.keySet()) {
                Map<String, Integer> levelCountMap = tamLevelCountMap.get(mainTam);
                int total = 0;
                if (levelCountMap != null) {
                    for (String level : levels) {
                        Integer cnt = levelCountMap.get(level);
                        total += cnt == null ? 0 : cnt.intValue();
                    }
                }
                totalData.add(total);
            }
            JSONObject totalItem = new JSONObject();
            totalItem.put("name", "L6+");
            totalItem.put("data", totalData);
            series.add(totalItem);

            for (String level : levels) {
                JSONArray data = new JSONArray();
                for (String mainTam : tamLevelCountMap.keySet()) {
                    Map<String, Integer> levelCountMap = tamLevelCountMap.get(mainTam);
                    data.add(levelCountMap == null || !levelCountMap.containsKey(level) ? 0 : levelCountMap.get(level));
                }
                JSONObject item = new JSONObject();
                item.put("name", level);
                item.put("data", data);
                series.add(item);
            }

            JSONObject data = new JSONObject();
            data.put("snapshot_day", barData.get("snapshot_day"));
            data.put("labels", labels);
            data.put("series", series);

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customerleveltambars] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customermessagetrend", produces = "application/json;charset=UTF-8")
    public String getCustomerMessageTrend(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/statistics/customermessagetrend] in");
        try {
            String startDay = request.getParameter("start_date");
            String endDay = request.getParameter("end_date");
            if (startDay == null || startDay.isEmpty() || endDay == null || endDay.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_date and end_date are required'}").toString();
            }
            Map<String, Object> trendData = qqDao.getCustomerMessageTrend(startDay, endDay);
            List<Map<String, Object>> rows = (List<Map<String, Object>>) trendData.get("rows");
            JSONArray labels = new JSONArray();
            Map<String, Integer> labelIndexMap = new LinkedHashMap<String, Integer>();
            Map<String, JSONArray> tamDataMap = new LinkedHashMap<String, JSONArray>();
            JSONArray totalData = new JSONArray();
            for (Map<String, Object> row : rows) {
                String day = String.valueOf(row.get("message_day"));
                if (!labelIndexMap.containsKey(day)) {
                    labelIndexMap.put(day, labels.size());
                    labels.add(day);
                    totalData.add(0);
                    for (JSONArray tamData : tamDataMap.values()) {
                        tamData.add(0);
                    }
                }
                String mainTam = String.valueOf(row.get("main_tam"));
                if (mainTam == null || mainTam.length() == 0 || "null".equals(mainTam)) {
                    mainTam = "未配置";
                }
                if (!tamDataMap.containsKey(mainTam)) {
                    JSONArray tamData = new JSONArray();
                    for (int i = 0; i < labels.size(); i++) {
                        tamData.add(0);
                    }
                    tamDataMap.put(mainTam, tamData);
                }
                int index = labelIndexMap.get(day);
                int count = Number.class.isInstance(row.get("message_count"))
                        ? ((Number) row.get("message_count")).intValue()
                        : Integer.parseInt(String.valueOf(row.get("message_count")));
                totalData.set(index, ((Number) totalData.get(index)).intValue() + count);
                JSONArray tamData = tamDataMap.get(mainTam);
                tamData.set(index, ((Number) tamData.get(index)).intValue() + count);
            }
            JSONArray series = new JSONArray();
            JSONObject seriesItem = new JSONObject();
            seriesItem.put("name", "消息总量");
            seriesItem.put("data", totalData);
            series.add(seriesItem);
            for (Map.Entry<String, JSONArray> entry : tamDataMap.entrySet()) {
                JSONObject tamSeries = new JSONObject();
                tamSeries.put("name", entry.getKey());
                tamSeries.put("data", entry.getValue());
                series.add(tamSeries);
            }
            JSONObject payload = new JSONObject();
            payload.put("labels", labels);
            payload.put("series", series);
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", payload);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customermessagetrend] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customermessagecustomers", produces = "application/json;charset=UTF-8")
    public String getCustomerMessageCustomers(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/statistics/customermessagecustomers] in");
        try {
            String startDay = request.getParameter("start_date");
            String endDay = request.getParameter("end_date");
            String tam = request.getParameter("tam");
            int page = parseIntWithDefault(request.getParameter("page"), 1);
            int pageSize = parseIntWithDefault(request.getParameter("page_size"), 20);
            if (startDay == null || startDay.isEmpty() || endDay == null || endDay.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_date and end_date are required'}").toString();
            }

            Map<String, Object> detail = qqDao.getCustomerMessageCustomers(startDay, endDay, tam, page, pageSize);
            JSONObject data = new JSONObject();
            data.put("total", detail.get("total"));
            data.put("page", page);
            data.put("page_size", pageSize);
            data.put("tam", tam == null ? "" : tam);
            data.put("customers", buildCustomerMessageCustomerArray((List<Map<String, Object>>) detail.get("customers")));

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customermessagecustomers] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    private int parseIntWithDefault(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return defaultValue;
        }
    }

    private JSONArray buildCustomerMessageCustomerArray(List<Map<String, Object>> customers) {
        JSONArray customersJson = new JSONArray();
        if (customers == null) {
            return customersJson;
        }
        for (Map<String, Object> customer : customers) {
            JSONObject item = new JSONObject();
            item.put("uid", customer.get("uid"));
            item.put("message_count", customer.get("message_count"));
            item.put("active_group_count", customer.get("active_group_count"));
            item.put("company_name", customer.get("company_name"));
            item.put("rank", customer.get("rank"));
            item.put("level", customer.get("level"));
            item.put("snapshot_day", customer.get("snapshot_day"));
            item.put("group_count", customer.get("group_count"));
            item.put("main_tam", customer.get("main_tam"));
            item.put("backup_tam", customer.get("backup_tam"));
            item.put("sale_name", customer.get("sale_name"));

            JSONArray groupsJson = new JSONArray();
            List<Map<String, Object>> groups = (List<Map<String, Object>>) customer.get("groups");
            if (groups != null) {
                for (Map<String, Object> group : groups) {
                    JSONObject groupJson = new JSONObject();
                    groupJson.put("group_number", group.get("group_number"));
                    groupJson.put("group_name", group.get("group_name"));
                    groupsJson.add(groupJson);
                }
            }
            item.put("groups", groupsJson);

            JSONArray issuesJson = new JSONArray();
            JSONArray issueItemsJson = new JSONArray();
            List<Map<String, Object>> issues = (List<Map<String, Object>>) customer.get("ai_summary_issues");
            if (issues != null) {
                for (Map<String, Object> issue : issues) {
                    JSONObject issueJson = new JSONObject();
                    issueJson.put("group_number", issue.get("group_number"));
                    issueJson.put("group_name", issue.get("group_name"));
                    issueJson.put("summary_date", issue.get("summary_date"));
                    issueJson.put("message_count", issue.get("message_count"));
                    issueJson.put("key_points", issue.get("key_points"));
                    issueJson.put("issues", issue.get("issues"));
                    issuesJson.add(issueJson);
                    issueItemsJson.addAll(buildAiSummaryIssueItems(issue));
                }
            }
            item.put("ai_summary_issues", issuesJson);
            item.put("ai_issue_items", issueItemsJson);
            item.put("ai_summary_issue_count", customer.get("ai_summary_issue_count"));
            customersJson.add(item);
        }
        return customersJson;
    }

    private JSONArray buildAiSummaryIssueItems(Map<String, Object> summary) {
        JSONArray result = new JSONArray();
        if (summary == null) {
            return result;
        }
        String issuesValue = String.valueOf(summary.get("issues"));
        if (issuesValue == null || issuesValue.trim().length() == 0 || "null".equals(issuesValue)) {
            return result;
        }
        try {
            JSONArray issueItems;
            String trimmed = issuesValue.trim();
            if (trimmed.startsWith("[")) {
                issueItems = JSONArray.fromObject(trimmed);
            } else {
                JSONObject parsed = JSONObject.fromObject(trimmed);
                issueItems = parsed.optJSONArray("issues");
            }
            if (issueItems == null) {
                return result;
            }
            for (int i = 0; i < issueItems.size(); i++) {
                JSONObject raw = issueItems.optJSONObject(i);
                if (raw == null) {
                    continue;
                }
                JSONObject item = new JSONObject();
                item.put("group_number", summary.get("group_number"));
                item.put("group_name", summary.get("group_name"));
                item.put("summary_date", summary.get("summary_date"));
                item.put("message_count", summary.get("message_count"));
                item.put("key_points", summary.get("key_points"));
                item.put("title", raw.optString("title", ""));
                item.put("description", raw.optString("description", raw.optString("desc", "")));
                item.put("priority", raw.optString("priority", raw.optString("level", "")));
                item.put("issue_status", raw.optString("issue_status", raw.optString("status", "")));
                item.put("source_summary_json", raw.toString());
                result.add(item);
            }
        } catch (Exception ignored) {
        }
        return result;
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customerlevelchanges", produces = "application/json;charset=UTF-8")
    public String getCustomerLevelChanges(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/statistics/customerlevelchanges] in");
        try {
            String startDay = request.getParameter("start_date");
            String endDay = request.getParameter("end_date");
            String tam = request.getParameter("tam");

            if (startDay == null || startDay.isEmpty() || endDay == null || endDay.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_date and end_date are required'}").toString();
            }

            Map<String, Object> changeData = qqDao.getCustomerLevelChanges(startDay, endDay, tam);
            JSONObject data = new JSONObject();
            data.put("snapshot_day", changeData.get("snapshot_day"));
            data.put("upgrades", buildCustomerLevelChangeArray((List<Map<String, Object>>) changeData.get("upgrades")));
            data.put("downgrades", buildCustomerLevelChangeArray((List<Map<String, Object>>) changeData.get("downgrades")));
            data.put("lost", buildCustomerLevelChangeArray((List<Map<String, Object>>) changeData.get("lost")));

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customerlevelchanges] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customerlevelsnapshot/reset/today", produces = "application/json;charset=UTF-8")
    public String resetTodayCustomerLevelSnapshot() {
        logger.info("[api/mars_alert/qq/statistics/customerlevelsnapshot/reset/today] in");
        try {
            MonthlyRankSnapshotSchedule.SnapshotResult result = monthlyRankSnapshotSchedule.resetTodaySnapshot();
            JSONObject data = new JSONObject();
            data.put("snapshot_day", result.getSnapshotDay());
            data.put("saved_count", result.getSavedCount());

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customerlevelsnapshot/reset/today] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    private JSONArray buildCustomerLevelChangeArray(List<Map<String, Object>> rows) {
        JSONArray array = new JSONArray();
        if (rows == null) {
            return array;
        }
        for (Map<String, Object> row : rows) {
            JSONObject item = new JSONObject();
            item.put("uid", row.get("uid"));
            item.put("company_name", row.get("company_name"));
            item.put("from_level", row.get("from_level"));
            item.put("to_level", row.get("to_level"));
            item.put("from_day", row.get("from_day"));
            item.put("to_day", row.get("to_day"));
            item.put("main_tam", row.get("main_tam"));
            item.put("backup_tam", row.get("backup_tam"));
            item.put("change_type", row.get("change_type"));
            array.add(item);
        }
        return array;
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customerlevelcustomers", produces = "application/json;charset=UTF-8")
    public String getCustomerLevelCustomers(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/statistics/customerlevelcustomers] in");
        try {
            String startDay = request.getParameter("start_date");
            String endDay = request.getParameter("end_date");
            String tam = request.getParameter("tam");
            String level = request.getParameter("level");

            if (startDay == null || startDay.isEmpty() || endDay == null || endDay.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_date and end_date are required'}").toString();
            }
            if (level == null || level.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'level is required'}").toString();
            }

            Map<String, Object> detail = qqDao.getCustomerLevelCustomers(startDay, endDay, tam, level);
            List<Map<String, Object>> customers = (List<Map<String, Object>>) detail.get("customers");
            JSONArray customersJson = new JSONArray();
            JSONArray uidsJson = new JSONArray();
            JSONObject levelsJson = new JSONObject();
            String[] levels = new String[]{"L6", "L7", "L8", "L9", "L10"};
            for (String itemLevel : levels) {
                levelsJson.put(itemLevel, new JSONArray());
            }
            for (Map<String, Object> customer : customers) {
                JSONObject item = new JSONObject();
                String uid = String.valueOf(customer.get("uid"));
                item.put("uid", uid);
                item.put("company_name", customer.get("company_name"));
                item.put("rank", customer.get("rank"));
                item.put("level", customer.get("level"));
                item.put("snapshot_day", customer.get("snapshot_day"));
                item.put("group_count", customer.get("group_count"));
                item.put("main_tam", customer.get("main_tam"));
                item.put("backup_tam", customer.get("backup_tam"));
                item.put("sale_name", "");

                JSONArray groupsJson = new JSONArray();
                List<Map<String, Object>> groups = (List<Map<String, Object>>) customer.get("groups");
                if (groups != null) {
                    for (Map<String, Object> group : groups) {
                        JSONObject groupJson = new JSONObject();
                        groupJson.put("group_number", group.get("group_number"));
                        groupJson.put("group_name", group.get("group_name"));
                        groupsJson.add(groupJson);
                    }
                }
                item.put("groups", groupsJson);
                customersJson.add(item);
                uidsJson.add(uid);

                String itemLevel = String.valueOf(customer.get("level"));
                if (itemLevel == null || itemLevel.length() == 0 || "null".equalsIgnoreCase(itemLevel)) {
                    itemLevel = "unknown";
                }
                if (!levelsJson.containsKey(itemLevel)) {
                    levelsJson.put(itemLevel, new JSONArray());
                }
                levelsJson.getJSONArray(itemLevel).add(item);
            }

            JSONObject data = new JSONObject();
            data.put("snapshot_day", detail.get("snapshot_day"));
            data.put("level", level);
            data.put("uids", uidsJson);
            data.put("uid_count", uidsJson.size());
            data.put("customers", customersJson);
            data.put("levels", levelsJson);

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customerlevelcustomers] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customerlevelcustomers/managers/update", produces = "application/json;charset=UTF-8")
    public String updateCustomerLevelManagers(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/statistics/customerlevelcustomers/managers/update] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String uid = bodyJson.optString("uid", "").trim();
            String mainTam = bodyJson.optString("main_tam", "").trim();
            String backupTam = bodyJson.optString("backup_tam", "").trim();

            if (uid.length() == 0) {
                return JSONObject.fromObject("{code:1, msg:'uid is required'}").toString();
            }
            if (mainTam.length() > 0 && mainTam.equals(backupTam)) {
                return JSONObject.fromObject("{code:1, msg:'main_tam and backup_tam must be different'}").toString();
            }

            Map<String, String> oldManagers = getManagersForUid(uid);
            qqDao.updateCustomerManagers(uid, mainTam, backupTam);

            final String asyncUid = uid;
            final Map<String, String> asyncOldManagers = oldManagers;
            final String asyncMainTam = mainTam;
            final String asyncBackupTam = backupTam;
            logger.info("[api/mars_alert/qq/statistics/customerlevelcustomers/managers/update] submit async uid={}, main={}, backup={}",
                    asyncUid, asyncMainTam, asyncBackupTam);
            CUSTOMER_MANAGER_CHANGE_EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        handleCustomerManagerChange(asyncUid, asyncOldManagers, asyncMainTam, asyncBackupTam);
                    } catch (Exception e) {
                        logger.error("[api/mars_alert/qq/statistics/customerlevelcustomers/managers/update] async err uid=" + asyncUid, e);
                    }
                }
            });

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("msg", "success");
            ret.put("accepted", true);
            ret.put("message", CUSTOMER_MANAGER_INVITE_SUBMITTED_MSG);
            ret.put("info", CUSTOMER_MANAGER_INVITE_SUBMITTED_MSG);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customerlevelcustomers/managers/update] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    private Map<String, String> getManagersForUid(String uid) throws Exception {
        Map<String, String> managers = new HashMap<String, String>();
        managers.put("main_tam", "");
        managers.put("backup_tam", "");
        List<String> uids = new ArrayList<String>();
        uids.add(uid);
        List<HandoverManagerRow> rows = handoverDao.getManagerRowsByUids(uids);
        for (HandoverManagerRow row : rows) {
            if (HandoverDao.LEVEL_MAIN.equals(row.getLevel())) {
                managers.put("main_tam", row.getUsername() == null ? "" : row.getUsername());
            } else if (HandoverDao.LEVEL_BACKUP.equals(row.getLevel())) {
                managers.put("backup_tam", row.getUsername() == null ? "" : row.getUsername());
            }
        }
        return managers;
    }

    private JSONObject handleCustomerManagerChange(String uid,
                                                   Map<String, String> oldManagers,
                                                   String newMainTam,
                                                   String newBackupTam) {
        JSONObject result = new JSONObject();
        JSONArray inviteResultsJson = new JSONArray();
        JSONArray notifyResultsJson = new JSONArray();
        result.put("invite_results", inviteResultsJson);
        result.put("notify_results", notifyResultsJson);

        try {
            Set<String> oldUsernames = buildUsernameSet(oldManagers.get("main_tam"), oldManagers.get("backup_tam"));
            Set<String> newUsernames = buildUsernameSet(newMainTam, newBackupTam);
            Set<String> addedUsernames = new LinkedHashSet<String>(newUsernames);
            addedUsernames.removeAll(oldUsernames);
            Set<String> removedUsernames = new LinkedHashSet<String>(oldUsernames);
            removedUsernames.removeAll(newUsernames);

            List<String> uids = new ArrayList<String>();
            uids.add(uid);
            List<HandoverGroup> groups = handoverDao.getGroupsByUids(uids);
            result.put("group_count", groups.size());
            result.put("added_managers", JSONArray.fromObject(addedUsernames));
            result.put("removed_managers", JSONArray.fromObject(removedUsernames));

            List<HandoverEmployee> addedEmployees = getEmployeesForUsernames(addedUsernames);
            logger.info("[handleCustomerManagerChange] uid={} groups={} added={} removed={} employees={}",
                    uid, groups.size(), addedUsernames, removedUsernames, addedEmployees.size());
            if (addedEmployees.size() > 0 && groups.size() > 0) {
                for (int i = 0; i < groups.size(); i++) {
                    HandoverInviteResult inviteResult = qqGroupHookClient.inviteMembers(groups.get(i), addedEmployees);
                    inviteResultsJson.add(JSONObject.fromObject(inviteResult));
                    logger.info("[handleCustomerManagerChange] invite uid={} group={} status={} message={}",
                            uid, groups.get(i).getGroupNumber(), inviteResult.getStatus(), inviteResult.getMessage());
                }
            } else {
                logger.warn("[handleCustomerManagerChange] skip invite uid={} groups={} addedEmployees={}",
                        uid, groups.size(), addedEmployees.size());
            }

            notifyAddedManagers(uid, newMainTam, newBackupTam, oldManagers, addedUsernames, groups, notifyResultsJson);
            notifyRemovedManagers(uid, newMainTam, newBackupTam, oldManagers, removedUsernames, groups, notifyResultsJson);
        } catch (Exception e) {
            logger.error("[handleCustomerManagerChange] uid={} err", uid, e);
            result.put("error", e.getMessage());
        }
        return result;
    }

    private Set<String> buildUsernameSet(String first, String second) {
        Set<String> usernames = new LinkedHashSet<String>();
        addUsername(usernames, first);
        addUsername(usernames, second);
        return usernames;
    }

    private void addUsername(Set<String> usernames, String username) {
        if (username != null && username.trim().length() > 0) {
            usernames.add(username.trim());
        }
    }

    private List<HandoverEmployee> getEmployeesForUsernames(Set<String> usernames) throws Exception {
        List<HandoverEmployee> employees = new ArrayList<HandoverEmployee>();
        for (String username : usernames) {
            HandoverEmployee employee = handoverDao.getEmployeeByUsername(username);
            if (employee == null) {
                employee = new HandoverEmployee();
                employee.setUsername(username);
                employee.setInviteUserid(username);
                logger.warn("[handleCustomerManagerChange] user not found, fallback username={}", username);
            }
            employees.add(employee);
        }
        return employees;
    }

    private void notifyAddedManagers(String uid,
                                     String newMainTam,
                                     String newBackupTam,
                                     Map<String, String> oldManagers,
                                     Set<String> addedUsernames,
                                     List<HandoverGroup> groups,
                                     JSONArray notifyResultsJson) {
        for (String username : addedUsernames) {
            String role = getManagerRole(username, newMainTam, newBackupTam);
            String message = buildAddedManagerMessage(uid, role, newMainTam, newBackupTam, oldManagers, groups);
            sendManagerChangeNotice(username, "added", message, notifyResultsJson);
        }
    }

    private void notifyRemovedManagers(String uid,
                                       String newMainTam,
                                       String newBackupTam,
                                       Map<String, String> oldManagers,
                                       Set<String> removedUsernames,
                                       List<HandoverGroup> groups,
                                       JSONArray notifyResultsJson) {
        for (String username : removedUsernames) {
            String role = getManagerRole(username, oldManagers.get("main_tam"), oldManagers.get("backup_tam"));
            String message = buildRemovedManagerMessage(uid, role, newMainTam, newBackupTam, oldManagers, groups);
            sendManagerChangeNotice(username, "removed", message, notifyResultsJson);
        }
    }

    private String getManagerRole(String username, String mainTam, String backupTam) {
        if (username != null && username.equals(mainTam)) {
            return "主 TAM";
        }
        if (username != null && username.equals(backupTam)) {
            return "备 TAM";
        }
        return "负责人";
    }

    private String buildAddedManagerMessage(String uid,
                                            String role,
                                            String newMainTam,
                                            String newBackupTam,
                                            Map<String, String> oldManagers,
                                            List<HandoverGroup> groups) {
        StringBuilder sb = new StringBuilder();
        sb.append("**<font color='info'>大客户主备负责人变更</font>**\n");
        sb.append(" > **UID：**").append(uid).append("\n");
        sb.append(" > **你的角色：**").append(role).append("\n");
        sb.append(" > **当前主 TAM：**").append(emptyToDash(newMainTam)).append("\n");
        sb.append(" > **当前备 TAM：**").append(emptyToDash(newBackupTam)).append("\n");
        sb.append(" > **原主 TAM：**").append(emptyToDash(oldManagers.get("main_tam"))).append("\n");
        sb.append(" > **原备 TAM：**").append(emptyToDash(oldManagers.get("backup_tam"))).append("\n");
        sb.append(" > **关联企业微信群：**").append(groups.size()).append(" 个\n");
        sb.append(" > **动作：**系统已尝试拉你进入关联企业微信群，请开始服务该客户。");
        appendGroupPreview(sb, groups);
        return sb.toString();
    }

    private String buildRemovedManagerMessage(String uid,
                                              String role,
                                              String newMainTam,
                                              String newBackupTam,
                                              Map<String, String> oldManagers,
                                              List<HandoverGroup> groups) {
        StringBuilder sb = new StringBuilder();
        sb.append("**<font color='warning'>大客户主备负责人变更</font>**\n");
        sb.append(" > **UID：**").append(uid).append("\n");
        sb.append(" > **原角色：**").append(role).append("\n");
        sb.append(" > **原主 TAM：**").append(emptyToDash(oldManagers.get("main_tam"))).append("\n");
        sb.append(" > **原备 TAM：**").append(emptyToDash(oldManagers.get("backup_tam"))).append("\n");
        sb.append(" > **新主 TAM：**").append(emptyToDash(newMainTam)).append("\n");
        sb.append(" > **新备 TAM：**").append(emptyToDash(newBackupTam)).append("\n");
        sb.append(" > **关联企业微信群：**").append(groups.size()).append(" 个\n");
        sb.append(" > **动作：**你已不再服务该客户，请从相关客户群中退出。");
        appendGroupPreview(sb, groups);
        return sb.toString();
    }

    private void appendGroupPreview(StringBuilder sb, List<HandoverGroup> groups) {
        int limit = Math.min(groups.size(), 8);
        for (int i = 0; i < limit; i++) {
            HandoverGroup group = groups.get(i);
            sb.append("\n > - ").append(emptyToDash(group.getGroupName())).append("（").append(emptyToDash(group.getGroupNumber())).append("）");
        }
        if (groups.size() > limit) {
            sb.append("\n > - 其余 ").append(groups.size() - limit).append(" 个群请在大客户看板查看");
        }
    }

    private String emptyToDash(String value) {
        return value == null || value.trim().length() == 0 ? "-" : value.trim();
    }

    private void sendManagerChangeNotice(String username,
                                         String action,
                                         String message,
                                         JSONArray notifyResultsJson) {
        JSONObject item = new JSONObject();
        item.put("username", username);
        item.put("action", action);
        try {
            WechatTool.sendMarkDownToPerson(message, username);
            item.put("status", "success");
        } catch (Exception e) {
            logger.warn("[sendManagerChangeNotice] username={} action={} failed", username, action, e);
            item.put("status", "failed");
            item.put("message", e.getMessage());
        }
        notifyResultsJson.add(item);
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customerlevelcustomers/sales", produces = "application/json;charset=UTF-8")
    public String getCustomerLevelSales(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/statistics/customerlevelcustomers/sales] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            JSONArray uidJson = bodyJson.optJSONArray("uids");
            if (uidJson == null) {
                return JSONObject.fromObject("{code:1, msg:'uids is required'}").toString();
            }

            final Map<String, Future<String>> saleFutureByUid = new HashMap<String, Future<String>>();
            for (int i = 0; i < uidJson.size(); i++) {
                final String uid = uidJson.optString(i, "").trim();
                if (uid.length() == 0 || saleFutureByUid.containsKey(uid)) {
                    continue;
                }
                saleFutureByUid.put(uid, CUSTOMER_SALE_EXECUTOR.submit(new Callable<String>() {
                    @Override
                    public String call() throws Exception {
                        return TicketController.getSalesByUid(uid);
                    }
                }));
            }

            JSONObject salesJson = new JSONObject();
            for (Map.Entry<String, Future<String>> entry : saleFutureByUid.entrySet()) {
                try {
                    salesJson.put(entry.getKey(), entry.getValue().get(2500, TimeUnit.MILLISECONDS));
                } catch (Exception saleError) {
                    entry.getValue().cancel(true);
                    logger.warn("[api/mars_alert/qq/statistics/customerlevelcustomers/sales] get sale failed, uid={}", entry.getKey(), saleError);
                    salesJson.put(entry.getKey(), "");
                }
            }

            JSONObject data = new JSONObject();
            data.put("sales", salesJson);
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customerlevelcustomers/sales] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/customerlevelcustomers/levelhistory", produces = "application/json;charset=UTF-8")
    public String getCustomerLevelHistory(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/statistics/customerlevelcustomers/levelhistory] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String startDay = bodyJson.optString("start_date", "").trim();
            String endDay = bodyJson.optString("end_date", "").trim();
            JSONArray uidJson = bodyJson.optJSONArray("uids");
            if (startDay.length() == 0 || endDay.length() == 0) {
                return JSONObject.fromObject("{code:1, msg:'start_date and end_date are required'}").toString();
            }
            if (uidJson == null) {
                return JSONObject.fromObject("{code:1, msg:'uids is required'}").toString();
            }

            List<String> uids = new ArrayList<String>();
            for (int i = 0; i < uidJson.size(); i++) {
                String uid = uidJson.optString(i, "").trim();
                if (uid.length() > 0 && !uids.contains(uid)) {
                    uids.add(uid);
                }
            }

            Map<String, List<Map<String, Object>>> historyByUid = qqDao.getCustomerLevelHistory(startDay, endDay, uids);
            JSONObject historyJson = new JSONObject();
            for (Map.Entry<String, List<Map<String, Object>>> entry : historyByUid.entrySet()) {
                JSONArray itemsJson = new JSONArray();
                for (Map<String, Object> history : entry.getValue()) {
                    JSONObject itemJson = new JSONObject();
                    itemJson.put("snapshot_day", history.get("snapshot_day"));
                    itemJson.put("level", history.get("level"));
                    itemsJson.add(itemJson);
                }
                historyJson.put(entry.getKey(), itemsJson);
            }

            JSONObject data = new JSONObject();
            data.put("history", historyJson);
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/customerlevelcustomers/levelhistory] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/keycustomers/add", produces = "application/json;charset=UTF-8")
    public String addKeyCustomer(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/statistics/keycustomers/add] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String uid = bodyJson.optString("uid", "").trim();
            if (uid.length() == 0) {
                return JSONObject.fromObject("{code:1, msg:'uid is required'}").toString();
            }
            qqDao.addKeyCustomer(uid);
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("msg", "success");
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/keycustomers/add] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/keycustomers/status/update", produces = "application/json;charset=UTF-8")
    public String updateKeyCustomerStatus(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/statistics/keycustomers/status/update] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String uid = bodyJson.optString("uid", "").trim();
            String customerStatus = bodyJson.optString("customer_status", "").trim();
            if (uid.length() == 0) {
                return JSONObject.fromObject("{code:1, msg:'uid is required'}").toString();
            }
            if (!"active".equals(customerStatus) && !"inactive".equals(customerStatus)) {
                return JSONObject.fromObject("{code:1, msg:'invalid customer_status'}").toString();
            }
            qqDao.updateKeyCustomerStatus(uid, customerStatus);
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("msg", "success");
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/keycustomers/status/update] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/keycustomers/list", produces = "application/json;charset=UTF-8")
    public String listKeyCustomers(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/statistics/keycustomers/list] in");
        try {
            String startDay = request.getParameter("start_date");
            String endDay = request.getParameter("end_date");
            if (startDay == null || startDay.isEmpty() || endDay == null || endDay.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_date and end_date are required'}").toString();
            }

            List<Map<String, Object>> items = qqDao.getKeyCustomerDetails(startDay, endDay);

            JSONObject result = new JSONObject();
            result.put("code", 0);
            result.put("data", items);
            return result.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/keycustomers/list] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/keycustomers/issues/status/update", produces = "application/json;charset=UTF-8")
    public String updateKeyCustomerIssueStatus(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/statistics/keycustomers/issues/status/update] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            long issueId = bodyJson.optLong("id", 0);
            String issueStatus = bodyJson.optString("issue_status", "").trim();
            String handledBy = bodyJson.optString("handled_by", "").trim();
            String remark = bodyJson.optString("remark", "").trim();
            if (issueId <= 0) {
                return JSONObject.fromObject("{code:1, msg:'id is required'}").toString();
            }
            if (!"follow_up".equals(issueStatus) && !"resolved".equals(issueStatus)) {
                return JSONObject.fromObject("{code:1, msg:'invalid issue_status'}").toString();
            }
            qqDao.updateKeyCustomerIssueStatus(issueId, issueStatus, handledBy, remark);
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("msg", "success");
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/keycustomers/issues/status/update] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/keycustomers/issues/update", produces = "application/json;charset=UTF-8")
    public String updateKeyCustomerIssue(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/statistics/keycustomers/issues/update] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            long issueId = bodyJson.optLong("id", 0);
            String summaryDate = bodyJson.optString("summary_date", "").trim();
            String title = bodyJson.optString("title", "").trim();
            String description = bodyJson.optString("description", "").trim();
            String priority = bodyJson.optString("priority", "medium").trim();
            String issueStatus = bodyJson.optString("issue_status", "follow_up").trim();
            String sourceSummaryJson = bodyJson.optString("source_summary_json", "").trim();
            String handledBy = bodyJson.optString("handled_by", "").trim();
            String handledAt = bodyJson.optString("handled_at", "").trim();
            String remark = bodyJson.optString("remark", "").trim();
            if (issueId <= 0) {
                return JSONObject.fromObject("{code:1, msg:'id is required'}").toString();
            }
            if (title.length() == 0) {
                return JSONObject.fromObject("{code:1, msg:'title is required'}").toString();
            }
            if (!"follow_up".equals(issueStatus) && !"resolved".equals(issueStatus)) {
                return JSONObject.fromObject("{code:1, msg:'invalid issue_status'}").toString();
            }
            qqDao.updateKeyCustomerIssue(issueId, summaryDate, title, description, priority, issueStatus, sourceSummaryJson, handledBy, handledAt, remark);
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("msg", "success");
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/keycustomers/issues/update] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/keycustomers/issues/delete", produces = "application/json;charset=UTF-8")
    public String deleteKeyCustomerIssue(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/statistics/keycustomers/issues/delete] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            long issueId = bodyJson.optLong("id", 0);
            if (issueId <= 0) {
                return JSONObject.fromObject("{code:1, msg:'id is required'}").toString();
            }
            qqDao.deleteKeyCustomerIssue(issueId);
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("msg", "success");
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/keycustomers/issues/delete] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/keycustomers/issues/add", produces = "application/json;charset=UTF-8")
    public String addKeyCustomerIssue(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/qq/statistics/keycustomers/issues/add] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String uid = bodyJson.optString("uid", "").trim();
            String groupNumber = bodyJson.optString("group_number", "").trim();
            String groupName = bodyJson.optString("group_name", "").trim();
            String summaryDate = bodyJson.optString("summary_date", "").trim();
            String title = bodyJson.optString("title", "").trim();
            String description = bodyJson.optString("description", "").trim();
            String priority = bodyJson.optString("priority", "medium").trim();
            String sourceSummaryJson = bodyJson.optString("source_summary_json", "").trim();
            if (uid.length() == 0 || title.length() == 0) {
                return JSONObject.fromObject("{code:1, msg:'uid and title are required'}").toString();
            }
            long issueId = qqDao.addKeyCustomerIssue(uid, groupNumber, groupName, summaryDate, title,
                    description, priority, sourceSummaryJson);
            JSONObject data = new JSONObject();
            data.put("id", issueId);
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/keycustomers/issues/add] err", e);
            JSONObject ret = new JSONObject();
            ret.put("code", 1);
            ret.put("msg", e.getMessage() == null ? "err" : e.getMessage());
            return ret.toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/statistics/keycustomers/chatrecords", produces = "application/json;charset=UTF-8")
    public String getKeyCustomerChatRecords(HttpServletRequest request) {
        logger.info("[api/mars_alert/qq/statistics/keycustomers/chatrecords] in");
        try {
            String groupNumber = request.getParameter("group_number");
            String day = request.getParameter("date");
            if (groupNumber == null || groupNumber.trim().length() == 0 || day == null || day.trim().length() < 10) {
                return JSONObject.fromObject("{code:1, msg:'group_number and date are required'}").toString();
            }
            List<Map<String, Object>> records = qqDao.getKeyCustomerChatRecords(groupNumber.trim(), day.trim().substring(0, 10));
            JSONObject data = new JSONObject();
            data.put("records", records);
            data.put("total", records.size());
            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/statistics/keycustomers/chatrecords] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/proposalsByTime", produces = "application/json;charset=UTF-8")
    public String getProposalsByTime(HttpServletRequest request) {
        try {
            String startStr = request.getParameter("start_ts");
            String endStr = request.getParameter("end_ts");
            String tam = request.getParameter("tam");
            if (startStr == null || endStr == null || startStr.isEmpty() || endStr.isEmpty()) {
                return JSONObject.fromObject("{msg:'start_ts and end_ts are required'}").toString();
            }
            long startTs = Long.parseLong(startStr);
            long endTs = Long.parseLong(endStr);
            List<QqGroupProposal> list = qqDao.getProposalsByTimeRange(startTs, endTs,tam);

            JSONArray itemsJson = new JSONArray();
            for (QqGroupProposal p : list) {
                JSONObject item = new JSONObject();
                item.put("id", p.getId());
                item.put("uid", p.getUid());
                item.put("company", p.getCompany());
                item.put("group_name", p.getGroupName());
                item.put("proposer", p.getProposer());
                item.put("support_category", p.getSupportCategory());
                item.put("services", p.getServices());
                item.put("remark", p.getRemark());
                item.put("need_internal_group", p.getNeedInternalGroup());
                item.put("need_internal_alarm_group", p.getNeedInternalAlarmGroup());
                item.put("created_at", p.getCreatedAt());
                item.put("tam",p.getTam());
                item.put("level",p.getLevel());
                itemsJson.add(item);
            }
            return itemsJson.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/qq/proposalsByTime] err", e);
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    public static boolean hasExactTenDigits(String input) {
        if (input == null || input.trim().isEmpty()) {
            return false;
        }
        return EXACT_TEN_DIGITS_PATTERN.matcher(input).find();
    }
    /**
     * 核心方法：传入 uid，发送 GET 请求并返回接口响应内容
     * @param uid 用户ID（入参，不可为 null 或空字符串）
     * @return 接口返回的字符串内容
     * @throws Exception 抛出请求过程中的异常（可根据业务需求自定义异常封装）
     */
    public static String getOverviewByUid(String uid) throws Exception {
        // 1. 校验入参（避免无效请求）
        if (uid == null || uid.trim().isEmpty()) {
            throw new IllegalArgumentException("uid 不能为空，请传入有效的用户ID");
        }

        // 2. 声明必要的变量
        CloseableHttpClient httpClient = null;
        CloseableHttpResponse httpResponse = null;
        String responseContent = null;

        try {
            // 3. 创建 HttpClient 实例（默认客户端）
            httpClient = HttpClients.createDefault();

            // 4. 拼接完整 URL（使用 URIBuilder 避免 URL 编码问题）
            URIBuilder uriBuilder = new URIBuilder("http://uc-biz.bo.internal.qiniu.io/user/overview");
            uriBuilder.addParameter("uid", uid); // 拼接 uid 参数
            URI uri = uriBuilder.build();

            // 5. 创建 HttpGet 请求实例，设置请求 URL
            HttpGet httpGet = new HttpGet(uri);


            // 7. 执行 GET 请求，获取响应结果
            httpResponse = httpClient.execute(httpGet);

            // 8. 解析响应结果：获取响应实体并转换为字符串
            if (httpResponse.getEntity() != null) {
                // EntityUtils.toString 自动处理响应流的关闭，编码指定为 UTF-8 避免乱码
                responseContent = EntityUtils.toString(httpResponse.getEntity(), "UTF-8");
            }

        } finally {
            // 9. 关闭资源（HttpClient 资源必须手动关闭，避免内存泄漏）
            if (httpResponse != null) {
                httpResponse.close();
            }
            if (httpClient != null) {
                httpClient.close();
            }
        }

        // 10. 返回接口响应内容
        return responseContent;
    }

    private static int parsePositiveInt(String value, int fallback) {
        try {
            int parsed = Integer.parseInt(value);
            return parsed > 0 ? parsed : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    private static JSONObject createPagedResult(JSONArray items, int total, int page, int limit) {
        JSONObject result = new JSONObject();
        result.put("items", items);
        result.put("total", total);
        result.put("current_page", page);
        result.put("limit", limit);
        return result;
    }

    private JSONObject findUserIdByDept(Emp emp) {
        JSONObject request = new JSONObject();
        request.put("nick_name", emp == null ? "" : emp.getName());
        request.put("dept_name", emp == null ? "" : emp.getDeptName());
        request.put("division_name", emp == null ? "" : emp.getDivision());
        logger.info("[api/mars_alert/qq/createGroup] has_group=true, resolve {}", request);
        return parseJsonObject(sendPostJsonRequest(FIND_USER_ID_BY_DEPT_URL, request.toString()));
    }

    private static String extractExternalUserId(JSONObject response) {
        if (response == null || !response.optBoolean("success", false)) {
            return "";
        }
        String externalId = response.optString("external_id", "").trim();
        if (externalId.isEmpty() || "null".equalsIgnoreCase(externalId)) {
            return "";
        }
        return externalId;
    }

    private JSONObject buildLocalCreateGroupRequest(String groupName, Emp... emps) {
        JSONArray members = new JSONArray();
        Set<String> seen = new LinkedHashSet<String>();
        addCreateGroupMember(members, seen, LOCAL_CREATE_GROUP_FIXED_MEMBER);
        for (String extra : LOCAL_CREATE_GROUP_DEFAULT_MEMBERS) {
            addCreateGroupMember(members, seen, extra);
        }
        if (emps != null) {
            for (Emp emp : emps) {
                addCreateGroupMember(members, seen, formatCreateGroupMember(emp));
            }
        }
        JSONObject request = new JSONObject();
        request.put("members", members);
        request.put("name", groupName);
        request.put("prepare_only", false);
        return request;
    }

    private void addCreateGroupMember(JSONArray members, Set<String> seen, String member) {
        if (member == null || member.trim().isEmpty() || !seen.add(member.trim())) return;
        members.add(member.trim());
    }

    private String firstNonEmpty(String... values) {
        if (values == null) return "";
        for (String value : values) {
            if (value != null && !value.trim().isEmpty()) return value.trim();
        }
        return "";
    }

    static String toLocalGroupId(String qq) {
        if (qq == null) return "";
        String value = qq.trim();
        if (value.isEmpty() || value.contains("@chatroom")) return "";
        if (value.startsWith("R:")) return value;
        return "R:" + value;
    }

    static String[] parseDateRange(String start, String end, String dateRange) {
        String startDay = parseDay(start);
        String endDay = parseDay(end);
        if (startDay.isEmpty() || endDay.isEmpty()) {
            String range = dateRange == null ? "" : dateRange.trim();
            if (!range.isEmpty()) {
                String[] parts = range.split("[,~～至/]+");
                if (parts.length >= 2) {
                    if (startDay.isEmpty()) startDay = parseDay(parts[0]);
                    if (endDay.isEmpty()) endDay = parseDay(parts[1]);
                } else if (parts.length == 1) {
                    String day = parseDay(parts[0]);
                    if (startDay.isEmpty()) startDay = day;
                    if (endDay.isEmpty()) endDay = day;
                }
            }
        }
        if (startDay.isEmpty() && !endDay.isEmpty()) startDay = endDay;
        if (endDay.isEmpty() && !startDay.isEmpty()) endDay = startDay;
        return new String[]{startDay, endDay};
    }

    /**
     * 解析起止时间，返回 [startInclusive, endExclusive]，格式 yyyy-MM-dd HH:mm:ss。
     * 只给到分钟时，结束分钟本身包含在内（右开区间推到下一分钟）。
     */
    static String[] parseDateTimeRange(String start, String end, String dateRange) {
        ParsedDateTime startDt = parseDateTime(start);
        ParsedDateTime endDt = parseDateTime(end);
        if (startDt == null || endDt == null) {
            String range = dateRange == null ? "" : dateRange.trim();
            if (!range.isEmpty()) {
                String[] parts = range.split("[,~～至/]+");
                if (parts.length >= 2) {
                    if (startDt == null) startDt = parseDateTime(parts[0]);
                    if (endDt == null) endDt = parseDateTime(parts[1]);
                } else if (parts.length == 1) {
                    ParsedDateTime day = parseDateTime(parts[0]);
                    if (startDt == null) startDt = day;
                    if (endDt == null) endDt = day;
                }
            }
        }
        if (startDt == null && endDt != null) startDt = endDt;
        if (endDt == null && startDt != null) endDt = startDt;
        if (startDt == null || endDt == null) {
            return new String[]{"", ""};
        }
        return new String[]{formatDateTime(startDt.toInclusiveStart()), formatDateTime(endDt.toExclusiveEnd())};
    }

    static ParsedDateTime parseDateTime(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return null;
        trimmed = trimmed.replace('T', ' ');
        TimeZone tz = TimeZone.getTimeZone("Asia/Shanghai");
        Calendar cal = Calendar.getInstance(tz);
        if (trimmed.matches("\\d{10,13}")) {
            long ts = Long.parseLong(trimmed);
            if (trimmed.length() <= 10) ts = ts * 1000L;
            cal.setTimeInMillis(ts);
            return new ParsedDateTime(cal, Calendar.SECOND);
        }
        if (trimmed.length() < 10 || !trimmed.substring(0, 10).matches("\\d{4}-\\d{2}-\\d{2}")) {
            return null;
        }
        try {
            if (trimmed.length() >= 19) {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
                sdf.setTimeZone(tz);
                sdf.setLenient(false);
                cal.setTime(sdf.parse(trimmed.substring(0, 19)));
                return new ParsedDateTime(cal, Calendar.SECOND);
            }
            if (trimmed.length() >= 16) {
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
                sdf.setTimeZone(tz);
                sdf.setLenient(false);
                cal.setTime(sdf.parse(trimmed.substring(0, 16)));
                return new ParsedDateTime(cal, Calendar.MINUTE);
            }
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
            sdf.setTimeZone(tz);
            sdf.setLenient(false);
            cal.setTime(sdf.parse(trimmed.substring(0, 10)));
            return new ParsedDateTime(cal, Calendar.DATE);
        } catch (Exception e) {
            return null;
        }
    }

    static String formatDateTime(Calendar cal) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        sdf.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        return sdf.format(cal.getTime());
    }

    static class ParsedDateTime {
        private final Calendar calendar;
        private final int field;

        ParsedDateTime(Calendar calendar, int field) {
            this.calendar = calendar;
            this.field = field;
        }

        Calendar toInclusiveStart() {
            Calendar cal = (Calendar) calendar.clone();
            if (field == Calendar.DATE) {
                cal.set(Calendar.HOUR_OF_DAY, 0);
                cal.set(Calendar.MINUTE, 0);
                cal.set(Calendar.SECOND, 0);
            } else if (field == Calendar.MINUTE) {
                cal.set(Calendar.SECOND, 0);
            }
            cal.set(Calendar.MILLISECOND, 0);
            return cal;
        }

        Calendar toExclusiveEnd() {
            Calendar cal = toInclusiveStart();
            cal.add(field, 1);
            return cal;
        }
    }

    static String parseDay(String value) {
        if (value == null) return "";
        String trimmed = value.trim();
        if (trimmed.isEmpty()) return "";
        if (trimmed.length() >= 10 && trimmed.substring(0, 10).matches("\\d{4}-\\d{2}-\\d{2}")) {
            return trimmed.substring(0, 10);
        }
        if (trimmed.matches("\\d{10,13}")) {
            long ts = Long.parseLong(trimmed);
            if (trimmed.length() <= 10) ts = ts * 1000L;
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
            sdf.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
            return sdf.format(new Date(ts));
        }
        return "";
    }

    private String formatCreateGroupMember(Emp emp) {
        if (emp == null) return null;
        String name = emp.getName();
        if (name == null || name.trim().isEmpty()) return null;
        name = name.trim();
        String dept = emp.getDeptName();
        if (dept == null || dept.trim().isEmpty()) return name;
        return name + "@" + dept.trim();
    }

    private JSONObject parseJsonObject(String body) {
        if (body == null || body.trim().isEmpty()) {
            JSONObject error = new JSONObject();
            error.put("msg", "err");
            error.put("info", "建群服务无响应");
            return error;
        }
        String trimmed = body.trim();
        if (trimmed.startsWith("{")) {
            try {
                return JSONObject.fromObject(trimmed);
            } catch (Exception ignored) {
            }
        }
        JSONObject error = new JSONObject();
        error.put("msg", "err");
        error.put("info", trimmed);
        return error;
    }

    private static String createGroupError(String info) {
        JSONObject error = new JSONObject();
        error.put("msg", "err");
        error.put("info", info);
        return error.toString();
    }

    private static String getCreateGroupErrorInfo(JSONObject response, String fallback) {
        String[] detailFields = {"info", "message", "error", "detail"};
        for (String field : detailFields) {
            String detail = response.optString(field, "").trim();
            if (!detail.isEmpty()) {
                return detail;
            }
        }
        String msg = response.optString("msg", "").trim();
        if (!msg.isEmpty() && !"err".equalsIgnoreCase(msg)) {
            return msg;
        }
        return fallback;
    }

    private static String sendPostJsonRequest(String url, String jsonBody) {
        return sendPostJsonRequest(url, jsonBody, 0);
    }

    private static String sendPostJsonRequest(String url, String jsonBody, int timeoutMs) {
        // 创建可关闭的 HttpClient 实例（推荐，支持资源释放）
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            // 1. 构建 POST 请求对象
            HttpPost httpPost = new HttpPost(url);
            if (timeoutMs > 0) {
                httpPost.setConfig(RequestConfig.custom()
                        .setConnectTimeout(Math.min(timeoutMs, 15000))
                        .setConnectionRequestTimeout(15000)
                        .setSocketTimeout(timeoutMs)
                        .build());
            }

            // 2. 设置请求头（与 curl 命令中的头信息一致）
            // Content-Type：指定请求体为 JSON 格式，编码 UTF-8
            httpPost.setHeader("Content-Type", "application/json;charset=UTF-8");
            // Accept：指定期望接收的响应格式为 JSON，编码 UTF-8
            httpPost.setHeader("Accept", "application/json;charset=UTF-8");

            // 3. 封装 JSON 请求体
            // StringEntity：封装字符串请求体，指定编码为 UTF-8，避免中文乱码
            StringEntity stringEntity = new StringEntity(jsonBody, StandardCharsets.UTF_8);
            // 明确设置请求体的 Content-Type（与请求头保持一致，增强兼容性）
            stringEntity.setContentType("application/json;charset=UTF-8");
            httpPost.setEntity(stringEntity);

            // 4. 执行请求，获取响应
            try (CloseableHttpResponse response = httpClient.execute(httpPost)) {
                // 5. 解析响应实体
                HttpEntity responseEntity = response.getEntity();
                if (responseEntity != null) {
                    // 将响应实体转换为字符串，指定编码 UTF-8
                    return EntityUtils.toString(responseEntity, StandardCharsets.UTF_8);
                } else {
                    return "接口响应无内容";
                }
            } catch (ClientProtocolException e) {
                e.printStackTrace();
                return "请求协议异常：" + e.getMessage();
            } catch (IOException e) {
                e.printStackTrace();
                return "请求 IO 异常：" + e.getMessage();
            }
        } catch (IOException e) {
            e.printStackTrace();
            return "HttpClient 创建/关闭异常：" + e.getMessage();
        }
    }
    boolean tamContains(String tam,String[] tams){
        boolean tamContains = false;
        for(String t:tams){
            if(tam.trim().equals(t.trim())){
                tamContains = true;
                break;
            }
        }
        return tamContains;

    }

     List<String> randomTam(int number){
        List<String> nameList = new ArrayList<>();
        Collections.addAll(nameList, NAMES);
        Collections.shuffle(nameList);
        List<String> selected = nameList.subList(0, number);
        return selected;
    }

    String randomTam(String without){
        List<String> nameList = new ArrayList<>();
        for(String name:NAMES){
            if(!without.trim().equals(name.trim())){
                nameList.add(name);
            }
        }
        Collections.shuffle(nameList);
        List<String> selected = nameList.subList(0, 1);
        return selected.get(0);
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/qq/fillJuneLevels", produces = "application/json;charset=UTF-8")
    public String fillJuneLevels() {
        logger.info("[fillJuneLevels] 手动触发回填6月份level");
        monthlyRankSnapshotSchedule.fillJuneLevels();
        return "{\"code\":0,\"msg\":\"回填任务已启动，请查看日志\"}";
    }

    public static void main(String[] args) throws Exception {
        System.out.println(getOverviewByUid("1383612404"));
    }



}
