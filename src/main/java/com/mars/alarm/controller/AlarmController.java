package com.mars.alarm.controller;

import com.mars.alarm.dao.AlarmDao;
import com.mars.alarm.entity.Alarm;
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
public class AlarmController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    public static String publicPath = "https://ts.qiniu.io";
    //public static String publicPath = "https://mars-local.qiniu.io:9080";

    @Autowired
    private AlarmDao alarmDao;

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
    @RequestMapping(value = "api/mars_alert/alarm/getAlarms", produces = "application/json;charset=UTF-8")
    public String loadAlarmessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                      HttpServletResponse response) {
        logger.info("[api/mars_alert/alarm/getAlarm] in");
        logger.info("[api/mars_alert/alarm/getAlarm] body:" + body);
        JSONObject bodyJson = null;
        List<Alarm> Alarm = new ArrayList<Alarm>();
        int page = 1;
        String createdBy = "";
        String uid_or_domain_value = "";

        int AlarmCount = 0;

        try {
            bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                logger.error("[api/mars_alert/alarm/getAlarm] err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            // get page
            page = bodyJson.getInt("page");
            // vefiry page
            if (page <= 0) {
                logger.error("[api/mars_alert/alarm/getAlarm] page number err");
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

            Alarm = alarmDao.getAlarm((page - 1) * 15, createdBy, uid_or_domain_value, "createdate desc");
            AlarmCount = alarmDao.getAlarmCounts(createdBy, uid_or_domain_value);
        } catch (Exception e) {
            logger.error("[api/mars_alert/alarm/getAlarm] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

        JSONArray AlarmArray = JSONArray.fromObject(Alarm);

        JSONObject ret = new JSONObject();
        ret.put("data", AlarmArray);
        ret.put("total", AlarmCount);
        return ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/alarm/updateAlarmStatus", produces = "application/json;charset=UTF-8")
    public String updateAlarmStatus(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                      HttpServletResponse response) {
        logger.info("[api/mars_alert/alarm/updateAlarmStatus] in");
        logger.info("[api/mars_alert/alarm/updateAlarmStatus] body:" + body);

        JSONObject bodyJson = null;
        String alarmId = "";
        String status = "";


        int result = 0;
        try {
            bodyJson = JSONObject.fromObject(body);
            alarmId = bodyJson.getString("alarmId");
            status = bodyJson.getString("status");

            result = alarmDao.updateAlarmStatus(alarmId, status);

        } catch (Exception e) {
            logger.error("[api/mars_alert/alarm/updateAlarmStatus] err");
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
    @RequestMapping(value = "api/mars_alert/alarm/deleteAlarm", produces = "application/json;charset=UTF-8")
    public String deleteAlarm(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                      HttpServletResponse response) {
        logger.info("[api/mars_alert/alarm/deleteAlarm] in");
        logger.info("[api/mars_alert/alarm/deleteAlarm] body:" + body);

        JSONObject bodyJson = null;
        String alarmId = "";



        int result = 0;
        try {
            bodyJson = JSONObject.fromObject(body);
            alarmId = bodyJson.getString("alarmId");

            result = alarmDao.deleteAlarm(alarmId);

        } catch (Exception e) {
            logger.error("[api/mars_alert/alarm/deleteAlarm] err");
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
    @RequestMapping(value = "api/mars_alert/alarm/createAlarm", produces = "application/json;charset=UTF-8")
    public String createAlarm(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                HttpServletResponse response) {
        logger.info("[api/alarm/createAlarm] in");
        logger.info("[api/alarm/createAlarm] body:" + body);
        JSONObject bodyJson = null;

        String time = "";
        String uid_or_domain_type = "";
        String uid_or_domain_value = "";
        String period = "";
        String region = "";
        String isp = "";
        String provider = "";

        String robotUrl = "";
        String created_by = "";
        String comment = "";
        String template="";

        String oncallPhones = "";

        String alarm_id = "";
        try {
            bodyJson = JSONObject.fromObject(body);
            alarm_id = IDUtils.createID("ALARM");
            time = bodyJson.getString("time");
            uid_or_domain_type = bodyJson.getString("uidOrDomainType");
            uid_or_domain_value = bodyJson.getString("uidOrDomainValue");
            period = bodyJson.getString("period");
            region = bodyJson.getString("region");
            isp = bodyJson.getString("isp");
            provider = bodyJson.getString("provider");
           template = bodyJson.getString("template");
            robotUrl = bodyJson.getString("roboturl");
            created_by = bodyJson.getString("createdBy");
            comment = bodyJson.getString("comment");
            oncallPhones = bodyJson.getString("oncallPhones");

            if (alarmDao.createAlarm(alarm_id, time, uid_or_domain_type, uid_or_domain_value, period, region, isp, provider, template, robotUrl, created_by, comment,oncallPhones) != -1) {
                return JSONObject.fromObject("{msg:'success'}").toString();
            } else {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }


        } catch (Exception e) {
            logger.error("[api/alarm/createAlarm] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/alarm/updateAlarm", produces = "application/json;charset=UTF-8")
    public String updateAlarm(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                HttpServletResponse response) {
        logger.info("[api/alarm/updateAlarm] in");
        logger.info("[api/alarm/updateAlarm] body:" + body);
        JSONObject bodyJson = null;

        String time = "";
        String uid_or_domain_type = "";
        String uid_or_domain_value = "";
        String period = "";
        String region = "";
        String isp = "";
        String provider = "";
      String template="";
        String robotUrl = "";
        String comment = "";
        String oncallPhones = "";
        String alarm_message_id = "";
        try {
            bodyJson = JSONObject.fromObject(body);
            alarm_message_id = bodyJson.getString("alarmId");
            time = bodyJson.getString("time");
            uid_or_domain_type = bodyJson.getString("uidOrDomainType");
            uid_or_domain_value = bodyJson.getString("uidOrDomainValue");
            period = bodyJson.getString("period");
            region = bodyJson.getString("region");
            isp = bodyJson.getString("isp");
            provider = bodyJson.getString("provider");
            robotUrl = bodyJson.getString("roboturl");
            comment = bodyJson.getString("comment");
            template = bodyJson.getString("template");
            oncallPhones = bodyJson.getString("oncallPhones");
            if (alarmDao.updateAlarm(alarm_message_id, time, uid_or_domain_type, uid_or_domain_value, period, region, isp, provider, template, robotUrl, comment,oncallPhones) != -1) {
                return JSONObject.fromObject("{msg:'success'}").toString();
            } else {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }


        } catch (Exception e) {
            logger.error("[api/alarm/updateAlarm] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }


}
