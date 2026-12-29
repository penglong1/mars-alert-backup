package com.mars.ai.controller;

import com.mars.ai.dao.AiDao;
import com.mars.alarm.entity.Alarm;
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
public class AiController {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    AiDao aiDao;


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/ai/query", produces = "application/json;charset=UTF-8")
    public String loadAlarmessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                   HttpServletResponse response) {
        logger.info("[api/mars_alert/ai/query] in");
        logger.info("[api/mars_alert/ai/query] body:" + body);
        JSONObject bodyJson = null;
        JSONObject result = null;
        try {
            bodyJson = JSONObject.fromObject(body);

            if (bodyJson == null) {
                logger.error("[api/mars_alert/ai/query] err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            String sql = bodyJson.getString("sql");
            result = aiDao.queryBysql(sql);
           
        } catch (Exception e) {
            logger.error("[api/mars_alert/ai/query] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }


        return result.toString();
    }
}
