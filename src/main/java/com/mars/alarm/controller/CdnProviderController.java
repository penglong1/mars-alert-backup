package com.mars.alarm.controller;


import com.mars.alarm.dao.CdnProviderDao;
import com.mars.alarm.entity.CdnProvider;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

@RequestMapping("/api/mars_alert/cdn")
@RestController
public class CdnProviderController {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private CdnProviderDao cdnProviderDao;

    @RequestMapping(value = "/save", produces = "application/json;charset=UTF-8")
    public String saveCdnProvider(@RequestBody(required = false) String body) {
        try {
            logger.info("[api/mars_alert/cdn/save] in");
            logger.info("[api/mars_alert/cdn/save] body:" + body);
            JSONObject bodyObj = JSONObject.fromObject(body);
            if (bodyObj.isEmpty()) {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            JSONArray list = bodyObj.getJSONArray("list");
            if (list.isEmpty()) {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            // 转换为 List<Object[]>
            List<Object[]> result = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                JSONObject item = list.getJSONObject(i);
                Object[] arr = new Object[]{
                        item.getString("cdn"),
                        item.getString("account"),
                        item.getString("name"),
                        item.getString("geoCover"),
                        0
                };
                result.add(arr);
            }
            cdnProviderDao.batchInsertCdnProvider(result);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        return JSONObject.fromObject("{msg:'succrss'}").toString();
    }

    @RequestMapping(value = "/del", produces = "application/json;charset=UTF-8")
    public boolean delCdnProvider(@RequestBody(required = false) String body) throws SQLException {
        return cdnProviderDao.deleteCdnProvider();
    }

    @RequestMapping(value = "/getCdnProvides", produces = "application/json;charset=UTF-8")
    public String getCdnProvide() {
        logger.info("[api/mars_alert/cdn/getCdnProvides] in");
        List<CdnProvider> cdnProviderList = null;
        try {
            cdnProviderList = cdnProviderDao.getCdnProviderList();
            JSONArray cdnProviders = new JSONArray();
            for (CdnProvider cdnProvider : cdnProviderList) {
                JSONObject jsonObject = new JSONObject();
                jsonObject.put("account", cdnProvider.getAccount());
                jsonObject.put("name", cdnProvider.getName());
                cdnProviders.add(jsonObject);
            }
            return cdnProviders.toString();
        } catch (SQLException e) {
            logger.info("[api/mars_alert/cdn/getCdnProvides] fail");
            throw new RuntimeException(e);
        }

    }

}
