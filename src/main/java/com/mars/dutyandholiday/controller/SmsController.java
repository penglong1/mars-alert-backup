package com.mars.dutyandholiday.controller;

import com.mars.alert.dao.UserDao;
import com.mars.complain.dao.ComplainDao;
import com.mars.complain.entity.Complain;
import com.mars.duty.service.DutyService;
import com.mars.ticket.dao.TicketDao;
import com.mars.tools.VmsTool;
import com.mars.tools.WechatTool;
import com.mars.util.IDUtils;
import com.mars.util.MarsUtil;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@RestController
public class SmsController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());



    @Autowired
    private TicketDao ticketDao;

    @Autowired
    private DutyService dutyService;
    /**
     * @param cmd
     * @param body
     * @param request
     * @param response
     * @return
     */
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/sendSmsMessageToOnduty", produces = "application/json;charset=UTF-8")
    public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/duty/sendSmsMessageToOnduty] in");
        logger.info("[api/mars_alert/duty/sendSmsMessageToOnduty] body:" + body);
        JSONObject bodyJson = null;
        try {
            bodyJson = JSONObject.fromObject(body);

            if (bodyJson == null||bodyJson.getString("text")==null) {
                logger.error("api/mars_alert/duty/sendSmsMessageToOnduty] err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            String message = bodyJson.getString("text");
            if(message.indexOf("腾讯科技")>=0&&message.indexOf("验证码")>=0){
                String code = message.split("验证码：")[1].split("，")[0];
                String finalMessage = "值班验证码是："+code;

                logger.info("ondutycode: "+code);
                String[] ondutys = dutyService.getTodayOnDuty();
                String ondutyANumber = ticketDao.getPhoneNumber(ondutys[0]);
                String ondutyBNumber = ticketDao.getPhoneNumber(ondutys[1]);

                //VmsTool.singleCallByTts(finalMessage, ondutyANumber);
                //VmsTool.singleCallByTts(finalMessage, ondutyBNumber);

            }

        } catch (Exception e) {
            logger.error("[api/mars_alert/duty/sendSmsMessageToOnduty] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
        JSONObject ret = new JSONObject();
        return  JSONObject.fromObject("{msg:'ok'}").toString();
    }



}
