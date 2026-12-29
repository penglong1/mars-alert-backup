package com.mars.ticket.schedule;

import com.aliyuncs.dyvmsapi.model.v20170525.SingleCallByTtsResponse;
import com.mars.dutyandholiday.DutyRobot;
import com.mars.ticket.controller.TicketController;
import com.mars.ticket.dao.GroupMessageDao;
import com.mars.ticket.dao.TicketDao;
import com.mars.ticket.entity.*;
import com.mars.ticket.others.LabelGet;
import com.mars.ticket.service.TimeOutService;
import com.mars.tools.ParamsCheck;
import com.mars.tools.VmsTool;
import com.mars.tools.WechatTool;
import com.mars.util.MarsUtil;
import com.mars.util.WorkFlow;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.commons.lang.StringUtils;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.joda.time.DateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Component
public class ScheduledTasks {

    @Autowired
    TicketDao ticketDao;

    @Autowired
    private GroupMessageDao groupMessageDao;

    @Autowired
    private TimeOutService timeOutService;

    @Autowired
    private  WorkFlow workFlow;

    private Logger logger = LoggerFactory.getLogger(ScheduledTasks.class);

    //2分钟一次的扫描
    //@Scheduled(fixedRate = 120000)
    public void scan_5min() {
        logger.info("scan_5min in");
        Map<String, String> typemap = new HashMap<String, String>();
        typemap.put("0", "需求");
        typemap.put("1", "排障");
        typemap.put("2", "咨询");
        List<Ticket> tickets = new ArrayList<Ticket>();
        Set<String> principals = new HashSet<String>();
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd");
        try {
            tickets = ticketDao.getOutPeriodTickets();
            for (Ticket ticket : tickets) {
                String urlToWechat = TicketController.publicPath + "api/mars_alert/ticket/handleTicketStatFromWechat?username=" + ticket.getPrincipal() + "&ticketId=" + ticket.getTicket_id() + "&token=" + ParamsCheck.encrypt(ticket.getPrincipal(), ticket.getTicket_id());
                String message = "**<font color='info'>工单定时提醒</font>** \n";
                message += " > **类型：**" + typemap.get(ticket.getType()) + "\n";
                message += " > **工单号：**[" + ticket.getTicket_id() + "](" + TicketController.publicPath + "tamtickets/tickets?ticket_id=" + ticket.getTicket_id() + ") \n";
                message += " > **uid：**" + ticket.getUid() + "\n";
                message += " > **群名：**" + ticket.getGroupname() + "\n";
                message += " > **描述：**" + (ticket.getDescription().length() > 30 ? ticket.getDescription().substring(0, 30) + "..." : ticket.getDescription()) + "\n";
                message += " > **创建时间：**" + ticket.getCreatedate() + "\n";
                message += " > **跟进人：**" + ticket.getPrincipal() + "\n";
                message += " > **通知周期：**" + ticket.getPeriod() + "分钟" + "\n";
                message += " > **操作：** [⏰关闭周期通知](" + urlToWechat + "&type=stopPeriod)";
                WechatTool.sendMarkDownToPerson(message, ticket.getPrincipal());
                ticketDao.updateTicket(ticket.getTicket_id(), "", "", "", "", "", ticket.getPeriod(), "", "", "", "","","","");
            }
        } catch (Exception e) {
            logger.error("scan_5min err:" + e.getMessage());
        }
        logger.info("scan_5min end");
    }


    //更新工单需求分类
    //@Async
    //@Scheduled(cron = "0 07 16 * * 1-5")
    //@Scheduled(cron = "0/60 * * * * *")
    public void update_requirements_classification() {
        logger.info("update_requirements_classification in");
        List<Ticket> tickets = new ArrayList<Ticket>();
        try {
            tickets = ticketDao.getAllTickets();
            System.out.println(tickets.size());
            for(Ticket ticket : tickets){
                if(ticket.getType().equalsIgnoreCase("0")){
                    logger.info("update_requirements_classification_value:" + ticket.getDescription());
                    logger.info("update_requirements_classification_value:" + ticket.getProduct());
                    String requirements_classification = LabelGet.getGptResponse(ticket.getDescription(),ticket.getProduct(),"4");
                    logger.info("update_requirements_classification_value:" + requirements_classification);
                    ticketDao.updateTicket(ticket.getTicket_id(), "", "", "", "", "", "", "", "", "", "","",requirements_classification,"");
                }
            }


        } catch (Exception e) {
            logger.error("update_requirements_classification err:" + e.getMessage());
        }
        logger.info("update_requirements_classification end");
    }


    //工作日09点的历史未完成工单
    @Async
    @Scheduled(cron = "0 0 9 * * 1-5")
    //@Scheduled(cron = "0/60 * * * * *")
    public void scan_weekday_09() {
        logger.info("scan_weekday_09 in");
        List<Ticket> tickets = new ArrayList<Ticket>();
        Set<String> principals = new HashSet<String>();
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd");
        String today = simpleDateFormat.format(new Date());
        try {
            tickets = ticketDao.getTickets(-1, "","", "", "", "", "", "", "", "0", "", "principal,createdate_ts asc");
            String current_principal = "";
            String message = "**<font color='warning'>" + today + "历史未完成工单</font>** \n";
            int count = 0;
            for (Ticket ticket : tickets) {
                String urlToWechat = TicketController.publicPath + "api/mars_alert/ticket/handleTicketStatFromWechat?username=" + ticket.getPrincipal() + "&ticketId=" + ticket.getTicket_id() + "&token=" + ParamsCheck.encrypt(ticket.getPrincipal(), ticket.getTicket_id());
                if ((ticket.getPrincipal().equalsIgnoreCase(current_principal) || "".equalsIgnoreCase(current_principal)) && count < 4) {
                    count++;
                    message += "  >  <font color='info'>" + count + ".</font>";
                    message += " **工单号：**[" + ticket.getTicket_id() + "](" + TicketController.publicPath + "tamtickets/tickets?ticket_id=" + ticket.getTicket_id() + ") ";
                    message += " **创建时间：**" + ticket.getCreatedate();
                    message += " **群名：**" + ticket.getGroupname();
                    message += " [点击此处完结工单](" + urlToWechat + "&type=finish)\n";
                    current_principal = ticket.getPrincipal();
                } else {
                    //把上个人的message发送掉
                    WechatTool.sendMarkDownToPerson(message, current_principal);
                    count = 1;
                    message = "**<font color='warning'>" + today + "历史未完成工单</font>** \n";
                    message += "  >  <font color='info'>" + count + ".</font>";
                    message += " **工单号：**[" + ticket.getTicket_id() + "](" + TicketController.publicPath + "tamtickets/tickets?ticket_id=" + ticket.getTicket_id() + ")";
                    message += " **创建时间：**" + ticket.getCreatedate();
                    message += " **群名：**" + ticket.getGroupname();
                    message += " [点击此处完结工单](" + urlToWechat + "&type=finish)\n";
                    current_principal = ticket.getPrincipal();
                }
            }
            if (!"".equalsIgnoreCase(current_principal)) {
                WechatTool.sendMarkDownToPerson(message, current_principal);
            }

        } catch (Exception e) {
            logger.error("scan_weekday_09 err:" + e.getMessage());
        }
        logger.info("scan_weekday_09 end");
    }


    //工作日18点的值班交接
    @Async
    @Scheduled(cron = "0 0 18 * * 1-5")
    public void scan_weekday_18() {
        jiaojie(true, "scan_weekday_18");
    }

    //周六9点的值班交接
    @Async
    @Scheduled(cron = "0 0 9 * * 6")  //cron接受cron表达式，根据cron表达式确定定时规则
    public void scan_Sat_09() {
        jiaojie(false, "scan_Sat_09");
    }

    //周六16点的值班交接
    @Async
    @Scheduled(cron = "0 0 16 * * 6")  //cron接受cron表达式，根据cron表达式确定定时规则
    public void scan_Sat_16() {
        jiaojie(true, "scan_Sat_16");
    }

    //周日9点的值班交接
    @Async
    @Scheduled(cron = "0 0 9 * * 7")  //cron接受cron表达式，根据cron表达式确定定时规则
    public void scan_Sun_09() {
        jiaojie(true, "scan_Sun_09");
    }

//    //周一早上9点的3日未完成率折线图
//    @Scheduled(cron = "0 0 9 * * 1")  //cron接受cron表达式，根据cron表达式确定定时规则
//    public void send3DaysUnfinishedRatePic_Mon_09() {
//        TimeSeriesCollection dataset = new TimeSeriesCollection();
//        TimeSeries series = new TimeSeries("曲线图");
//        String startdate = "";
//        String enddate = "";
//        int nday = 0;
//        Set<String> principals = new HashSet<String>();
//        try {
//            startdate = getLastMonthDate().split("@")[0];
//            enddate = getLastMonthDate().split("@")[1];
//            nday = 3;
//            List<String> days = getBetweenDate(startdate, enddate);
//            //get all principal data
//            for (String value : days) {
//                double result = ticketDao.getNDaysUnfininshedTicketsRateByTimeRange(value, nday, "");
//                series.add(new Day(Integer.parseInt(value.split("-")[2]), Integer.parseInt(value.split("-")[1]), Integer.parseInt(value.split("-")[0])), result);
//            }
//
//        } catch (Exception e) {
//            logger.error("[send3DaysUnfinishedRatePic_Mon_09] err");
//            e.printStackTrace();
//        }
//        dataset.addSeries(series);
//
//        JFreeChart chart = ChartFactory.createTimeSeriesChart("近一个月工单3天未完成率曲线图", "日期", "未完结率", dataset);
//
//        try {
//            ChartUtils.saveChartAsPNG(new File("./3DaysUnfinishedRatePic_Mon_09.jpg"), chart, 500, 300);
//            WechatTool.sendWechatPictureToGroupByBase64("./3DaysUnfinishedRatePic_Mon_09.jpg", "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=36a15249-0a32-4b6d-b34f-ebfcba7bec4d", true);
//        } catch (Exception e) {
//            e.printStackTrace();
//        }
//
//
//    }

    //周一早上统计上周工单汇总情况
    //@Scheduled(cron = "0 0 9 * * 1")

    @Async
    @Scheduled(cron = "0 0 9 * * 1")
    public void lastWeekTickets() {
        logger.info("getLastWeekTicketSituation in");
        String message = "**<font color='warning'>近一周工单详情汇总</font>** \n";
        try {
            List<String> situatons = ticketDao.getLastWeekTicketSituation();
            logger.info("situtions arr" + situatons.toString());
            for (String situaton : situatons) {
                if (!"".equalsIgnoreCase(situaton)) {
                    String[] situatonArr = situaton.split("@");

                    message += (" > **姓名：**" + situatonArr[0] + " **总数量：**" + situatonArr[1] + " **已完结：**" + situatonArr[2] + "\n");
                }
            }
            WechatTool.sendMarkdownMessageToGroup(message, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=36a15249-0a32-4b6d-b34f-ebfcba7bec4d");
        } catch (Exception e) {
            e.printStackTrace();
        }
        logger.info("getLastWeekTicketSituation out");


    }

    //每日自动关单
    @Async
    //@Scheduled(cron = "0 0 2 * * *")
    //@Scheduled(fixedRate = 300000)
    public void autoCloseTickets() {
        logger.info("autoCloseTickets in");
        try{
            //拉取所有未关闭的tickets
            List<Ticket> allOpenTickets = ticketDao.getAllOpenTickets();
            Map<String,List<Ticket>> map = new HashMap<>();
            for(Ticket ticket : allOpenTickets){
               if(map.keySet().contains(ticket.getGroupname())){
                   List<Ticket> ticketsWithSameGroupTime = map.get(ticket.getGroupname());
                   ticketsWithSameGroupTime.add(ticket);
                   map.put(ticket.getGroupname(),ticketsWithSameGroupTime);
               }else{
                   List<Ticket> ticketsWithoutGroupTime = new ArrayList<>();
                   ticketsWithoutGroupTime.add(ticket);
                   map.put(ticket.getGroupname(),ticketsWithoutGroupTime);
               }
            }

            for(Map.Entry<String,List<Ticket>> entry : map.entrySet()){
                List<Ticket> tickets = entry.getValue();
                //获取工单最早的创建时间
                List<String> times = new ArrayList<>();
                for(Ticket ticket : tickets){
                    times.add(ticket.getCreatedate());
                }
                String earliestTime = getEarliestTime(times);
                List<QiniuMessage> messages = ticketDao.getMessageByGroupNameFromXDay(entry.getKey(),earliestTime.split(" ")[0] + " 00:00:00");
                JSONObject workflow = new JSONObject();
                workflow.put("tickets", tickets);
                workflow.put("thisGroupMessages", messages);
                workFlow.callDifyWorkflow(MarsUtil.getPropertiesValue("params.workflow.autoCloseTickets.id"),MarsUtil.getPropertiesValue("params.workflow.autoCloseTickets.sk"),workflow);
            }
        }catch(Exception e){
            e.printStackTrace();
        }

        logger.info("autoCloseTickets out");
    }

    /**
     * 核心工具方法：获取List中最早的时间字符串
     * @param timeList 存储yyyy-MM-dd HH:mm:ss格式时间的列表
     * @return 最早的时间字符串（保持原格式）；入参无效/格式错误返回null
     */
    public static String getEarliestTime(List<String> timeList) {
        // 1. 入参校验：处理null和空列表（JDK 1.7 支持List.isEmpty()）
        if (timeList == null || timeList.isEmpty()) {
            System.out.println("错误：时间列表为null或为空，无法获取最早时间");
            return null;
        }

        // 2. 定义时间格式器（JDK 1.7 支持SimpleDateFormat，HH=24小时制，严格匹配输入格式）
        // 注意：SimpleDateFormat非线程安全，方法内创建局部实例，避免多线程问题
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        // 用于存储最早的Date对象
        Date earliestDate = null;

        try {
            // 3. 核心逻辑：循环遍历列表，逐一解析并比较（JDK 1.7 不支持Stream，只能手动循环）
            for (String timeStr : timeList) {
                // 过滤null、空字符串、纯空格字符串，避免解析报错
                if (timeStr == null || timeStr.trim().isEmpty()) {
                    continue;
                }

                // 解析当前时间字符串为Date对象（trim()去除前后空格，提升容错性）
                Date currentDate = sdf.parse(timeStr.trim());

                // 4. 比较并更新最早时间
                // 初始化earliestDate，或判断当前时间是否早于已记录的最早时间
                if (earliestDate == null || currentDate.before(earliestDate)) {
                    earliestDate = currentDate;
                }
            }

            // 5. 结果转换：将最早的Date对象转回原格式字符串
            if (earliestDate != null) {
                return sdf.format(earliestDate);
            } else {
                System.out.println("错误：时间列表中无有效可解析的时间字符串");
                return null;
            }

        } catch (ParseException e) {
            // 捕获格式解析异常（JDK 1.7 支持ParseException）
            System.out.println("错误：时间格式解析失败，要求格式为yyyy-MM-dd HH:mm:ss，异常信息：" + e.getMessage());
            return null;
        }
    }



    //每天早上9点更新ai知识
    //@Scheduled(cron = "0 0 9 * * 1")

    @Async
    @Scheduled(cron = "0 0 9 * * *")
    public void updateAIKnowledge() {
        logger.info("updateAIKnowledge in");
        try {
            JSONObject obj = new JSONObject();
            workFlow.callDifyWorkflow(MarsUtil.getPropertiesValue("params.workflow.updateAIKnowledge.id"),MarsUtil.getPropertiesValue("params.workflow.updateAIKnowledge.sk"),obj);
        } catch (Exception e) {
            e.printStackTrace();
        }
        logger.info("updateAIKnowledge out");


    }
    @Async
    //@Scheduled(fixedRate = 300000)
    public void autoCreateTicket(){
        logger.info("autoCreateTicket in");
        try {
            //拉取最近5分钟的客户群groupnumber
            List<String> infos = ticketDao.getRecentMessageInfos();
            JSONArray jsonArray = new JSONArray();
            for(String info : infos){
                String[] infoArr = info.split("@");
                String groupnumber = infoArr[0];
                String uid = infoArr[1];
                //根据groupnumber拉去今天所有的消息
                List<QiniuMessage> messages = ticketDao.getTodayMessageByGroupNumber(groupnumber);
                //根据uid拉取今天所有已经创建的工单
                LocalDate today = LocalDate.now();
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd");
                List<Ticket> tickets = ticketDao.getTickets(-1, "", "", "", "", today.format(formatter)+ " 00:00:00", today.format(formatter)+ " 23:59:59", "", uid, "", "", " createdate_ts asc");
                JSONObject workflow = new JSONObject();
                String  principal= "";
                Tam tam = ticketDao.getTam(uid);
                if(tam.getTam() == null || "".equalsIgnoreCase(tam.getTam())) {
                    principal = "gebo";
                }else{
                    principal = tam.getTam();
                }
                workflow.put("uid", uid);
                workflow.put("principal", principal);
                workflow.put("groupnumber", groupnumber);
                workflow.put("thisGroupTickets", tickets);
                workflow.put("thisGroupMessages", messages);
                workFlow.callDifyWorkflow(MarsUtil.getPropertiesValue("params.workflow.autoCreateTicket.id"),MarsUtil.getPropertiesValue("params.workflow.autoCreateTicket.sk"),workflow);
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
        logger.info("autoCreateTicket out");
    }

    @Async
    @Scheduled(fixedRate = 180000)
    public void groupMessageDetect() {
        String detectMessage = MarsUtil.getPropertiesValue("params.message.detectMessage");
        if (detectMessage != null && "1".equalsIgnoreCase(detectMessage.trim())) {
            try {
                //提醒
                //获取所有上次是客户回复且回复时间超过5分钟的重保客户
                List<Group> vipGroups = ticketDao.getNeedAlertGroups(5, true);
                logger.info("当前待通知vip客户数量：" + vipGroups.size());
                //获取所有上次是客户回复且恢复时间超过15分钟的非重保客户
                List<Group> commonGroups = ticketDao.getNeedAlertGroups(15, false);
                logger.info("当前待通知非vip客户数量：" + vipGroups.size());
                List<Group> mergedList = new ArrayList<>(vipGroups); // 避免直接操作原List
                mergedList.addAll(commonGroups);
                logger.info("当前待通知客户数量：" + mergedList.size());
                //开始提醒
                for (Group group : mergedList) {
                    logger.info("当前待通知的客户是：" + group.toString());
                    if (group.getUid() == null || "0".equalsIgnoreCase(group.getUid().trim()) ||group.getUid().trim().length() != 10|| "".equalsIgnoreCase(group.getUid().trim())) {
                        continue;
                    }
                    if (group.getGroupname().indexOf("内部") >= 0 || group.getGroupname().indexOf("「内」") >= 0 || group.getGroupname().indexOf("【内】") >= 0) {
                        continue;
                    }

                    //解析群名标签，判断消费不达标且过期 → 不通知
                    String groupNameTag = TicketController.getInfoFromGroupName(group.getGroupname());
                    if (groupNameTag != null && !groupNameTag.isEmpty()) {
                        String[] tagParts = groupNameTag.split("-");
                        String valid = tagParts[0];
                        String deadline = tagParts[1];
                        if ("0".equals(valid) && TicketController.isExpired(deadline)) {
                            logger.info("群消费不达标且已过期，跳过超时通知 groupnumber={}, groupname={}, valid={}, deadline={}",
                                    group.getGroupnumber(), group.getGroupname(), valid, deadline);
                            continue;
                        }
                    }

                    // AI 只做辅助判定：明确返回 0 才跳过告警，异常或无法解析时继续超时通知
                    try {
                        List<QiniuMessage> todayMessages = ticketDao.getTodayMessageByGroupNumber(group.getGroupnumber());
                        JSONArray infoArray = new JSONArray();
                        for (QiniuMessage msg : todayMessages) {
                            JSONObject msgObj = new JSONObject();
                            msgObj.put("sender_number", msg.getSender_number());
                            msgObj.put("nick_name", msg.getNick_name());
                            msgObj.put("content", msg.getContent());
                            msgObj.put("send_time", msg.getSend_time());
                            msgObj.put("isinner", msg.getIsinner());
                            infoArray.add(msgObj);
                        }
                        String aiResult = callGroupQuestionCloseAi(infoArray);
                        logger.info("AI判定结果 groupnumber={}, response={}", group.getGroupnumber(), aiResult);
                        Integer closeFlag = parseGroupQuestionCloseAiResult(aiResult);
                        logger.info("AI判定结果 groupnumber={}, result={}", group.getGroupnumber(), closeFlag);
                        if (closeFlag != null && closeFlag.intValue() == 0) {
                            logger.info("AI判定群已有人回复或无需通知，跳过超时告警 groupnumber={}", group.getGroupnumber());
                            continue;
                        }
                    } catch (Exception e) {
                        logger.warn("调用AI判定失败，继续超时告警 groupnumber={}", group.getGroupnumber(), e);
                    }

                    String message = "";
                    if (group.getVip()) {
                        message = "**<font color='warning'>VIP客户群没人回复！！</font>** \n";
                    } else {
                        message = "**<font color='warning'>客户群没人回复！！</font>** \n";
                    }

                    message += " > **uid：**" + group.getUid() + "\n";
                    message += " > **群名：**" + group.getGroupname() + "\n";
                    message += " > **最近一条消息：** \"" + ((group.getMessage().length() > 10) ? (group.getMessage().substring(0, 9) + "...") : group.getMessage()) + "\"\n";
                    message += " > **历史消费等级：**" + group.getSix_months_ranks() + "\n";
                    message += " > **主负责人**" + " <@" + group.getMainTam() + ">\n";
                    message += " > **备负责人**" + " <@" + group.getBackupTam() + ">\n";
                    Long timeDiffForTimestamp = (System.currentTimeMillis() / 1000) - Long.parseLong(group.getTimestamp());
                    message += " > **超时时间**" + timeDiffForTimestamp / 60 + "分\n";
                    message += "<@13248002440><@18616803359>请尽快捕获处理";
                    long timediff = (System.currentTimeMillis() / 1000) - Long.parseLong(group.lastAlertTimestamp);

                    if (timediff >= 300 && timeDiffForTimestamp <= 2400) {
                        logger.info("当前时间"+LocalDate.now()+"归属"+isWeekend(LocalDate.now())+"|"+isBetween6PMAndMidnight()+ "|" +isBetween9AMAnd6PM()+ "|" + isBetween9AMAndMidnight());
                        if (!isWeekend(LocalDate.now())) { //判断是不是周末
                            if (isBetween9AMAnd6PM()) {//判断是不是工作时间
                                SingleCallByTtsResponse response = null;
                                //打电话给负责人
                                if (timeDiffForTimestamp >= 300 && timeDiffForTimestamp <= 1500) {
                                    if (group.getMainTamPhone().trim() != null && !"".equalsIgnoreCase(group.getMainTamPhone().trim())) {
                                        response = VmsTool.singleCallByTts(group.getGroupname(), group.getMainTamPhone().trim());
                                        logger.info(group.getMainTamPhone().trim() + " 工作日状态A：" + response.getMessage()  + " requestid:" + response.getRequestId());
                                    }

                                } else if (timeDiffForTimestamp > 1500  && timeDiffForTimestamp <= 2000) {
                                    if (group.getBackupTamPhone().trim() != null && !"".equalsIgnoreCase(group.getBackupTamPhone().trim())) {
                                        response = VmsTool.singleCallByTts(group.getGroupname(), group.getBackupTamPhone());
                                        logger.info(group.getMainTamPhone().trim() + " 工作日状态B：" + response.getMessage()  + " requestid:" + response.getRequestId());
                                    }
                                } else if (timeDiffForTimestamp > 2000) {
                                    if (group.getMainTamPhone() != null && !"".equalsIgnoreCase(group.getMainTamPhone().trim())) {
                                        response = VmsTool.singleCallByTts(group.getGroupname(), group.getMainTamPhone().trim());
                                        logger.info(group.getMainTamPhone().trim() + " 工作日状态A：" + response.getMessage() + " requestid:" + response.getRequestId());
                                    }
                                }
                            } else if (isBetween6PMAndMidnight()) {//判断是不是值班时间
                                if (group.getOndutyA() != null && !"".equalsIgnoreCase(group.getOndutyA().trim())) {
                                    SingleCallByTtsResponse response = null;
                                    response = VmsTool.singleCallByTts(group.getGroupname(), group.getOndutyANumber().trim());
                                    logger.info(group.getOndutyANumber().trim() + " 工作日值班状态A：" + response.getMessage()  + " requestid:" + response.getRequestId());
                                }
                                if (group.getOndutyB() != null && !"".equalsIgnoreCase(group.getOndutyB().trim())) {
                                    SingleCallByTtsResponse response = null;
                                    response = VmsTool.singleCallByTts(group.getGroupname(), group.getOndutyBNumber().trim());
                                    logger.info(group.getOndutyBNumber().trim() + " 工作日值班状态B：" + response.getMessage()  + " requestid:" + response.getRequestId());
                                }
                            } else if (!isBetween9AMAnd6PM()&&!isBetween6PMAndMidnight()&&group.getGroupname().indexOf("【重保】")>=0) {
                                SingleCallByTtsResponse response = null;
                                response = VmsTool.singleCallByTts(group.getGroupname(), group.getMainTamPhone().trim());
                                logger.info(group.getOndutyANumber().trim() + " 工作日凌晨状态：" + response.getMessage()  + " requestid:" + response.getRequestId());
                            }
                        } else {
                            if (isBetween9AMAndMidnight()) {
                                if (group.getOndutyA() != null && !"".equalsIgnoreCase(group.getOndutyA().trim())) {
                                    SingleCallByTtsResponse response = null;
                                    response = VmsTool.singleCallByTts(group.getGroupname(), group.getOndutyANumber().trim());
                                    logger.info(group.getOndutyANumber().trim() + " 周末状态A：" + response.getMessage() + " requestid:" + response.getRequestId());
                                }
                                if (group.getOndutyB() != null && !"".equalsIgnoreCase(group.getOndutyB().trim())) {
                                    SingleCallByTtsResponse response = null;
                                    response = VmsTool.singleCallByTts(group.getGroupname(), group.getOndutyBNumber().trim());
                                    logger.info(group.getOndutyBNumber().trim() + " 周末状态B：" + response.getMessage() + " requestid:" + response.getRequestId());
                                }
                            }else if(!isBetween9AMAndMidnight() && group.getGroupname().indexOf("【重保】")>=0){
                                SingleCallByTtsResponse response = null;
                                response = VmsTool.singleCallByTts(group.getGroupname(), group.getMainTamPhone().trim());
                                logger.info(group.getOndutyANumber().trim() + " 休息日凌晨状态：" + response.getMessage()  + " requestid:" + response.getRequestId());
                            }
                        }

                        //保存回复超时记录
                        timeOutService.saveTimeOutRecord(group);

                        //发企业微信到个人
                        if (group.getMainTam() != null && !"".equalsIgnoreCase(group.getMainTam().trim())) {
                            WechatTool.sendMarkDownToPerson(message, group.getMainTam());
                        }
                        if (group.getBackupTam() != null && !"".equalsIgnoreCase(group.getBackupTam().trim())) {
                            WechatTool.sendMarkDownToPerson(message, group.getBackupTam());
                        }
                        //发企业微信
                        WechatTool.sendMarkdownMessageToGroup(message, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=5b2109ff-44ec-44dc-bbac-18dbb25b4190");
                        //更新最后通知时间
                        Group thisGroup = ticketDao.getMessageInfo(group.getGroupnumber());
                        logger.info("thisGroup.getOutalerttimestamp():" + thisGroup.getOutalerttimestamp());
                        ticketDao.insertOrUpdateMessage(group.getGroupnumber(), group.getSenderNumber(), group.getIsInner(), group.getTimestamp(), group.getMessage(), group.getCreatedticket(), Long.toString(System.currentTimeMillis() / 1000), thisGroup.getOutalerttimestamp());

                    }

                }
            } catch (Exception e) {
                logger.error(e.getMessage());
            }
        }
    }


    @Scheduled(cron = "0 */5 * * * ?")
    public void keyWordsAlert() {
        try {
            DateTime now = DateTime.now();
            DateTime fiveMinutesAgo = now.minusMinutes(5);
            List<GroupMessageKeywordsAlertDto> keywordsAlert = groupMessageDao.getKeywordsAlert(fiveMinutesAgo, now);

            for (GroupMessageKeywordsAlertDto item : keywordsAlert) {
                //关键词告警
                String keywordAlert = "";
                if (StringUtils.isNotBlank(item.getKeywords())) {
                    keywordAlert += "**<font color='warning'>【关键词告警】</font>** \n";
                    keywordAlert += " > **关键词：**" + item.getKeywords() + "\n";
                    keywordAlert += " > **触发次数：**" + item.getAlertNumber() + "\n";
                } else {
                    keywordAlert += "**<font color='warning'>【五分钟消息数告警】</font>** \n";
                    keywordAlert += " > **消息数：**" + item.getAlertNumber() + "\n";
                }
                keywordAlert += " > **阈值：**" + item.getFrequency() + "\n";
                logger.info("告警：关键词:{} 触发次数:{} 阈值:{}", item.getKeywords(), item.getAlertNumber(), item.getFrequency());
                try {
                    WechatTool.sendMarkdownMessageToGroup(keywordAlert, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=36a15249-0a32-4b6d-b34f-ebfcba7bec4d");
                } catch (IOException e) {
                    logger.error(e.getMessage());
                }
            }
        } catch (Exception e) {
            logger.error(e.getMessage());
        }
    }


    public void jiaojie(boolean update_onduty_status, String functionName) {
        logger.info(functionName + " in");
        Map<String, String> recordermap = new HashMap<String, String>();
        recordermap.put("1", "13248002440");
        recordermap.put("2", "18616803359");

        List<Ticket> tickets = new ArrayList<Ticket>();
        Set<String> principals = new HashSet<String>();
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd");
        String today = simpleDateFormat.format(new Date());
        try {
            tickets = ticketDao.getTickets(-1, "","", "", "", "", "", "", "", "0", "1", "recorder desc");
            String current_recorder = "";
            String message = "**<font color='warning'>" + today + "交接工单</font>** \n";
            int count = 0;
            for (Ticket ticket : tickets) {
                if ((ticket.getRecorder().equalsIgnoreCase(current_recorder) || "".equalsIgnoreCase(current_recorder)) && count < 10) {
                    count++;
                    message += "  >  <font color='info'>" + count + ".</font>";
                    message += " **工单号：**[" + ticket.getTicket_id() + "](" + TicketController.publicPath + "tamtickets/tickets?ticket_id=" + ticket.getTicket_id() + ")";
                    message += " **创建时间：**" + ticket.getCreatedate();
                    message += " **群名：**" + ticket.getGroupname() + "\n";
                    current_recorder = ticket.getRecorder();
                } else {
                    //把上个人的message发送掉
                    WechatTool.sendMarkDownToPerson(message, recordermap.get(current_recorder));
                    count = 1;
                    message = "**<font color='warning'>" + today + "交接工单</font>** \n";
                    message += "  >  <font color='info'>" + count + ".</font>";
                    message += " **工单号：**[" + ticket.getTicket_id() + "](" + TicketController.publicPath + "tamtickets/tickets?ticket_id=" + ticket.getTicket_id() + ")";
                    message += " **创建时间：**" + ticket.getCreatedate();
                    message += " **群名：**" + ticket.getGroupname() + "\n";
                    current_recorder = ticket.getRecorder();
                }
                if (update_onduty_status) {
                    ticketDao.updateTicket(ticket.getTicket_id(), "", "", "", "", "", "", "", "", "0", "","","","");
                }

            }
            if (!"".equalsIgnoreCase(current_recorder)) {
                WechatTool.sendMarkDownToPerson(message, recordermap.get(current_recorder));
            }

        } catch (Exception e) {
            logger.error(functionName + " err:" + e.getMessage());
        }
        logger.info(functionName + " end");
    }



    String callGroupQuestionCloseAi(JSONArray messages) throws Exception {
        String url = MarsUtil.getPropertiesValue("params.groupQuestionClose.ai.url");
        String sk = MarsUtil.getPropertiesValue("params.groupQuestionClose.ai.sk");
        String model = MarsUtil.getPropertiesValue("params.groupQuestionClose.ai.model");
        String timeoutRaw = MarsUtil.getPropertiesValue("params.groupQuestionClose.ai.timeoutMs");
        int timeoutMs = 8000;
        if (timeoutRaw != null && !timeoutRaw.trim().isEmpty()) {
            timeoutMs = Integer.parseInt(timeoutRaw.trim());
        }
        if (url == null || url.trim().isEmpty() || model == null || model.trim().isEmpty()) {
            logger.warn("群超时告警 AI 配置不完整，忽略判定");
            return null;
        }

        JSONObject requestBody = new JSONObject();
        requestBody.put("model", model.trim());
        JSONArray chatMessages = new JSONArray();
        JSONObject systemMsg = new JSONObject();
        systemMsg.put("role", "system");
        systemMsg.put("content", "你是客服群超时告警的辅助判定。根据当天群消息判断是否还需要超时通知。"
                + "若内部人员已回复最新客户问题、问题已结束或无需通知，只输出 0；"
                + "若最新客户问题仍无人回复、需要超时告警，只输出 1。"
                + "不要输出任何解释、标点或其它字符。");
        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        userMsg.put("content", messages == null ? "[]" : messages.toString());
        chatMessages.add(systemMsg);
        chatMessages.add(userMsg);
        requestBody.put("messages", chatMessages);

        RequestConfig requestConfig = RequestConfig.custom()
                .setConnectTimeout(timeoutMs)
                .setSocketTimeout(timeoutMs)
                .setConnectionRequestTimeout(timeoutMs)
                .build();

        CloseableHttpClient httpClient = null;
        CloseableHttpResponse response = null;
        try {
            httpClient = HttpClients.custom().setDefaultRequestConfig(requestConfig).build();
            HttpPost httpPost = new HttpPost(url.trim());
            httpPost.setHeader("Content-Type", "application/json; charset=UTF-8");
            if (sk != null && !sk.trim().isEmpty()) {
                httpPost.setHeader("Authorization", "Bearer " + sk.trim());
            }
            StringEntity requestEntity = new StringEntity(requestBody.toString(), StandardCharsets.UTF_8);
            requestEntity.setContentEncoding("UTF-8");
            httpPost.setEntity(requestEntity);
            response = httpClient.execute(httpPost);
            int statusCode = response.getStatusLine().getStatusCode();
            String responseBody = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
            if (statusCode >= 200 && statusCode < 300) {
                return responseBody;
            }
            throw new RuntimeException("调用失败，状态码：" + statusCode + "，响应：" + responseBody);
        } finally {
            if (response != null) {
                try {
                    response.close();
                } catch (Exception e) {
                    logger.warn("关闭 AI 响应失败", e);
                }
            }
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (Exception e) {
                    logger.warn("关闭 AI HttpClient 失败", e);
                }
            }
        }
    }

    Integer parseGroupQuestionCloseAiResult(String aiResult) {
        if (aiResult == null || aiResult.trim().isEmpty()) {
            logger.warn("AI 返回为空，忽略判定结果");
            return null;
        }
        try {
            return parseGroupQuestionCloseAiContent(extractAiChatContent(aiResult));
        } catch (Exception e) {
            logger.warn("AI 返回解析失败，忽略判定结果 response={}", aiResult, e);
            return null;
        }
    }

    String extractAiChatContent(String aiResult) {
        String text = aiResult.trim();
        if (!text.startsWith("{")) {
            return text;
        }
        JSONObject resultJson = JSONObject.fromObject(text);
        if (resultJson.containsKey("choices")) {
            Object choicesObj = resultJson.get("choices");
            JSONArray choices;
            if (choicesObj instanceof JSONArray) {
                choices = (JSONArray) choicesObj;
            } else {
                choices = JSONArray.fromObject(choicesObj);
            }
            if (choices != null && !choices.isEmpty()) {
                Object first = choices.get(0);
                if (first instanceof JSONObject) {
                    JSONObject choice = (JSONObject) first;
                    if (choice.containsKey("message") && choice.get("message") instanceof JSONObject) {
                        JSONObject message = choice.getJSONObject("message");
                        if (message.containsKey("content")) {
                            return String.valueOf(message.get("content"));
                        }
                    }
                    if (choice.containsKey("text")) {
                        return String.valueOf(choice.get("text"));
                    }
                }
            }
        }
        if (resultJson.containsKey("content")) {
            return String.valueOf(resultJson.get("content"));
        }
        if (resultJson.containsKey("result")) {
            return String.valueOf(resultJson.get("result"));
        }
        return text;
    }

    Integer parseGroupQuestionCloseAiContent(String content) {
        if (content == null || content.trim().isEmpty()) {
            return null;
        }
        String text = content.trim();
        if (text.startsWith("```")) {
            text = text.replace("```json", "").replace("```", "").trim();
        }
        if ((text.startsWith("\"") && text.endsWith("\"")) || (text.startsWith("'") && text.endsWith("'"))) {
            text = text.substring(1, text.length() - 1).trim();
        }
        try {
            return extractCloseFlag(text);
        } catch (Exception e) {
            logger.warn("AI content 无法解析为 0/1 content={}", content);
            return null;
        }
    }

    Integer parseGroupQuestionCloseResult(String workflowResult) {
        if (workflowResult == null || workflowResult.trim().isEmpty()) {
            logger.warn("Dify 返回为空，忽略判定结果");
            return null;
        }
        try {
            JSONObject resultJson = JSONObject.fromObject(workflowResult);
            Object outputs = null;
            if (resultJson.containsKey("data") && resultJson.get("data") instanceof JSONObject) {
                JSONObject dataJson = resultJson.getJSONObject("data");
                if (dataJson.containsKey("outputs")) {
                    outputs = dataJson.get("outputs");
                }
            }
            if (outputs == null && resultJson.containsKey("outputs")) {
                outputs = resultJson.get("outputs");
            }
            if (outputs == null && resultJson.containsKey("result")) {
                return extractCloseFlag(resultJson.get("result"));
            }
            JSONObject outputsJson;
            if (outputs instanceof JSONObject) {
                outputsJson = (JSONObject) outputs;
            } else if (outputs != null) {
                outputsJson = JSONObject.fromObject(String.valueOf(outputs));
            } else {
                logger.warn("Dify outputs 缺失，忽略判定结果 response={}", workflowResult);
                return null;
            }
            if (!outputsJson.containsKey("result")) {
                logger.warn("Dify result 缺失，忽略判定结果 outputs={}", outputsJson);
                return null;
            }
            return extractCloseFlag(outputsJson.get("result"));
        } catch (Exception e) {
            logger.warn("Dify 返回解析失败，忽略判定结果 response={}", workflowResult, e);
            return null;
        }
    }

    Integer extractCloseFlag(Object value) {
        if (value == null || "null".equalsIgnoreCase(String.valueOf(value))) {
            return null;
        }
        if (value instanceof Number) {
            return Integer.valueOf(((Number) value).intValue());
        }
        String text = String.valueOf(value).trim();
        if (text.startsWith("{")) {
            JSONObject nested = JSONObject.fromObject(text);
            if (nested.containsKey("result")) {
                return extractCloseFlag(nested.get("result"));
            }
        }
        return Integer.valueOf(Integer.parseInt(text));
    }

    public static boolean isWeekend(LocalDate date) {
        DayOfWeek day = date.getDayOfWeek();
        return day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY;
    }


    public static String transTimeStampToDay0Time(String timestampStr ) {
        long secondTimestamp;
        try {
            secondTimestamp = Long.parseLong(timestampStr);
        } catch (NumberFormatException e) {
            System.out.println("时间戳字符串格式非法，必须是10位数字");
            return "";
        }

        // 3. 转换为该日期当天0点的LocalDateTime（指定东八区，避免时区歧义）
        ZoneId zoneId = ZoneId.of("Asia/Shanghai");
        LocalDateTime dayStartLocalDateTime = Instant.ofEpochSecond(secondTimestamp)
                .atZone(zoneId)
                .toLocalDate()
                .atStartOfDay();

        // 4. 可选：转换为当天0点的10位秒级时间戳（字符串格式）
        long dayStartSecondTimestamp = dayStartLocalDateTime
                .atZone(zoneId)
                .toEpochSecond();
        String dayStartTimestampStr = String.valueOf(dayStartSecondTimestamp);

        // 5. 可选：格式化为yyyy-MM-dd字符串（适配你的SQL参数需求）
        String dayStartDateStr = dayStartLocalDateTime.format(DateTimeFormatter.ofPattern("yyyy-MM-dd 00:00:00"));
        return dayStartDateStr;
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

    public static boolean isBetween9AMAndMidnight() {
        LocalTime now = LocalTime.now();  // 示例中为16:15
        LocalTime start = LocalTime.of(9, 0);  // 9:00
        LocalTime end = LocalTime.MAX;        // 23:59:59.999999999（Java中的最大时间值）
        return !now.isBefore(start) && !now.isAfter(end);
    }

    public static boolean isBetween9AMAnd6PM() {
        LocalTime now = LocalTime.now();  // 当前时间（示例中为16:12）
        LocalTime start = LocalTime.of(9, 0);  // 9:00
        LocalTime end = LocalTime.of(18, 0);   // 18:00
        return !now.isBefore(start) && !now.isAfter(end);
    }

    public static boolean isBetween6PMAndMidnight() {
        LocalTime now = LocalTime.now();  // 示例中为16:13
        LocalTime start = LocalTime.of(18, 0); // 18:00
        LocalTime end = LocalTime.of(23, 59, 59); // 23:59:59（包含全天最后一秒）
        return !now.isBefore(start) && !now.isAfter(end);
    }

    public String getLastMonthDate() {
        // 获取当前日期
        Calendar calendar = Calendar.getInstance();
        Date currentDate = new Date();
        calendar.setTime(currentDate);

        // 将当前日期减去7天，得到上一周的开始日期
        calendar.add(Calendar.DAY_OF_YEAR, -30);
        Date lastWeekStartDate = calendar.getTime();

        // 设置日期为上一周的结束日期
        calendar.add(Calendar.DAY_OF_YEAR, 0);
        Date lastWeekEndDate = calendar.getTime();

        // 使用SimpleDateFormat格式化日期
        SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");

        String lastWeekStartDateStr = dateFormat.format(lastWeekStartDate);
        String lastWeekEndDateStr = dateFormat.format(lastWeekEndDate);

        return lastWeekStartDateStr + "@" + lastWeekEndDateStr;

    }


}