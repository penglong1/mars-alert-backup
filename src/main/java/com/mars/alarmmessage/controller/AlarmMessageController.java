package com.mars.alarmmessage.controller;

import com.mars.alarmmessage.dao.AlarmMessageDao;
import com.mars.alarmmessage.entity.AlarmMessage;
import com.mars.alert.dao.UserDao;
import com.mars.util.IDUtils;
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
import java.util.List;

@RestController
public class AlarmMessageController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    public static String publicPath = "https://ts.qiniu.io";
    //public static String publicPath = "https://mars-local.qiniu.io:9080";

    @Autowired
    private AlarmMessageDao alarmMessageDao;

    @Autowired
    private UserDao userDao;


    /**
     * @param cmd
     * @param body
     * @param request
     * @param response
     * @return
     */
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/alarmmessage/getMessages", produces = "application/json;charset=UTF-8")
    public String loadMessageSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                      HttpServletResponse response) {
        logger.info("[api/mars_alert/alarmmessage/getMessages] in");
        logger.info("[api/mars_alert/alarmmessage/getMessages] body:" + body);
        JSONObject bodyJson = null;
        List<AlarmMessage> messages = new ArrayList<AlarmMessage>();
        int page = 1;
        String createdBy = "";
        String uid_or_domain_value = "";

        int messagesCount = 0;

        try {
            bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                logger.error("[api/mars_alert/alarmmessage/getMessages] err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            // get page
            page = bodyJson.getInt("page");
            // vefiry page
            if (page <= 0) {
                logger.error("[api/mars_alert/alarmmessage/getMessages] page number err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            JSONArray filters = bodyJson.getJSONArray("filters");

            for (Object filterObj : filters) {
                JSONObject filter = (JSONObject) filterObj;
                String filterType = filter.getString("filterType");
                String filterValue = filter.getString("filterValue");
                if ("createdBy".equalsIgnoreCase(filterType)) {
                    createdBy = filterValue;
                } else if ("uidOrDomainValue".equalsIgnoreCase(filterType)) {
                    uid_or_domain_value = filterValue;
                }

            }

            messages = alarmMessageDao.getMessages((page - 1) * 15, createdBy, uid_or_domain_value, "createdate desc");
            messagesCount = alarmMessageDao.getMessagesCounts(createdBy, uid_or_domain_value);
        } catch (Exception e) {
            logger.error("[api/mars_alert/alarmmessage/getMessages] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

        JSONArray messagesArray = JSONArray.fromObject(messages);

        JSONObject ret = new JSONObject();
        ret.put("data", messagesArray);
        ret.put("total", messagesCount);
        return ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/alarmmessage/updateMessageStatus", produces = "application/json;charset=UTF-8")
    public String updateMessageStatus(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                      HttpServletResponse response) {
        logger.info("[api/mars_alert/alarmmessage/updateMessageStatus] in");
        logger.info("[api/mars_alert/alarmmessage/updateMessageStatus] body:" + body);

        JSONObject bodyJson = null;
        String messageId = "";
        String status = "";


        int result = 0;
        try {
            bodyJson = JSONObject.fromObject(body);
            messageId = bodyJson.getString("messageId");
            status = bodyJson.getString("status");

            result = alarmMessageDao.updateAlarmMessageStatus(messageId, status);

        } catch (Exception e) {
            logger.error("[api/mars_alert/alarmmessage/updateMessageStatus] err");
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
    @RequestMapping(value = "api/mars_alert/alarmmessage/deleteAlarmMessage", produces = "application/json;charset=UTF-8")
    public String deleteAlarmMessage(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                     HttpServletResponse response) {
        logger.info("[api/mars_alert/alarmmessage/deleteAlarmMessage] in");
        logger.info("[api/mars_alert/alarmmessage/deleteAlarmMessage] body:" + body);

        JSONObject bodyJson = null;
        String messageId = "";


        int result = 0;
        try {
            bodyJson = JSONObject.fromObject(body);
            messageId = bodyJson.getString("messageId");

            result = alarmMessageDao.deleteAlarmMessage(messageId);

        } catch (Exception e) {
            logger.error("[api/mars_alert/alarmmessage/deleteAlarmMessage] err");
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
    @RequestMapping(value = "api/mars_alert/alarmmessage/createMessage", produces = "application/json;charset=UTF-8")
    public String createMessage(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                HttpServletResponse response) {
        logger.info("[api/alarmmessage/createMessage] in");
        logger.info("[api/alarmmessage/createMessage] body:" + body);
        JSONObject bodyJson = null;

        String time = "";
        String uid_or_domain_type = "";
        String uid_or_domain_value = "";
        String type = "";
        String period = "";
        String region = "";
        String isp = "";
        String provider = "";
        String statuscode = "";
        String current_bw = "";
        String downloadSpeed = "";
        String firstByteTime = "";
        String threeIspRate = "";
        String robotUrl = "";
        String created_by = "";
        String comment = "";

        String alarm_message_id = "";
        String need302ScheSuccessRate = "";
        String need302SrcRate = "";
        String need302ScheRate = "";
        try {
            bodyJson = JSONObject.fromObject(body);
            alarm_message_id = IDUtils.createID("MESSAGE");
            time = bodyJson.getString("time");
            uid_or_domain_type = bodyJson.getString("uidOrDomainType");
            uid_or_domain_value = bodyJson.getString("uidOrDomainValue");
            type = bodyJson.getString("type");
            period = bodyJson.getString("period");
            region = bodyJson.getString("region");
            isp = bodyJson.getString("isp");
            provider = bodyJson.getString("provider");
            statuscode = bodyJson.getString("statuscode");
            current_bw = bodyJson.getString("needBw");
            downloadSpeed = bodyJson.getString("needSpeed");
            firstByteTime = bodyJson.getString("needFirstByteTime");
            threeIspRate = bodyJson.getString("needThreeIspRate");
            robotUrl = bodyJson.getString("roboturl");
            created_by = bodyJson.getString("createdBy");
            comment = bodyJson.getString("comment");
            need302ScheSuccessRate = bodyJson.getString("need302ScheSuccessRate");
            need302SrcRate = bodyJson.getString("need302SrcRate");
            need302ScheRate = bodyJson.getString("need302ScheRate");

            if (alarmMessageDao.createAlarmMessage(alarm_message_id, time, uid_or_domain_type, uid_or_domain_value, type, period, region, isp, provider, statuscode, current_bw, downloadSpeed, firstByteTime, threeIspRate, robotUrl, created_by, comment,need302ScheSuccessRate,need302SrcRate,need302ScheRate) != -1) {
                return JSONObject.fromObject("{msg:'success'}").toString();
            } else {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }


        } catch (Exception e) {
            logger.error("[api/alarmmessage/createMessage] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/alarmmessage/updateMessage", produces = "application/json;charset=UTF-8")
    public String updateMessage(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                HttpServletResponse response) {
        logger.info("[api/alarmmessage/updateMessage] in");
        logger.info("[api/alarmmessage/updateMessage] body:" + body);
        JSONObject bodyJson = null;

        String time = "";
        String uid_or_domain_type = "";
        String uid_or_domain_value = "";
        String type = "";
        String period = "";
        String region = "";
        String isp = "";
        String provider = "";
        String statuscode = "";
        String current_bw = "";
        String downloadSpeed = "";
        String firstByteTime = "";
        String threeIspRate = "";
        String robotUrl = "";
        String created_by = "";
        String comment = "";
        String need302ScheSuccessRate = "";
        String need302SrcRate = "";
        String need302ScheRate = "";

        String alarm_message_id = "";
        try {
            bodyJson = JSONObject.fromObject(body);
            alarm_message_id = bodyJson.getString("messageId");
            time = bodyJson.getString("time");
            uid_or_domain_type = bodyJson.getString("uidOrDomainType");
            uid_or_domain_value = bodyJson.getString("uidOrDomainValue");
            type = bodyJson.getString("type");
            period = bodyJson.getString("period");
            region = bodyJson.getString("region");
            isp = bodyJson.getString("isp");
            provider = bodyJson.getString("provider");
            statuscode = bodyJson.getString("statuscode");
            current_bw = bodyJson.getString("needBw");
            downloadSpeed = bodyJson.getString("needSpeed");
            firstByteTime = bodyJson.getString("needFirstByteTime");
            threeIspRate = bodyJson.getString("needThreeIspRate");
            robotUrl = bodyJson.getString("roboturl");
            created_by = bodyJson.getString("createdBy");
            comment = bodyJson.getString("comment");
            need302ScheSuccessRate = bodyJson.getString("need302ScheSuccessRate");
            need302SrcRate = bodyJson.getString("need302SrcRate");
            need302ScheRate = bodyJson.getString("need302ScheRate");


            if (alarmMessageDao.updateAlarmMessage(alarm_message_id, time, uid_or_domain_type, uid_or_domain_value, type, period, region, isp, provider, statuscode, current_bw, downloadSpeed, firstByteTime, threeIspRate, robotUrl, comment,need302ScheSuccessRate,need302SrcRate,need302ScheRate) != -1) {
                return JSONObject.fromObject("{msg:'success'}").toString();
            } else {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }


        } catch (Exception e) {
            logger.error("[api/alarmmessage/updateMessage] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }


}
