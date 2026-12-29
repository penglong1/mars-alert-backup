package com.mars.ticket.controller;

import com.alibaba.fastjson.JSONObject;
import com.mars.ticket.dao.GroupMessageAlertKeywordsDao;
import com.mars.ticket.entity.KeywordsPageDto;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;

@RestController
@RequestMapping("api/mars_alert/group_message/alert_keywords")
public class GroupMessageAlertKeywordsController {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private GroupMessageAlertKeywordsDao groupMessageAlertKeywordsDao;

    @CrossOrigin
    @RequestMapping(value = "/create", produces = "application/json;charset=UTF-8")
    public String createOrUpdateKeyword(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/group_message/alert_keywords/create] in");
        logger.info("[api/mars_alert/group_message/alert_keywords/create] body:{}", body);

        try {
            JSONObject bodyObj = JSONObject.parseObject(body);
            Integer id = bodyObj.getInteger("id");
            String keywords = bodyObj.getString("keywords");
            Integer frequency = bodyObj.getInteger("frequency");
            String createBy = bodyObj.getString("createBy");
            Integer result = groupMessageAlertKeywordsDao.saveGroupMessageAlertKeywords(id, keywords, frequency, createBy);

            if (result > 0) {
                return JSONObject.parse("{msg:'success'}").toString();
            }

            return JSONObject.parse("{msg:'err'}").toString();

        } catch (Exception e) {
            if (e instanceof SQLException) {
                SQLException sqlException = (SQLException) e;
                if (sqlException.getErrorCode() == 1062) {
                    return JSONObject.parse("{msg:'关键词不能重复'}").toString();
                }
            }
            e.printStackTrace();
            return JSONObject.parse("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "/list", produces = "application/json;charset=UTF-8")
    public String listKeywords(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/group_message/alert_keywords/list] in");
        logger.info("[api/mars_alert/group_message/alert_keywords/list] body:{}", body);

        try {
            int page = 1;
            JSONObject bodyObj = JSONObject.parseObject(body);
            if (bodyObj != null && bodyObj.getInteger("page") > 0) {
                page = bodyObj.getInteger("page");
            }
            int pageSize = 10;
            KeywordsPageDto keywordsPageDto = groupMessageAlertKeywordsDao.listKeywordsPage(page, pageSize);

            JSONObject jsonObject = new JSONObject();
            jsonObject.put("total", keywordsPageDto.getTotal());
            jsonObject.put("data", keywordsPageDto.getKeywordsList());
            return jsonObject.toString();
        } catch (Exception e) {
            e.printStackTrace();
            return JSONObject.parse("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "/delete/{id}", produces = "application/json;charset=UTF-8")
    public String deleteKeywords(@PathVariable Integer id) {
        logger.info("[api/mars_alert/group_message/alert_keywords/delete] in");
        logger.info("[api/mars_alert/group_message/alert_keywords/delete] id:{}", id);
        try {

            if (id == null || id < 0) {
                return JSONObject.parse("{msg:'err'}").toString();
            }

            if (groupMessageAlertKeywordsDao.deleteKeywords(id) > 0) {
                return JSONObject.parse("{msg:'success'}").toString();
            }
            return JSONObject.parse("{msg:'err'}").toString();
        } catch (Exception e) {
            e.printStackTrace();
            return JSONObject.parse("{msg:'err'}").toString();
        }
    }

}
