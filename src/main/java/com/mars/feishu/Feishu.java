package com.mars.feishu;

import net.sf.json.JSONObject;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@RestController
public class Feishu {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());


    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/feishu/getMessages", produces = "application/json;charset=UTF-8")
    public String loadAlarmessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                   HttpServletResponse response) {

logger.info("Challenge code",body);
        JSONObject bodyJson = JSONObject.fromObject(body);
        JSONObject obj = new JSONObject();
        JSONObject data = new JSONObject();
        obj.put("code",0);
        obj.put("msg","success");
        obj.put("data",data);
        obj.put("challenge",bodyJson.getString("challenge"));

        return obj.toString();

    }
}
