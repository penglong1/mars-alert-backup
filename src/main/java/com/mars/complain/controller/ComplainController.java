package com.mars.complain.controller;

import com.mars.alert.dao.UserDao;
import com.mars.alert.entity.Alert;
import com.mars.alert.entity.Role;
import com.mars.alert.entity.Signature;
import com.mars.alert.entity.User;
import com.mars.complain.dao.ComplainDao;
import com.mars.complain.entity.Complain;
import com.mars.ticket.controller.TicketController;
import com.mars.ticket.entity.Ticket;
import com.mars.tools.ParamsCheck;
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
import java.text.SimpleDateFormat;
import java.util.*;

@RestController
public class ComplainController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    public static String publicPath = "https://ts.qiniu.io";
    //public static String publicPath = "https://mars-local.qiniu.io:9080";

    @Autowired
    private ComplainDao complainDao;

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
    @RequestMapping(value = "api/mars_alert/complain/getTableData", produces = "application/json;charset=UTF-8")
    public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/complain/getTableData] in");
        logger.info("[api/complain/getTableData] body:" + body);
        JSONObject bodyJson = null;
        List<Complain> complains = new ArrayList<Complain>();
        int page = 1;
        String complain_id = "";
        String description = "";
        String current_handle_user = "";
        String status = "";
        String uid = "";
        String starttime = "";
        String endtime = "";
        String istrue = "";
        String related = "";
        int complainsCount = 0;

        try {
            bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                logger.error("[api/complain/getTableData] err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            // get page
            page = bodyJson.getInt("page");
            // vefiry page
            if (page <= 0) {
                logger.error("[api/complain/getTableData] page number err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            JSONArray filters = bodyJson.getJSONArray("filters");

            for (Object filterObj : filters) {
                JSONObject filter = (JSONObject) filterObj;
                String filterType = filter.getString("filterType");
                String filterValue = filter.getString("filterValue");
                if ("complain_id".equalsIgnoreCase(filterType)) {
                    complain_id = filterValue;
                } else if ("uid".equalsIgnoreCase(filterType)) {
                    uid = filterValue;
                } else if ("current_handle_user".equalsIgnoreCase(filterType)) {
                    current_handle_user = filterValue;
                } else if ("status".equalsIgnoreCase(filterType)) {
                    status = filterValue;
                } else if ("createdate".equalsIgnoreCase(filterType)) {
                    String createdate[] = filterValue.split(",");
                    starttime = createdate[0];
                    endtime = createdate[1];
                } else if ("current_handle_user".equalsIgnoreCase(filterType)) {
                    current_handle_user = filterValue;
                } else if ("istrue".equalsIgnoreCase(filterType)) {
                    istrue = filterValue;
                } else if ("description".equalsIgnoreCase(filterType)) {
                    description = filterValue;
                } else if ("related".equalsIgnoreCase(filterType)) {
                    related = filterValue;
                }

            }
            if ("".equals(related)) {
                return JSONObject.fromObject("{msg:'err',detail:'login user not found'}").toString();
            }
            if ("all".equals(related)) {
                related = "";
            }

            complains = complainDao.getComplains((page - 1) * 15, complain_id, description, starttime, endtime, current_handle_user,
                    uid, status, istrue, related, "createdate_ts desc");
            complainsCount = complainDao.getComplainsCounts(complain_id, description, starttime, endtime, current_handle_user,
                    uid, status, istrue, related);
        } catch (Exception e) {
            logger.error("[api/complain/getTableData] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

        JSONArray ticketsArray = JSONArray.fromObject(complains);

        JSONObject ret = new JSONObject();
        ret.put("data", ticketsArray);
        ret.put("total", complainsCount);
        return ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/complain/createComplain", produces = "application/json;charset=UTF-8")
    public String createComplain(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                 HttpServletResponse response) {
        logger.info("[api/complain/createComplain] in");
        logger.info("[api/complain/createComplain] body:" + body);
        JSONObject bodyJson = null;
        String complain_content = "";
        String complain_picurls = "";
        String createdby = "";
        String uid = "";
        String complain_to = "";
        String groupname = "";
        List<String> hrefs = null;
        try {
            bodyJson = JSONObject.fromObject(body);
            complain_content = bodyJson.getString("complain_content");
            uid = bodyJson.getString("uid");
            complain_to = bodyJson.getString("complain_to");
            groupname = bodyJson.getString("groupname");
            hrefs = MarsUtil.getImgSrc(complain_content);
            for (String href : hrefs) {
                complain_picurls += (href + "@");
            }
            createdby = bodyJson.getString("createdby");
            String complain_id = IDUtils.createID("COMPLAIN");
            Set<String> groupPeople = new HashSet<String>();
            groupPeople.add("gebo");
            groupPeople.add("liangchao");
            groupPeople.add("tsbot");
            groupPeople.add(createdby);
            if (!"".equals(complain_to.trim())) {
                groupPeople.add(complain_to);
            }
            String chatid = WechatTool.createGroup(groupPeople, "【TS投诉处理】uid:" + uid, createdby);

            if (complainDao.createComplain(complain_id, complain_content, complain_picurls, createdby, uid, complain_to, chatid, groupname) != -1) {
                //create wechat group
                WechatTool.sendMarkDownAfterCreateGroup(chatid, "本群为处理投诉专用，投诉单号：" + "[" + complain_id + "](" + ComplainController.publicPath + "/tamtickets/complain?complain_id=" + complain_id + ")");
                WechatTool.sendMarkDownAfterCreateGroup(chatid, "投诉内容为: " + complain_content.replaceAll("<[.[^<]]*>", ""));

                String[] pics = complain_picurls.split("@");
                for (String pic : pics) {
                    if(!"".equals(pic)){
                        WechatTool.sendPicAfterCreateGroup(chatid, pic);
                    }
                }
                WechatTool.sendWechatMessageToGroup("收到投诉，请立即处理<@gebo><@liangchao>", "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=36a15249-0a32-4b6d-b34f-ebfcba7bec4d");
            }

        } catch (Exception e) {
            logger.error("[api/alert/createComplain] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
        return JSONObject.fromObject("{msg:'success'}").toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/complain/updateComplain", produces = "application/json;charset=UTF-8")
    public String updateComplain(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                 HttpServletResponse response) {
        logger.info("[api/complain/updateComplain] in");
        logger.info("[api/complain/updateComplain] body:" + body);

        JSONObject bodyJson = null;
        String complain_id = "";
        //投诉人
        String complain_content = "";
        String complain_picurls = "";
        String status = "";
        String uid = "";


        //处理人
        String handle_content = "";
        String handle_picurls = "";
        String istrue = "";

        String chatid = "";
        String current_handle_user = "";

        //
        String updateType = "";


        int result = 0;
        try {
            bodyJson = JSONObject.fromObject(body);
            complain_id = bodyJson.getString("complain_id");
            complain_picurls = bodyJson.getString("complain_picurls");
            istrue = bodyJson.getString("istrue");
            if (complain_id == null || "".equalsIgnoreCase(complain_id)) {
                return JSONObject.fromObject("{msg:'err',detail:'ticket_id not found from params'}").toString();
            }

            handle_content = bodyJson.getString("handle_content");
            handle_picurls = bodyJson.getString("handle_picurls");
            uid = bodyJson.getString("uid");
            current_handle_user = bodyJson.getString("current_handle_user");
            status = bodyJson.getString("status");
            chatid = bodyJson.getString("chatid");

            updateType = bodyJson.getString("updateType");
            if ("".equals(updateType)) {
                return JSONObject.fromObject("{msg:'err',detail:'illegal update'}").toString();
            }


            if (complainDao.updateComplain(complain_id, complain_content, complain_picurls, uid, current_handle_user, handle_content, handle_picurls, status, istrue) == 1) {
                if ("0".equals(updateType.trim())) {
                    WechatTool.sendMarkDownAfterCreateGroup(chatid, "[" + complain_id + "](" + ComplainController.publicPath + "/tamtickets/complain?complain_id=" + complain_id + ") 投诉内容有补充");
                } else if ("1".equals(updateType.trim())) {
                    WechatTool.sendMarkDownAfterCreateGroup(chatid, "[" + complain_id + "](" + ComplainController.publicPath + "/tamtickets/complain?complain_id=" + complain_id + ")  投诉有更新，更新人是：" + current_handle_user);
                } else if ("2".equals(updateType.trim())) {
                    WechatTool.sendMarkDownAfterCreateGroup(chatid, "[" + complain_id + "](" + ComplainController.publicPath + "/tamtickets/complain?complain_id=" + complain_id + ")  投诉被置为无效投诉，更新人是：" + current_handle_user);
                } else if ("3".equals(updateType.trim())) {
                    WechatTool.sendMarkDownAfterCreateGroup(chatid, "[" + complain_id + "](" + ComplainController.publicPath + "/tamtickets/complain?complain_id=" + complain_id + ")  投诉已经完结");
                }
            }
        } catch (Exception e) {
            logger.error("[api/complain/updateComplain] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
        if (result == -1) {
            return JSONObject.fromObject("{msg:'err'}").toString();
        } else {
            return JSONObject.fromObject("{msg:'success'}").toString();
        }


    }


}
