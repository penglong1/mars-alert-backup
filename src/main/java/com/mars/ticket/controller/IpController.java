package com.mars.ticket.controller;

import com.mars.util.IpUtils;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("api/mars_alert/ip")
@CrossOrigin
public class IpController {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());


    @GetMapping("/getClientIp")
    public Map<String, Object> getClientIp(HttpServletRequest request) {
        logger.info("[api/mars_alert/ip/getClientIp] in");
        Map<String, Object> result = new HashMap<>();
        // 获取客户端 IP
        String clientIp = IpUtils.getClientIpAddress(request);
        logger.info("[api/mars_alert/ip/getClientIp] clientIp:{}", clientIp);
        String ipInfo = null;
        try {
            ipInfo = IpUtils.queryIpInfo(clientIp);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
        result.put("ip", clientIp);
        result.put("ipInfo", ipInfo);
        logger.info("[api/mars_alert/ip/getClientIp] ipInfo:{}", ipInfo);
        return result;
    }


}