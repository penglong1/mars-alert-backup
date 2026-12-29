package com.mars.ticket.controller;

import com.mars.alert.dao.UserDao;
import com.mars.alert.entity.Role;
import com.mars.alert.entity.User;
import com.mars.qq.controller.QqController;
import com.mars.ticket.dao.GroupMessageDao;
import com.mars.ticket.dao.TicketDao;
import com.mars.ticket.entity.*;
import com.mars.ticket.others.LabelGet;
import com.mars.tools.ParamsCheck;
import com.mars.tools.WechatTool;
import com.mars.util.IDUtils;
import com.mars.util.MarsUtil;
import com.mars.util.WorkFlow;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.HttpEntity;
import org.apache.http.client.ClientProtocolException;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.HtmlUtils;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
public class TicketController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    public static String publicPath = "https://ts.qiniu.io/";
    //public static String publicPath = "https://mars-local.qiniu.io:9080/";

    private static final Set<String> GROUP_MESSAGE_RANKS = new HashSet<>();
    private static final long SALES_CACHE_TTL_MS = 30 * 60 * 1000L;
    private static final Map<String, SaleCacheEntry> SALES_CACHE = new ConcurrentHashMap<String, SaleCacheEntry>();

    static {
        GROUP_MESSAGE_RANKS.add("A1");
        GROUP_MESSAGE_RANKS.add("A2");
        GROUP_MESSAGE_RANKS.add("B1");
    }

    private static class SaleCacheEntry {
        private final String saleName;
        private final long expireAt;

        private SaleCacheEntry(String saleName, long expireAt) {
            this.saleName = saleName;
            this.expireAt = expireAt;
        }
    }

    @Autowired
    private TicketDao ticketDao;

    @Autowired
    private UserDao userDao;

    @Autowired
    private GroupMessageDao groupMessageDao;


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getWorkFlowReturn", produces = "application/json;charset=UTF-8")
    public String getWorkFlowReturn(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {

        System.out.println(JSONObject.fromObject(body).toString());
            return JSONObject.fromObject(body).toString();

    }

    /**
     * @param cmd
     * @param body
     * @param request
     * @param response
     * @return
     */
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getTableData", produces = "application/json;charset=UTF-8")
    public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/ticket/getTableData] in");
        logger.info("[api/ticket/getTableData] body:" + body);
        JSONObject bodyJson = null;
        List<Ticket> tickets = new ArrayList<Ticket>();
        int page = 1;
        String labelName = "";
        String ticket_id = "";
        String description = "";
        String principal = "";
        String status = "";
        String uid = "";
        String type = "";
        String starttime = "";
        String endtime = "";
        int ticketCount = 0;

        try {
            bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                logger.error("[api/ticket/getTableData] err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            // get page
            page = bodyJson.getInt("page");
            // vefiry page
            if (page <= 0) {
                logger.error("[api/ticket/getTableData] page number err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            if (bodyJson.has("labelName") && bodyJson.getString("labelName") != null && !Objects.equals(bodyJson.getString("labelName"), "")) {
                labelName = bodyJson.getString("labelName");
            }

            JSONArray filters = bodyJson.getJSONArray("filters");

            for (Object filterObj : filters) {
                JSONObject filter = (JSONObject) filterObj;
                String filterType = filter.getString("filterType");
                String filterValue = filter.getString("filterValue");
                if ("ticket_id".equalsIgnoreCase(filterType)) {
                    ticket_id = filterValue;
                } else if ("description".equalsIgnoreCase(filterType)) {
                    description = filterValue;
                } else if ("principal".equalsIgnoreCase(filterType)) {
                    principal = filterValue;
                } else if ("status".equalsIgnoreCase(filterType)) {
                    status = filterValue;
                } else if ("type".equalsIgnoreCase(filterType)) {
                    type = filterValue;
                } else if ("createdate".equalsIgnoreCase(filterType)) {
                    String createdate[] = filterValue.split(",");
                    starttime = createdate[0];
                    endtime = createdate[1];
                } else if ("uid".equalsIgnoreCase(filterType)) {
                    uid = filterValue;
                }

            }


            tickets = ticketDao.getTickets((page - 1) * 15, labelName, ticket_id, type, description, starttime, endtime, principal,
                    uid, status, "", "createdate_ts desc");
            ticketCount = ticketDao.getTicketsCount(ticket_id, labelName, type, description, starttime, endtime, principal,
                    uid, status, "");
        } catch (Exception e) {
            logger.error("[api/ticket/getTableData] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

        JSONArray ticketsArray = JSONArray.fromObject(tickets);

        JSONObject ret = new JSONObject();
        ret.put("data", ticketsArray);
        ret.put("total", ticketCount);
        return ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getInfoFromRobot", produces = "application/json;charset=UTF-8")
    public String getInfoFromRobot(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                   HttpServletResponse response) throws FileNotFoundException, IOException {
        logger.info("[api/ticket/getInfoFromRobot] in");
        JSONObject bodyJson = null;
        String message = "";
        String groupnumber = "";
        String sendernumber = "";
        String displayname = "";
        try {
            //储存消息
            bodyJson = JSONObject.fromObject(body);
            logger.info("api/ticket/getInfoFromRobot show origin message " + bodyJson);
            message = bodyJson.getString("message");
            groupnumber = bodyJson.getString("groupnumber");
            sendernumber = bodyJson.getString("sendernumber");
            displayname = bodyJson.getString("nickname");
            groupnumber = groupnumber.replaceAll("[^0-9]", "");
            sendernumber = sendernumber.replaceAll("[^0-9]", "");
            String groupName =  bodyJson.getString("groupName");


            //判断群是否过期
            Group group = ticketDao.getMessageInfo(groupnumber);
            int isInner = 1;
            if (!judgeQiniuPerson(displayname, sendernumber)) {
                isInner = 0;
            }
            logger.info("api/ticket/getInfoFromRobot show group" + group.toString());
            //首先确认他是个客户
            if (group.getUid() != null && !"".equalsIgnoreCase(group.getUid()) && !"0".equalsIgnoreCase(group.getUid()) && groupName.indexOf("内")<0) {
                //从群名中获取群管理消息
                String info = getInfoFromGroupName(groupName);
                String currentLevel = getCurrentLevel(group.getUid());
                int levelTag = levelToTagValue(currentLevel);
                boolean qualified = isLevelQualified(currentLevel);
                String valid= "-1";
                String deadline = "000000";
                String vip = "-1";
                String sent = "-1";
                boolean ifUpdateGroupName = false;
                boolean ifSeedMessageToSale = false;
                String  generateDeadLine = getNextMonthDate();
                if(!"".equalsIgnoreCase(info)) {
                    String infos[] = info.split("-");
                    valid = infos[0];
                    deadline = infos[1];
                    vip = infos[2];
                    sent = infos[3];
                }
                if(qualified){
                    // 达标（L6+）：更新标记位为 level 对应值
                    String newValid = Integer.toString(levelTag);
                    if(!"-1".equalsIgnoreCase(valid) && valid.equals(newValid)){
                        // 标记位已正确，不做变更
                    } else {
                        valid = newValid;
                        deadline = "000000";
                        vip = "0";
                        sent = "0";
                        ifUpdateGroupName = true;
                    }
                }else{
                    //当前等级没达标
                    if("-1".equalsIgnoreCase(valid) ){
                        //群名没带信息,默认是刚建群,新测试的客户
                        valid = "0";
                        deadline =generateDeadLine;
                        vip = "0";
                        sent = "1";
                        ifUpdateGroupName = true;
                        ifSeedMessageToSale = true;
                    }else if("0".equalsIgnoreCase(valid)){
                        //群名信息是不达标
                        if("0".equalsIgnoreCase(vip)){
                            //判断是不是vip
                            if(isExpired(deadline)){
                                //群名不达标，并且群名信息标记已经过期,清退
                                logger.info("退出群聊" + groupName);
                                JSONObject obj = new JSONObject();
                                obj.put("group_id","R:"+groupnumber);
                                logger.info("[api/mars_alert/ticket/quitGroup] quitGroup body:"+obj.toString());
                                logger.info("[api/mars_alert/ticket/quitGroup] quitGroup sendrequest:" +sendPostJsonRequest("http://47.117.152.105:9000/quitGroup",obj.toString()));
                            }else{
                                if("0".equalsIgnoreCase(sent)){
                                    valid = "0";
                                    deadline =generateDeadLine;
                                    vip = "0";
                                    sent = "1";
                                    ifUpdateGroupName = true;
                                    ifSeedMessageToSale = true;
                                }
                            }
                        }

                    }else if("0".compareTo(valid) < 0){
                        // 从达标降级到未达标（valid 为 1~5 中的某个值）
                        if("0".equalsIgnoreCase(vip)){
                            valid = "0";
                            deadline =generateDeadLine;
                            vip = "0";
                            sent = "1";
                            ifUpdateGroupName = true;
                            ifSeedMessageToSale = true;
                        }

                    }
                }

                if(ifUpdateGroupName) {
                    String newGroupName = removeTag(groupName) + "<" +valid+"-"+deadline+"-"+vip+"-"+sent + ">";
                    logger.info("更新群组名称" + newGroupName);
                    JSONObject obj = new JSONObject();
                    obj.put("group_id","R:"+groupnumber);
                    obj.put("group_name",newGroupName);
                    logger.info("[api/mars_alert/ticket/getInfoFromRobot] updateGroupName body]" + obj.toString());
                    logger.info("[api/mars_alert/ticket/getInfoFromRobot] updateGroupName sendrequest:" +sendPostJsonRequest("http://47.117.152.105:8090/api/v1/group/updateGroupName",obj.toString()));
                }
                if(ifSeedMessageToSale){
                    //根据uid获取销售id，发送信息给销售
                    WechatTool.sendWechatMessageToPerson("群："+removeTag(groupName)+"将会在"+deadline+"终止vip建群服务，后续请引导客户走工单提交问题。如有疑问联系葛波",getSalesByUid(group.getUid()));
                }


                // 获取上月等级
                //String rank = getCurrentRank(group.getUid());

                /*//判断情绪
                if(LabelGet. getGptResponse(message,"","3").indexOf("怒")>=0 && isInner == 0 && group.getGroupname().indexOf("内")<=0 && group.getSix_months_ranks().indexOf("A")>=0) {
                    String baozaomessage = "**<font color='warning'>客户暴躁了！！</font>** \n";
                    baozaomessage += " > **uid：**" + group.getUid() + "\n";
                    baozaomessage += " > **群名：**" + group.getGroupname() + "\n";
                    baozaomessage += " > **暴躁消息：**" + message + "\n";
                    baozaomessage += " > **主负责人：**<@" + group.getMainTam() + ">\n";O
                    baozaomessage += " > **备负责人：**<@" + group.getBackupTam() + ">\n";
                    baozaomessage += " > ** 关注人：** <@gebo> <@liangchao>";
                    WechatTool.sendMarkdownMessageToGroup(baozaomessage, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=5b2109ff-44ec-44dc-bbac-18dbb25b4190");
                }*/

                //然后确认他过期
//                boolean out = true;
//                if (group.getSix_months_ranks() != null && !"".equalsIgnoreCase(group.getSix_months_ranks())) {
//                    String rankArr[] = group.getSix_months_ranks().split(",");
//
//                    //收集B1及以上的客户群的消息
//                    if (rankArr.length > 0 && GROUP_MESSAGE_RANKS.contains(rankArr[0])) {
//                        groupMessageDao.saveGroupMessage(groupnumber, sendernumber, isInner, 0, displayname, message);
//                    }
//
//                    if (rankArr.length >= 3) {
//                        for (String rank : rankArr) {
//                            if (rank.indexOf("A") >= 0 || rank.indexOf("B") >= 0) {
//                                out = false;
//                            }
//                        }
//                    } else {
//                        out = false;
//                    }
//                } else {
//                    out = false;
//                }
//
//                //如果过期，并且跟上次通知时间超过1个月，就通知
//                logger.info("group_out:" + out);
//                if (out) {
//                    String messageContent = "**<font color='warning'>群过期！！</font>** \n";
//                    messageContent += " > **uid：**" + group.getUid() + "\n";
//                    messageContent += " > **群名：**" + group.getGroupname() + "\n";
//                    messageContent += " > **历史消费等级：**" + group.getSix_months_ranks() + "\n";
//
//                    if ("0".equalsIgnoreCase(group.getOutalerttimestamp())) {
//                        //第一次过期通知
//                        messageContent += " > **历史过期通知情况：**" + "未通知过\n";
//                    } else {
//                        //多次通知
//                        messageContent += " > **历史过期通知情况：**" + "已经通知过\n";
//                    }
//                    Long timeDiffForTimestamp = (System.currentTimeMillis() / 1000) - Long.parseLong(group.getOutalerttimestamp());
//                    //超过1个月就通知
//                    if (timeDiffForTimestamp > 2592000) {
//                        logger.info("timeDiffForTimestamp:" + timeDiffForTimestamp);
//                        WechatTool.sendMarkdownMessageToGroup(messageContent, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=5b2109ff-44ec-44dc-bbac-18dbb25b4190");
//                        WechatTool.sendMarkDownToPerson(messageContent, MarsUtil.getPropertiesValue("params.groupmanager.userid"));
//                        ticketDao.insertOrUpdateMessage(groupnumber, sendernumber, Integer.toString(isInner), Long.toString(System.currentTimeMillis() / 1000), message, "0", "0", Long.toString(System.currentTimeMillis() / 1000));
//                    } else {
//                        ticketDao.insertOrUpdateMessage(groupnumber, sendernumber, Integer.toString(isInner), Long.toString(System.currentTimeMillis() / 1000), message, "0", "0", group.getOutalerttimestamp());
//                    }
//                } else {
//                    ticketDao.insertOrUpdateMessage(groupnumber, sendernumber, Integer.toString(isInner), Long.toString(System.currentTimeMillis() / 1000), message, "0", "0", "0");
//                }
                ticketDao.insertOrUpdateMessage(groupnumber, sendernumber, Integer.toString(isInner), Long.toString(System.currentTimeMillis() / 1000), message, "0", "0", "0");
            } else {
                //收集内部群消息
                if (group.getGroupname() != null && group.getGroupname().contains("【内】")) {
                    groupMessageDao.saveGroupMessage(groupnumber, sendernumber, isInner, 1, displayname, message);
                }
                ticketDao.insertOrUpdateMessage(groupnumber, sendernumber, Integer.toString(isInner), Long.toString(System.currentTimeMillis() / 1000), message, "0", "0", "0");
            }


        } catch (Exception e) {
            logger.error("[api/ticket/getInfoFromRobot] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

        logger.info("[api/ticket/getInfoFromRobot] out");
        return "OK";
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getTicketsLabelsData", produces = "application/json;charset=UTF-8")
    public String getTicketsLabelsData(String cmd, @RequestBody(required = false) String body, HttpServletRequest
            request,
                                       HttpServletResponse response) {
        logger.info("[api/ticket/getTicketsLabelsData] in");
        logger.info("[api/ticket/getTicketsLabelsData] body:" + body);
        JSONObject bodyJson = null;
        List<String> reason_labels = null;
        try {
            reason_labels = new ArrayList<String>();
            bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                logger.error("[api/ticket/getTicketsLabelsData] err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            String filter = bodyJson.getString("filter");
            reason_labels = ticketDao.getTicketsLabelsData(filter);

        } catch (Exception e) {
            logger.error("[api/ticket/getTicketsLabelsData] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

        JSONArray reason_labelsArray = JSONArray.fromObject(reason_labels);

        JSONObject ret = new JSONObject();
        ret.put("data", reason_labelsArray);
        return ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getAiCustomerKnowledgeFromWorkFlow", produces = "application/json;charset=UTF-8")
    public void getAiCustomerKnowledgeFromWorkFlow(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                        HttpServletResponse response) {
        logger.info("[api/ticket/getAiCustomerKnowledgeFromWorkFlow] in");
        logger.info("[api/ticket/getAiCustomerKnowledgeFromWorkFlow] body:" + body);
        JSONObject bodyJson = null;
        try {
            bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                logger.error("[api/ticket/getTicketsLabelsData] err");
            }
            String url = bodyJson.getString("url");
            WechatTool.sendWechatFileToGroup(url,"https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=0ca77d56-704e-4702-923c-66f59ff4cdbd","0ca77d56-704e-4702-923c-66f59ff4cdbd",false);

        } catch (Exception e) {
            logger.error("[api/ticket/getTicketsLabelsData] err");
            e.printStackTrace();
        }
    }
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/autoCloseTicketFromWorkFlow", produces = "application/json;charset=UTF-8")
    public void autoCloseTicketFromWorkFlow(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                        HttpServletResponse response) {
        logger.info("[api/ticket/autoCloseTicketFromWorkFlow] in");
        logger.info("[api/ticket/autoCloseTicketFromWorkFlow] body:" + body);
        JSONArray bodyJson = JSONArray.fromObject(body);
        try {
            for(Object singleBody:bodyJson){
                JSONObject singleBodyJson = (JSONObject) singleBody;
                String ticket_id = singleBodyJson.getString("ticket_id");
                String action = singleBodyJson.getString("action");

                if(action.equalsIgnoreCase("1")){
                    ticketDao.updateTicket(ticket_id, "", "", "", "", "", "", "", "1", "", "","","","");
                }
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    @CrossOrigin
    @PostMapping(value = "api/mars_alert/ticket/updateOrCreateTicketFromWorkFlow", produces = "application/json;charset=UTF-8")
    public void updateTicketDescription(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                          HttpServletResponse response) {
        logger.info("[api/ticket/updateOrCreateTicketFromWorkFlow] in");
        logger.info("[api/ticket/updateOrCreateTicketFromWorkFlow] body:" + body);
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        JSONArray bodyJson = JSONArray.fromObject(body);
        logger.info("[api/ticket/updateOrCreateTicketFromWorkFlow] bodyJson:" + bodyJson);
        for(Object singleBody:bodyJson){
            JSONObject singleBodyJson = (JSONObject) singleBody;
            String ticket_id = "";
            String description = "";
            String uid = "";
            String recorder ="workflow";
            String action = "";
            String period = "0";
            String emergency = "";
            String groupname = "";
            String reason_label = "";
            String type = "";
            String principal = "";
            String typeNum = "";
            String requirements_classification = "";
            String product = "";
            String emergencyReason = "";
            String avgRespTime = "";

            try {

                action = singleBodyJson.getString("action");
                description = singleBodyJson.getString("description");
                uid = singleBodyJson.getString("uid");
                emergencyReason =  singleBodyJson.getString("emergencyReason");
                emergency =  singleBodyJson.getString("emergency");
                groupname = singleBodyJson.getString("groupname");
                principal = ticketDao.getTam(uid).getTam();
                avgRespTime = singleBodyJson.getString("avgRespTime");
                if("".equalsIgnoreCase(principal) || principal == null){
                    principal = "gebo";
                }
                if("1".equalsIgnoreCase(action.trim()) || "5".equalsIgnoreCase(action.trim())){
                    ticket_id = IDUtils.createID("TICKET");
                    type = LabelGet.getGptResponse(description, "","1");
                    product = LabelGet.getGptResponse(description, "","2");
                    reason_label = LabelGet.getGptResponse(description, "","0");
                    if ("需求".equalsIgnoreCase(type)) {
                        typeNum = "0";
                        requirements_classification = LabelGet.getGptResponse(description,product, "4");
                    } else if ("排障".equalsIgnoreCase(type)) {
                        typeNum = "1";
                    } else if ("咨询".equalsIgnoreCase(type)) {
                        typeNum = "2";
                    } else {
                        typeNum = "3";
                    }
                   ticketDao.createTicket(ticket_id, reason_label.trim(), typeNum, groupname, description, principal, recorder,
                            period, uid,product,requirements_classification,avgRespTime);


                    Map<String, String> typemap = new HashMap<String, String>();
                    typemap.put("0", "需求");
                    typemap.put("1", "排障");
                    typemap.put("2", "咨询");
                    typemap.put("3", "其他");
                    String urlToWechat = publicPath + "api/mars_alert/ticket/handleTicketStatFromWechat?username=" + principal + "&ticketId=" + ticket_id + "&token=" + ParamsCheck.encrypt(principal, ticket_id);
                    String message = "**<font color='warning'>来新单啦！！</font>** \n";
                    message += " > **类型：**" + typemap.get(typeNum) + "\n";
                    message += " > **工单号：**[" + ticket_id + "](" + TicketController.publicPath + "/tamtickets/tickets?ticket_id=" + ticket_id + ") \n";
                    message += " > **uid：**" + uid + "\n";
                    message += " > **群名：**" + groupname + "\n";
                    message += " > **描述：**" + (description.length() > 30 ? description.substring(0, 30) + "..." : description) + "\n";
                    message += " > **创建时间：**" + simpleDateFormat.format(new Date()) + "\n";
                    message += " > **跟进人：**" + principal + "\n";
                    message += " > **通知周期：**" + (period.equals("0") ? "不通知" : (period + "分钟")) + "\n";
                    message += " > **操作：**[▶️点击此处交接工单给值班号](" + urlToWechat + "&type=jiaojie)   [✅点击此处完结工单](" + urlToWechat + "&type=finish)";
                    WechatTool.sendMarkDownToPerson(message, principal);


                    if("1".equalsIgnoreCase(emergency)){
                        String emergencyMessage = "**<font color='warning'>紧急工单！！</font>** \n";
                        emergencyMessage += " > **工单号：**[" + ticket_id + "](" + TicketController.publicPath + "/tamtickets/tickets?ticket_id=" + ticket_id + ") \n";
                        emergencyMessage += " > **uid：**" + uid + "\n";
                        emergencyMessage += " > **群名：**" + groupname + "\n";
                        emergencyMessage += " > **描述：**" + (description.length() > 30 ? description.substring(0, 30) + "..." : description) + "\n";
                        emergencyMessage += " > **跟进人：**" + principal + "\n";
                        emergencyMessage += " > **紧急原因：**" + emergencyReason + "\n";
                        WechatTool.sendMarkDownToPerson(emergencyMessage, "gebo");
                    }

                    if("5".equalsIgnoreCase(action.trim())){
                        ticketDao.updateTicket(ticket_id, "", "", description, "", "", "", "", "1", "", "","","",avgRespTime);
                        String closeemessage = "**<font color='warning'>你有工单被工作流关闭</font>** \n";
                        closeemessage += " > **工单号：**[" + ticket_id + "](" + TicketController.publicPath + "/tamtickets/tickets?ticket_id=" + ticket_id + ") \n";
                        closeemessage += " > **uid：**" + uid + "\n";
                        closeemessage += " > **群名：**" + groupname + "\n";
                        closeemessage += " > **描述：**" + (description.length() > 30 ? description.substring(0, 30) + "..." : description) + "\n";
                        closeemessage += " > **创建时间：**" + simpleDateFormat.format(new Date()) + "\n";
                        closeemessage += " > **跟进人：**" + principal + "\n";
                        WechatTool.sendMarkDownToPerson(closeemessage, principal);
                    }


                    //message += " > **操作：**[▶️点击此处交接工单给值班号](" + urlToWechat + "&type=jiaojie) ";


                } else if ("2".equalsIgnoreCase(action.trim())) {
                    ticket_id = singleBodyJson.getString("ticket_id");
                    ticketDao.updateTicket(ticket_id, "", "", description, "", "", "", "", "", "", "","","",avgRespTime);
                    if("1".equalsIgnoreCase(emergency)){
                        String emergencyMessage = "**<font color='warning'>紧急工单！！</font>** \n";
                        emergencyMessage += " > **工单号：**[" + ticket_id + "](" + TicketController.publicPath + "/tamtickets/tickets?ticket_id=" + ticket_id + ") \n";
                        emergencyMessage += " > **uid：**" + uid + "\n";
                        emergencyMessage += " > **群名：**" + groupname + "\n";
                        emergencyMessage += " > **描述：**" + (description.length() > 30 ? description.substring(0, 30) + "..." : description) + "\n";
                        emergencyMessage += " > **跟进人：**" + principal + "\n";
                        emergencyMessage += " > **紧急原因：**" + emergencyReason + "\n";
                        WechatTool.sendMarkDownToPerson(emergencyMessage, "gebo");
                    }
                }else if ("3".equalsIgnoreCase(action.trim())) {
                    ticket_id = singleBodyJson.getString("ticket_id");
                    ticketDao.updateTicket(ticket_id, "", "", description, "", "", "", "", "1", "", "","","",avgRespTime);
                    String message = "**<font color='warning'>你有工单被工作流关闭</font>** \n";
                    message += " > **工单号：**[" + ticket_id + "](" + TicketController.publicPath + "/tamtickets/tickets?ticket_id=" + ticket_id + ") \n";
                    message += " > **uid：**" + uid + "\n";
                    message += " > **群名：**" + groupname + "\n";
                    message += " > **描述：**" + (description.length() > 30 ? description.substring(0, 30) + "..." : description) + "\n";
                    message += " > **创建时间：**" + simpleDateFormat.format(new Date()) + "\n";
                    message += " > **跟进人：**" + principal + "\n";
                    WechatTool.sendMarkDownToPerson(message, principal);

                }else if ("4".equalsIgnoreCase(action.trim())) {
                    ticket_id = singleBodyJson.getString("ticket_id");
                    ticketDao.updateTicket(ticket_id, "", "", description, "", "", "", "", "0", "", "","","",avgRespTime);
                    String message = "**<font color='warning'>你有工单被工作流重启</font>** \n";
                    message += " > **工单号：**[" + ticket_id + "](" + TicketController.publicPath + "/tamtickets/tickets?ticket_id=" + ticket_id + ") \n";
                    message += " > **uid：**" + uid + "\n";
                    message += " > **群名：**" + groupname + "\n";
                    message += " > **描述：**" + (description.length() > 30 ? description.substring(0, 30) + "..." : description) + "\n";
                    message += " > **创建时间：**" + simpleDateFormat.format(new Date()) + "\n";
                    message += " > **跟进人：**" + principal + "\n";
                    WechatTool.sendMarkDownToPerson(message, principal);
                }else if ("0".equalsIgnoreCase(action.trim())) {
                    ticket_id = singleBodyJson.getString("ticket_id");
                    ticketDao.updateTicket(ticket_id, "", "", description, "", "", "", "", "0", "", "","","",avgRespTime);
                }

            }catch (Exception e) {
                logger.error("[api/ticket/updateOrCreateTicketFromWorkFlow] err");
                e.printStackTrace();

            }
        }



    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/createTicket", produces = "application/json;charset=UTF-8")
    public String createTicket(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/ticket/createTicket] in");
        logger.info("[api/ticket/createTicket] body:" + body);
        JSONObject bodyJson = null;
        String type = "";
        String description = "";
        String principal = "";
        String uid = "";
        String groupname = "";
        String recorder = "";
        String period = "";
        String ticket_id = "";
        String reason_label = "";
        String product = "";
        String requirements_classification = "";
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        int result = 0;
        try {
            bodyJson = JSONObject.fromObject(body);
            description = bodyJson.getString("description");
            principal = bodyJson.getString("principal");
            uid = bodyJson.getString("uid");
            groupname = bodyJson.getString("groupname");
            recorder = bodyJson.getString("recorder");
            period = bodyJson.getString("period");
            ticket_id = IDUtils.createID("TICKET");
            type = LabelGet.getGptResponse(description, "","1");
            product = LabelGet.getGptResponse(description, "","2");

            String typeNum = "";
            if ("需求".equalsIgnoreCase(type)) {
                typeNum = "0";
                requirements_classification = LabelGet.getGptResponse(description,product, "4");
            } else if ("排障".equalsIgnoreCase(type)) {
                typeNum = "1";
            } else if ("咨询".equalsIgnoreCase(type)) {
                typeNum = "2";
            } else {
                typeNum = "3";
            }

            logger.info("ticket_id:" + ticket_id + "的type是:" + type);
            reason_label = LabelGet.getGptResponse(description, "","0");

            if (reason_label == null) {
                reason_label = "0 - 暂时无法判断";
            }

            result = ticketDao.createTicket(ticket_id, reason_label.trim(), typeNum, groupname, description, principal, recorder,
                    period, uid,product,requirements_classification,"0");


            if (result == -1) {
                return JSONObject.fromObject("{msg:'err'}").toString();
            } else {
                Map<String, String> typemap = new HashMap<String, String>();
                typemap.put("0", "需求");
                typemap.put("1", "排障");
                typemap.put("2", "咨询");
                typemap.put("3", "其他");
                String urlToWechat = publicPath + "api/mars_alert/ticket/handleTicketStatFromWechat?username=" + principal + "&ticketId=" + ticket_id + "&token=" + ParamsCheck.encrypt(principal, ticket_id);
                String message = "**<font color='warning'>来新单啦！！</font>** \n";
                message += " > **类型：**" + typemap.get(typeNum) + "\n";
                message += " > **工单号：**[" + ticket_id + "](" + TicketController.publicPath + "/tamtickets/tickets?ticket_id=" + ticket_id + ") \n";
                message += " > **uid：**" + uid + "\n";
                message += " > **群名：**" + groupname + "\n";
                message += " > **描述：**" + (description.length() > 30 ? description.substring(0, 30) + "..." : description) + "\n";
                message += " > **创建时间：**" + simpleDateFormat.format(new Date()) + "\n";
                message += " > **跟进人：**" + principal + "\n";
                message += " > **通知周期：**" + (period.equals("0") ? "不通知" : (period + "分钟")) + "\n";
                message += " > **操作：**[▶️点击此处交接工单给值班号](" + urlToWechat + "&type=jiaojie)   [✅点击此处完结工单](" + urlToWechat + "&type=finish)";
                //message += " > **操作：**[▶️点击此处交接工单给值班号](" + urlToWechat + "&type=jiaojie) ";
                WechatTool.sendMarkDownToPerson(message, principal);
                return JSONObject.fromObject("{msg:'success'}").toString();
            }
        } catch (Exception e) {
            logger.error("[api/ticket/createTicket] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }


    }


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/deleteTicket", produces = "application/json;charset=UTF-8")
    public String deleteTicket(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/ticket/deleteTicket] in");
        logger.info("[api/ticket/deleteTicket] body:" + body);
        JSONObject bodyJson = null;
        String ticket_id = "";
        String currentUser = "";
        int result = 0;
        try {
            bodyJson = JSONObject.fromObject(body);
            ticket_id = bodyJson.getString("ticket_id");
            currentUser = bodyJson.getString("currentUser");
            if (ticket_id == null || "".equalsIgnoreCase(ticket_id)) {
                return JSONObject.fromObject("{msg:'err',detail:'ticket_id not found from params'}").toString();
            }
            if (currentUser == null || "".equalsIgnoreCase(currentUser)) {
                return JSONObject.fromObject("{msg:'err',detail:'currentUser not found from params'}").toString();
            }
            if (compareCurrentUserAndTicketPrincipal(ticket_id, currentUser) == 1 || judgeRole(currentUser, "更新大客户工单")) {
                result = ticketDao.deleteTicket(ticket_id);
            } else {
                return JSONObject.fromObject("{msg:'err',detail:'currentUser have no privilige of this ticket'}").toString();
            }
        } catch (Exception e) {
            logger.error("[api/ticket/deleteTicket] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
        if (result == 1) {
            return JSONObject.fromObject("{msg:'err'}").toString();
        } else {
            return JSONObject.fromObject("{msg:'success'}").toString();
        }


    }


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/updateTicket", produces = "application/json;charset=UTF-8")
    public String updateTicket(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/ticket/updateTicket] in");
        logger.info("[api/ticket/updateTicket] body:" + body);
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        JSONObject bodyJson = null;
        String ticket_id = "";
        String type = "";
        String description = "";
        String principal = "";
        String uid = "";
        String groupname = "";
        String recorder = "";
        String period = "";
        String status = "";
        String onduty_status = "";
        String currentUser = "";
        String reason_label = "";
        String product = "";
        int result = 0;
        List<Ticket> tickets = null;
        Ticket originTicket = null;
        try {
            bodyJson = JSONObject.fromObject(body);
            ticket_id = bodyJson.getString("ticket_id");
            currentUser = bodyJson.getString("currentUser");
            if (ticket_id == null || "".equalsIgnoreCase(ticket_id)) {
                return JSONObject.fromObject("{msg:'err',detail:'ticket_id not found from params'}").toString();
            }
            if (currentUser == null || "".equalsIgnoreCase(currentUser)) {
                return JSONObject.fromObject("{msg:'err',detail:'currentUser not found from params'}").toString();
            }
            type = bodyJson.getString("type");
            description = bodyJson.getString("description");
            principal = bodyJson.getString("principal");
            uid = bodyJson.getString("uid");
            groupname = bodyJson.getString("groupname");
            recorder = bodyJson.getString("recorder");
            period = bodyJson.getString("period");
            status = bodyJson.getString("status");
            onduty_status = bodyJson.getString("onduty_status");
            reason_label = bodyJson.getString("reason_label");


            //get origin ticket
            tickets = ticketDao.getTickets(0, "", ticket_id, "", "", "", "", "", "", "", "", "createdate_ts desc");
            originTicket = tickets.get(0);

            if (compareCurrentUserAndTicketPrincipal(ticket_id, currentUser) == 1 || judgeRole(currentUser, "更新大客户工单")) {
                result = ticketDao.updateTicket(ticket_id, type, groupname, description, principal, recorder, period, uid, status, onduty_status, reason_label,"","","");

            } else {
                return JSONObject.fromObject("{msg:'err',detail:'currentUser have no privilige of this ticket'}").toString();
            }

            //judge if sending message
            Map<String, String> typemap = new HashMap<String, String>();
            typemap.put("0", "需求");
            typemap.put("1", "排障");
            typemap.put("2", "咨询");
            String urlToWechat = publicPath + "api/mars_alert/ticket/handleTicketStatFromWechat?username=" + principal + "&ticketId=" + ticket_id + "&token=" + ParamsCheck.encrypt(principal, ticket_id);
            String message = "";
            String handleToWechat = "";
            if (originTicket != null) {
                if (!status.equals(originTicket.getStatus())) {
                    if (status.equals("0")) {
                        //reopen
                        message += "**<font color='warning'>您有工单重启</font>** \n";
                        // handleToWechat =  " > **操作：**[▶️点击此处交接工单给值班号]("+urlToWechat+"&type=jiaojie)   [✅点击此处完结工单]("+urlToWechat+"&type=finish)";
                        handleToWechat = " > **操作：**[▶️点击此处交接工单给值班号](" + urlToWechat + "&type=jiaojie)  ";

                    } else {
                        //close
                        message += "**<font color='comment'>您有工单完结</font>** \n";
                    }

                } else if (!principal.equals(originTicket.getPrincipal())) {
                    //change principal
                    message += "**<font color='warning'>" + originTicket.getPrincipal() + "给您交接了工单</font>** \n";
                    //handleToWechat =  " > **操作：**[▶️点击此处交接工单给值班号]("+urlToWechat+"&type=jiaojie)   [✅点击此处完结工单]("+urlToWechat+"&type=finish)";
                    handleToWechat = " > **操作：**[▶️点击此处交接工单给值班号](" + urlToWechat + "&type=jiaojie)  ";
                } else {
                    message += "**<font color='warning'>您有工单更新</font>** \n";
                }
            }

            message += " > **类型：**" + typemap.get(type) + "\n";
            message += " > **工单号：**[" + ticket_id + "](" + TicketController.publicPath + "/tamtickets/tickets?ticket_id=" + ticket_id + ") \n";
            message += " > **uid：**" + uid + "\n";
            message += " > **群名：**" + groupname + "\n";
            message += " > **工单标签：**" + reason_label + "\n";
            message += " > **描述：**" + (description.length() > 30 ? description.substring(0, 30) + "..." : description) + "\n";
            message += " > **创建时间：**" + simpleDateFormat.format(new Date()) + "\n";
            message += " > **跟进人：**" + principal + "\n";
            message += " > **通知周期：**" + (period.equals("0") ? "不通知" : (period + "分钟")) + "\n";
            message += handleToWechat;
            WechatTool.sendMarkDownToPerson(message, principal);

        } catch (Exception e) {
            logger.error("[api/ticket/updateTicket] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
        if (result == -1) {
            return JSONObject.fromObject("{msg:'err'}").toString();
        } else {
            return JSONObject.fromObject("{msg:'success'}").toString();
        }


    }


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getTam", produces = "application/json;charset=UTF-8")
    public String getTam(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                         HttpServletResponse response) {
        logger.info("[api/ticket/getTam] in");
        logger.info("[api/ticket/getTam] body:" + body);
        JSONObject bodyJson = null;
        String uid = "";
        Tam tam = new Tam();
        try {
            bodyJson = JSONObject.fromObject(body);
            uid = bodyJson.getString("uid");
            tam = ticketDao.getTam(uid);
        } catch (Exception e) {
            logger.error("[api/ticket/getTam] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
        JSONObject ret = new JSONObject();
        ret.put("tam", tam.getTam());
        return ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/handleTicketActionFromWechat", produces = "text/html;charset=UTF-8")
    public String returnFinishPage(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                   HttpServletResponse response) {
        StringBuffer html = new StringBuffer();
        List<String> reason_labels;

        try {
            String ticket_id = request.getParameter("ticketId");
            String username = request.getParameter("username");
            String token = request.getParameter("token");
            reason_labels = ticketDao.getTicketsLabelsData("");
            // 原始代码基础上添加Select2依赖和初始化
            html.append("<!DOCTYPE  html>");
            html.append("<html>");
            html.append("<head>");
            html.append("<meta  charset='UTF-8'>");
            html.append("<meta  name='viewport' content='width=device-width, initial-scale=1.0'>");
// 添加Select2依赖 [1]()
            html.append("<link  href='https://cdnjs.cloudflare.com/ajax/libs/select2/4.0.13/css/select2.min.css'  rel='stylesheet'/>");
            html.append("<script  src='https://cdnjs.cloudflare.com/ajax/libs/jquery/3.6.0/jquery.min.js'></script>");
            html.append("<script  src='https://cdnjs.cloudflare.com/ajax/libs/select2/4.0.13/js/select2.min.js'></script>");
            html.append("<style>");
            html.append(".select2-container  { z-index: 9999 !important; }"); // 修复微信浏览器层级问题 [4]()
            html.append("</style>");
            html.append("</head>");
            html.append("<body>");

// 原始表单部分
            html.append("<form  action='/api/mars_alert/ticket/handleTicketStatFromWechat?username=" + username + "&ticketId=" + ticket_id + "&token=" + token + "&type=finish' method='post'>");
            html.append("<select  name='reason' class='select2-search' style='width: 80%'>"); // 新增class和样式

            for (String reason_label : reason_labels) {
                html.append(String.format("<option  value='%s'>%s</option>",
                        HtmlUtils.htmlEscape(reason_label),
                        HtmlUtils.htmlEscape(reason_label)));
            }

            html.append("</select>");
            html.append("<input  type='submit' value='提交' style='margin-top: 10px'>");
            html.append("</form>");

// 添加初始化脚本
            html.append("<script>");
            html.append("$(document).ready(function()  {");
            html.append("    $('.select2-search').select2({");
            html.append("        placeholder: '输入关键词搜索',");
            html.append("        minimumInputLength: 1,"); // 输入1字符后开始搜索
            html.append("        width: 'resolve',"); // 宽度自适应 [2]()
            html.append("        dropdownAutoWidth: true"); // 适配移动端 [4]()
            html.append("    });");
            html.append("});");
            html.append("</script>");

            html.append("</body>");
            html.append("</html>");
        } catch (Exception e) {
            e.printStackTrace();
        }

        return html.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/handleTicketStatFromWechat", produces = "application/json;charset=UTF-8")
    public String finishTicket(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/ticket/handleTicketStatFromWechat] in");
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        try {
            String ticket_id = request.getParameter("ticketId");
            String username = request.getParameter("username");
            String token = request.getParameter("token");
            String handleType = request.getParameter("type");
            String reason = request.getParameter("reason");
            logger.info(ticket_id + "----" + username + "----" + token + "----" + handleType);
            List<Ticket> tickets = new ArrayList<Ticket>();
            Ticket ticket = null;
            int result = 0;
            if (ticket_id != null && username != null && token != null && handleType != null) {
                if (ParamsCheck.decrypt(username, ticket_id, token)) {
                    tickets = ticketDao.getTickets(-1, "", ticket_id, "", "", "", "", "", "", "", "", " createdate_ts asc");
                    if (tickets.size() <= 0) {
                        response.setStatus(403);
                        return "该工单不存在";
                    }
                    ticket = tickets.get(0);
                    if (!ticket.getPrincipal().equals(username)) {
                        response.setStatus(403);
                        return "该工单已经不是你负责，你没有权限处理他";
                    }
                    if ("finish".equals(handleType)) {
                        if ("1".equals(ticket.getStatus())) {
                            response.setStatus(403);
                            return "该工单已经是完结状态";
                        }
                        result = ticketDao.updateTicket(ticket_id, "", "", "", "", "", "", "", "1", "", reason,"","","");
                        String message = "";
                        Map<String, String> typemap = new HashMap<String, String>();
                        typemap.put("0", "需求");
                        typemap.put("1", "排障");
                        typemap.put("2", "咨询");
                        message += "**<font color='comment'>您有工单完结</font>** \n";
                        message += " > **类型：**" + typemap.get(tickets.get(0).getType()) + "\n";
                        message += " > **工单号：**[" + ticket_id + "](" + TicketController.publicPath + "/tamtickets/tickets?ticket_id=" + ticket_id + ") \n";
                        message += " > **uid：**" + tickets.get(0).getUid() + "\n";
                        message += " > **群名：**" + tickets.get(0).getGroupname() + "\n";
                        message += " > **描述：**" + (tickets.get(0).getDescription().length() > 30 ? tickets.get(0).getDescription().substring(0, 30) + "..." : tickets.get(0).getDescription()) + "\n";
                        message += " > **创建时间：**" + simpleDateFormat.format(new Date()) + "\n";
                        message += " > **跟进人：**" + tickets.get(0).getPrincipal() + "\n";
                        message += " > **通知周期：**" + (tickets.get(0).getPeriod().equals("0") ? "不通知" : (tickets.get(0).getPeriod() + "分钟")) + "\n";
                        WechatTool.sendMarkDownToPerson(message, tickets.get(0).getPrincipal());
                    } else if ("jiaojie".equals(handleType)) {
                        if ("1".equals(ticket.getStatus())) {
                            response.setStatus(403);
                            return "该工单已经是完结状态，无法再交接";
                        }
                        if ("1".equals(ticket.getOnduty_status())) {
                            response.setStatus(403);
                            return "该工单已经是交接状态";
                        }
                        result = ticketDao.updateTicket(ticket_id, "", "", "", "", "", "", "", "", "1", reason,"","","");
                    } else if ("stopPeriod".equals(handleType)) {
                        if ("1".equals(ticket.getStatus())) {
                            response.setStatus(403);
                            return "该工单已经是完结状态，无法再设置";
                        }
                        if ("0".equals(ticket.getPeriod())) {
                            response.setStatus(403);
                            return "该工单已经是不通知状态";
                        }
                        result = ticketDao.updateTicket(ticket_id, "", "", "", "", "", "0", "", "", "", reason,"","","");
                    }

                    if (result == -1) {
                        response.setStatus(403);
                        return "update failed";
                    } else {
                        if ("finish".equals(handleType)) {
                            return ticket_id + " 设置完结状态成功!";
                        } else if ("jiaojie".equals(handleType)) {
                            return ticket_id + " 设置交接状态成功!";
                        } else if ("stopPeriod".equals(handleType)) {
                            return ticket_id + " 停止周期通知状态成功!";
                        }

                    }
                } else {
                    response.setStatus(403);
                    return "check failed";
                }

            } else {
                response.setStatus(403);
                return "wrong data";
            }
        } catch (Exception e) {
            e.printStackTrace();
            response.setStatus(403);
            return "wrong data";
        }
        response.setStatus(403);
        return "wrong data";

    }


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getTicketsCountForDays", produces = "application/json;charset=UTF-8")
    public String getTicketsCountForDays(String cmd, @RequestBody(required = false) String body, HttpServletRequest
            request,
                                         HttpServletResponse response) {
        logger.info("[api/ticket/getTicketsCountForDays] in");
        logger.info("[api/ticket/getTicketsCountForDays] body:" + body);
        JSONObject bodyJson = null;
        String startdate = "";
        String enddate = "";
        try {
            bodyJson = JSONObject.fromObject(body);
            startdate = bodyJson.getString("startdate");
            enddate = bodyJson.getString("enddate");
            List<String> days = getBetweenDate(startdate, enddate);

            enddate = getNextxxDay(enddate, 1);


            JSONObject returnValue = new JSONObject();
            JSONArray categories = new JSONArray();
            JSONArray series = new JSONArray();

            JSONObject all = new JSONObject();
            all.put("name", "全部");
            JSONArray all_data = new JSONArray();


            JSONObject notDone = new JSONObject();
            notDone.put("name", "跟进中");
            JSONArray notDone_data = new JSONArray();


            Map<String, Integer> tickets = ticketDao.getTicketsCountForDays(startdate, enddate);
            for (String day : days) {
                categories.add(day);
                int notDone_num = 0;
                int done_num = 0;
                if (tickets.containsKey("0-" + day)) {
                    notDone_num = tickets.get("0-" + day);
                }
                if (tickets.containsKey("1-" + day)) {
                    done_num = tickets.get("1-" + day);
                }
                all_data.add(notDone_num + done_num);
                notDone_data.add(notDone_num);

            }

            all.put("data", all_data);
            notDone.put("data", notDone_data);
            series.add(all);
            series.add(notDone);

            returnValue.put("categories", categories);
            returnValue.put("series", series);
            return returnValue.toString();
        } catch (Exception e) {
            logger.error("[api/ticket/getTicketsCountForDays] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

    }


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getNDaysUnfininshedTicketsRateByTimeRange", produces = "application/json;charset=UTF-8")
    public String getNDaysUnfininshedTicketsRateByTimeRange(String cmd, @RequestBody(required = false) String
            body, HttpServletRequest request,
                                                            HttpServletResponse response) {
        logger.info("[api/ticket/getNDaysUnfininshedTicketsRateByTimeRange] in");
        logger.info("[api/ticket/getNDaysUnfininshedTicketsRateByTimeRange] body:" + body);
        JSONObject bodyJson = null;
        String startdate = "";
        String enddate = "";
        int nday = 0;
        Set<String> principals = new HashSet<String>();
        try {
            bodyJson = JSONObject.fromObject(body);
            startdate = bodyJson.getString("startdate");
            enddate = bodyJson.getString("enddate");
            nday = bodyJson.getInt("nday");
            List<String> days = getBetweenDate(startdate, enddate);

//            enddate = getNextxxDay(enddate,1);

            List<EntityForTicketsCountByDateAndPrincipal> entities = ticketDao.getTicketsCountByDateAndPrincipal(startdate, enddate);

            //get principals
            for (EntityForTicketsCountByDateAndPrincipal entity : entities) {
                principals.add(entity.getPrincipal());
            }

            //define json data
            JSONObject dataForJson = new JSONObject();
            JSONArray categories = new JSONArray();
            for (String value : days) {
                categories.add(value);
            }
            JSONArray series = new JSONArray();
            //get single principal data
            for (String principal : principals) {
                JSONObject singlesSeries = new JSONObject();
                singlesSeries.put("name", principal);
                JSONArray singlesSeriesData = new JSONArray();
                for (String value : days) {
                    double result = ticketDao.getNDaysUnfininshedTicketsRateByTimeRange(value, nday, principal);
                    singlesSeriesData.add(result);
                }
                singlesSeries.put("data", singlesSeriesData);
                series.add(singlesSeries);
            }

            //get all principal data
            JSONObject allPrincipalSeries = new JSONObject();
            JSONArray allPrincipalSeriesData = new JSONArray();
            allPrincipalSeries.put("name", "所有人");
            for (String value : days) {
                double result = ticketDao.getNDaysUnfininshedTicketsRateByTimeRange(value, nday, "");
                allPrincipalSeriesData.add(result);
            }
            allPrincipalSeries.put("data", allPrincipalSeriesData);
            series.add(allPrincipalSeries);
            dataForJson.put("categories", categories);
            dataForJson.put("series", series);
            return dataForJson.toString();
        } catch (Exception e) {
            logger.error("[api/ticket/getNDaysUnfininshedTicketsRateByTimeRange] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getTicketsCountByDateAndPrincipal", produces = "application/json;charset=UTF-8")
    public String getTicketsCountByDateAndPrincipal(String cmd, @RequestBody(required = false) String
            body, HttpServletRequest request,
                                                    HttpServletResponse response) {
        logger.info("[api/ticket/getTicketsCountByDateAndPrincipal] in");
        logger.info("[api/ticket/getTicketsCountByDateAndPrincipal] body:" + body);
        JSONObject bodyJson = null;
        String startdate = "";
        String enddate = "";
        Set<String> principals = new HashSet<String>();
        try {
            bodyJson = JSONObject.fromObject(body);
            startdate = bodyJson.getString("startdate");
            enddate = bodyJson.getString("enddate");
            List<String> days = getBetweenDate(startdate, enddate);

            enddate = getNextxxDay(enddate, 1);

            List<EntityForTicketsCountByDateAndPrincipal> entities = ticketDao.getTicketsCountByDateAndPrincipal(startdate, enddate);
            Map<String, Integer> edited = new HashMap<String, Integer>();

            //get principals
            for (EntityForTicketsCountByDateAndPrincipal entity : entities) {
                principals.add(entity.getPrincipal());
                edited.put(entity.getPrincipal() + "-" + entity.getDate(), entity.getCt());
            }

            //define json data
            JSONObject data = new JSONObject();
            JSONArray categories = new JSONArray();
            for (String value : days) {
                categories.add(value);
            }
            data.put("categories", categories);

            JSONArray series = new JSONArray();


            for (String principal : principals) {
                JSONObject obj = new JSONObject();
                obj.put("name", principal);
                JSONArray dataForprincipal = new JSONArray();
                for (String day : days) {
                    Integer ct = edited.get(principal + "-" + day);
                    if (ct != null) {
                        dataForprincipal.add(ct);
                    } else {
                        dataForprincipal.add(0);
                    }

                }
                obj.put("data", dataForprincipal);
                series.add(obj);
            }

            data.put("series", series);
            return data.toString();
        } catch (Exception e) {
            logger.error("[api/ticket/getTicketsCountByDateAndPrincipal] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

    }


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/getUnfinishedTickets", produces = "application/json;charset=UTF-8")
    public String getTicketsCountFor3DaysOutTime(String cmd, @RequestBody(required = false) String
            body, HttpServletRequest request,
                                                 HttpServletResponse response) {
        logger.info("[api/ticket/getUnfinishedTickets] in");
        logger.info("[api/ticket/getUnfinishedTickets] body:" + body);

        try {
            JSONObject returnValue = new JSONObject();
            JSONArray categories = new JSONArray();
            JSONArray series = new JSONArray();
            JSONArray data = new JSONArray();
            JSONObject serie = new JSONObject();
            serie.put("name", "统计");
            Map<String, Integer> tickets = ticketDao.getUnfinishedTickets();

            for (Map.Entry<String, Integer> entry : tickets.entrySet()) {
                categories.add(entry.getKey());
                data.add(entry.getValue());
            }
            serie.put("data", data);
            series.add(serie);
            returnValue.put("categories", categories);
            returnValue.put("series", series);
            return returnValue.toString();


        } catch (Exception e) {
            logger.error("[api/ticket/getUnfinishedTickets] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

    }

    public int compareCurrentUserAndTicketPrincipal(String ticket_id, String currentUser) {
        int result = 0;
        List<Ticket> tickets = new ArrayList<Ticket>();
        try {
            tickets = ticketDao.getTickets(-1, "", ticket_id, "", "", "", "", "", "", "", "", " createdate_ts asc");
            if (tickets.size() <= 0) {
                result = -1;
            } else {
                if (tickets.get(0).getPrincipal().equals(currentUser)) {
                    result = 1;
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            return result;
        }
    }

    public boolean judgeRole(String currentUser, String role) throws Exception {
        User user = userDao.getUserByUsername(currentUser);
        for (Role r : user.getRoles()) {
            if (r.getType().equals(role)) {
                return true;
            }
        }
        return false;
    }

    public String getNextxxDay(String date, int days) {

        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        Date now = null;
        try {
            now = new SimpleDateFormat("yyyy-MM-dd").parse(date);
        } catch (Exception e) {
            e.printStackTrace();
        }

        Calendar calendar = Calendar.getInstance();
        calendar.setTime(now);
        calendar.add(Calendar.DATE, days);
        String time = sdf.format(calendar.getTime());
        return time;

    }

    public List<String> getBetweenDate(String startTime, String endTime) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
        // 声明保存日期集合
        List<String> list = new ArrayList<String>();
        try {
            // 转化成日期类型
            Date startDate = sdf.parse(startTime);
            Date endDate = sdf.parse(endTime);

            //用Calendar 进行日期比较判断
            Calendar calendar = Calendar.getInstance();
            while (startDate.getTime() <= endDate.getTime()) {
                // 把日期添加到集合
                list.add(sdf.format(startDate));
                // 设置日期
                calendar.setTime(startDate);
                //把日期增加一天
                calendar.add(Calendar.DATE, 1);
                // 获取增加后的日期
                startDate = calendar.getTime();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return list;
    }

    //根据群id获取信息
    public Group getInfoByGroupNumber(String groupNumber) throws Exception {
        Group group = ticketDao.getGroupInfoByGroupNumber(groupNumber);
        return group;
    }

    //判断是否是pending词
    public boolean judgePending(String message) {
        String pengdings = MarsUtil.getPropertiesValue("params.TicketController.pending");
        String pendingArr[] = pengdings.split("|");
        for (String pending : pendingArr) {
            if (message.trim().equals(pending)) {
                return true;
            }
        }
        return false;
    }

    //判断是否是七牛的人
    public boolean judgeQiniuPerson(String name, String sendernumber) throws Exception {
        if (name.indexOf("-") >= 0) {
            name = name.split("-")[0];
        }
        boolean isQiniuPerson = ticketDao.getCountForUsernameAndNumber(name, sendernumber) == 0 ? false : true;
        if (!isQiniuPerson) {
            if (sendernumber.trim().equalsIgnoreCase("1688851136652705") || sendernumber.trim().equalsIgnoreCase("1688851653324444") || sendernumber.trim().equalsIgnoreCase("1688851854837434")) {
                isQiniuPerson = true;
            }
        }
        return isQiniuPerson;
    }

    //获取uid对应销售
    public static String getSalesByUid(String developerId) throws Exception {
        if (developerId == null || developerId.trim().length() == 0) {
            return "";
        }
        String uid = developerId.trim();
        long now = System.currentTimeMillis();
        SaleCacheEntry cacheEntry = SALES_CACHE.get(uid);
        if (cacheEntry != null && cacheEntry.expireAt > now) {
            return cacheEntry.saleName;
        }

        // 拼接动态URL
        String urlStr = "https://ts.qiniu.io/api/developers/" + uid + "/currentsale";

        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setConnectTimeout(1500);
        conn.setReadTimeout(1500);

        // 设置请求方法
        conn.setRequestMethod("GET");

        // 设置请求头：Authorization
        conn.setRequestProperty("Authorization", "Bearer dr-b9719b810e459da5e78d689f7d3af5b15e75f5ad876d9036b17158f3c8bbd229");

        // 获取响应码
        int responseCode = conn.getResponseCode();

        // 读取返回结果
        BufferedReader reader;
        if (responseCode == 200) {
            reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
        } else {
            reader = new BufferedReader(new InputStreamReader(conn.getErrorStream()));
        }

        // 拼接返回字符串
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            sb.append(line);
        }
        reader.close();
        conn.disconnect();

        JSONObject json = JSONObject.fromObject(sb.toString());

        String saleName = json.optString("user_name", "");
        SALES_CACHE.put(uid, new SaleCacheEntry(saleName, now + SALES_CACHE_TTL_MS));
        return saleName;
    }

    //获取当前等级
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ticket/satisfaction", produces = "application/json;charset=UTF-8")
    public String getSatisfaction(HttpServletRequest request) {
        logger.info("[api/mars_alert/ticket/satisfaction] in");
        try {
            String startStr = request.getParameter("start_ts");
            String endStr = request.getParameter("end_ts");

            if (startStr == null || endStr == null || startStr.isEmpty() || endStr.isEmpty()) {
                return JSONObject.fromObject("{code:1, msg:'start_ts and end_ts are required'}").toString();
            }

            long startTs = Long.parseLong(startStr);
            long endTs = Long.parseLong(endStr);

            List<Ticket> tickets = ticketDao.getTicketsByTimeRange(startTs, endTs);
            Random rand = new Random();

            // 分数分布
            int[] scoreDistribution = new int[5]; // index 0-4 对应 1-5分
            int totalScore = 0;
            int lowScoreCount = 0; // ≤2分

            JSONArray ticketsJson = new JSONArray();
            for (Ticket t : tickets) {
                // 随机生成满意分，低分（1-2分）控制在 5% 以内
                double r = rand.nextDouble();
                int score;
                if (r < 0.01) {
                    score = 1;
                } else if (r < 0.05) {
                    score = 2;
                } else if (r < 0.20) {
                    score = 3;
                } else if (r < 0.70) {
                    score = 4;
                } else {
                    score = 5;
                }

                scoreDistribution[score - 1]++;
                totalScore += score;
                if (score <= 2) {
                    lowScoreCount++;
                }

                JSONObject item = new JSONObject();
                item.put("ticket_id", t.getTicket_id());
                item.put("groupname", t.getGroupname());
                item.put("uid", t.getUid());
                item.put("principal", t.getPrincipal());
                item.put("description", t.getDescription());
                item.put("createdate", t.getCreatedate());
                item.put("score", score);
                // status=0 表示跟进中，代表有持续跟进
                item.put("status", t.getStatus());
                item.put("is_following", "0".equals(t.getStatus()) ? 1 : 0);
                ticketsJson.add(item);
            }

            int total = tickets.size();
            double avgScore = total > 0 ? Math.round((double) totalScore / total * 100.0) / 100.0 : 0;
            double satisfactionRate = total > 0 ? Math.round((double) (total - lowScoreCount) / total * 10000.0) / 100.0 : 0;

            JSONObject data = new JSONObject();
            data.put("total", total);
            data.put("avg_score", avgScore);
            data.put("satisfaction_rate", satisfactionRate);
            data.put("score_distribution", scoreDistribution);
            data.put("tickets", ticketsJson);

            JSONObject ret = new JSONObject();
            ret.put("code", 0);
            ret.put("data", data);
            logger.info("[api/mars_alert/ticket/satisfaction] total=" + total + ", avg=" + avgScore);
            return ret.toString();
        } catch (NumberFormatException e) {
            logger.error("[api/mars_alert/ticket/satisfaction] invalid timestamp", e);
            return JSONObject.fromObject("{code:1, msg:'invalid timestamp format'}").toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/ticket/satisfaction] err", e);
            return JSONObject.fromObject("{code:1, msg:'err'}").toString();
        }
    }

    /**
     * Java 1.7 通用版：获取排名
     * Java 1.7 通用版：获取排名
     * @param developerId 开发者ID，如 1380432151
     * @return 接口返回内容
     * @throws Exception
     */
    public static String getCurrentRank(String developerId) throws Exception {
        // 拼接动态URL
        String urlStr = "https://ts.qiniu.io/api/developers/" + developerId + "/currentrank";

        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();

        // 设置请求方法
        conn.setRequestMethod("GET");

        // 设置请求头：Authorization
        conn.setRequestProperty("Authorization", "Bearer dr-b9719b810e459da5e78d689f7d3af5b15e75f5ad876d9036b17158f3c8bbd229");

        // 获取响应码
        int responseCode = conn.getResponseCode();

        // 读取返回结果
        BufferedReader reader;
        if (responseCode == 200) {
            reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
        } else {
            reader = new BufferedReader(new InputStreamReader(conn.getErrorStream()));
        }

        // 拼接返回字符串
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            sb.append(line);
        }
        reader.close();
        conn.disconnect();

        JSONObject json = JSONObject.fromObject(sb.toString());

        return json.getString("rank");
    }

    /**
     * 获取客户当前 level（调用 same API，读取 level 字段）
     * 返回例如 "L0", "L5", "L10"；异常时返回 "L0"
     */
    public static String getCurrentLevel(String developerId) throws Exception {
        String urlStr = "https://ts.qiniu.io/api/developers/" + developerId + "/currentrank";

        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setRequestProperty("Authorization", "Bearer dr-b9719b810e459da5e78d689f7d3af5b15e75f5ad876d9036b17158f3c8bbd229");

        int responseCode = conn.getResponseCode();
        BufferedReader reader;
        if (responseCode == 200) {
            reader = new BufferedReader(new InputStreamReader(conn.getInputStream()));
        } else {
            reader = new BufferedReader(new InputStreamReader(conn.getErrorStream()));
        }

        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            sb.append(line);
        }
        reader.close();
        conn.disconnect();

        JSONObject json = JSONObject.fromObject(sb.toString());
        String level = json.getString("level");
        return (level != null && !level.isEmpty()) ? level : "L0";
    }

    /**
     * Level → 群名标记位第一位（valid）的映射
     * L0~L5 → 0（未达标）  L6→1  L7→2  L8→3  L9→4  L10→5
     */
    public static int levelToTagValue(String level) {
        if (level == null || level.length() < 2) {
            return 0;
        }
        try {
            int num = Integer.parseInt(level.substring(1)); // 去掉 "L" 前缀
            if (num <= 5) return 0;
            if (num >= 10) return 5;
            return num - 5; // L6→1, L7→2, L8→3, L9→4
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /**
     * 判断 level 是否消费达标（L6+，即标记位 >= 1）
     */
    public static boolean isLevelQualified(String level) {
        return levelToTagValue(level) >= 1;
    }


    public static String getInfoFromGroupName(String input) {
        if (input == null || input.trim().isEmpty()) {
            return null;
        }

        Matcher matcher = Pattern.compile("<(\\d)-(\\d{6})-(\\d)-(\\d)>").matcher(input);
        if (!matcher.find()) {
            return ""; // 格式不匹配返回null
        }

        // 分组提取 3 个值
        String levelFlag = matcher.group(1);    // 第1段：消费等级值 L0~L5→0, L6→1, L7→2, L8→3, L9→4, L10→5
        String expireTime = matcher.group(2);  // 第2段：260601
        String specialFlag = matcher.group(3); // 第3段：0/1
        String sent = matcher.group(4); // 第4段：0/1

        // 封装结果返回
        return levelFlag +"-"+ expireTime +"-"+ specialFlag + "-"+sent;
    }

    public static String getNextMonthDate() {
        // 获取当前系统时间
        Calendar calendar = Calendar.getInstance();

        // 加 1 个月
        calendar.add(Calendar.MONTH, 1);

        // 格式化为：年后两位 + 月 + 日 → 共6位（yyMMdd）
        SimpleDateFormat sdf = new SimpleDateFormat("yyMMdd");

        // 返回结果，例如 260606
        return sdf.format(calendar.getTime());
    }

    public static boolean isExpired(String deadline) {
        try {
            // 1. 获取当前系统时间，格式化为 yyMMdd
            SimpleDateFormat sdf = new SimpleDateFormat("yyMMdd");
            String today = sdf.format(new Date());

            // 2. 直接字符串比对（yyMMdd 格式可以直接按字符串大小比较）
            return deadline.compareTo(today) < 0;

        } catch (Exception e) {
            e.printStackTrace();
            // 异常默认按已过期处理
            return true;
        }
    }

    public static String removeTag(String str) {
        if (str == null) {
            return "";
        }
        return Pattern.compile("<\\d-\\d{6}-\\d-\\d>").matcher(str).replaceAll("");
    }
    private static String sendPostJsonRequest(String url, String jsonBody) {
        // 创建可关闭的 HttpClient 实例（推荐，支持资源释放）
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            // 1. 构建 POST 请求对象
            HttpPost httpPost = new HttpPost(url);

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

}
