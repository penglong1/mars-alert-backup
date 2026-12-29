package com.mars.ticket.controller;

import com.mars.util.ConstValues;
import com.mars.util.MarsUtil;
import com.qiniu.util.Auth;
import com.qiniu.util.StringMap;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mars_alert/upload")
@CrossOrigin
public class UploadController {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());
    private static final String DEFAULT_UPLOAD_AK = "Cu4LFIPWWBWd58OKSeZ5OeVu3QYRLQWHR85dc-Tc";
    private static final String DEFAULT_UPLOAD_SK = "yYENy6CD8-5tLqN-d7x2TecfdsR6FeRHH9nyOw4u";

    @GetMapping("/getToken")
    public String getUploadToken(String zone) {
        logger.info("[api/mars_alert/upload/getToken] in");
        String accessKey = value("params.Upload.ak", DEFAULT_UPLOAD_AK);
        String secretKey = value("params.Upload.sk", DEFAULT_UPLOAD_SK);
        String bucket = ConstValues.ZONETOBUCKET.get(zone);
        if (bucket == null || "".equals(bucket)) {
            return "";
        }

        Auth auth = Auth.create(accessKey, secretKey);
        StringMap putPolicy = new StringMap();
        putPolicy.put("fsizeLimit", 1073741824);
        long expireSeconds = 86400;
        String token = auth.uploadToken(bucket, "test-speed", expireSeconds, putPolicy);
        logger.info("[api/mars_alert/upload/getToken] token:{}",token);
        return token;
    }

    private String value(String key, String fallback) {
        String value = MarsUtil.getPropertiesValue(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

}
