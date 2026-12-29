package com.mars.util;

import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.springframework.util.StringUtils;

import javax.servlet.http.HttpServletRequest;
import java.io.IOException;


public class IpUtils {

    private static final String IP_QUERY_BASE_URL = "http://ipquery.qiniudns.com/v2/ipquery/ipview/";

    // 获取客户端真实 IP 地址
    public static String getClientIpAddress(HttpServletRequest request) {
        // 定义可能包含客户端 IP 的请求头
        String[] headers = {
            "X-Forwarded-For",
            "Proxy-Client-IP",
            "WL-Proxy-Client-IP",
            "HTTP_X_FORWARDED_FOR",
            "HTTP_X_FORWARDED",
            "HTTP_X_CLUSTER_CLIENT_IP",
            "HTTP_CLIENT_IP",
            "HTTP_FORWARDED_FOR",
            "HTTP_FORWARDED",
            "HTTP_VIA",
            "REMOTE_ADDR"
        };

        // 遍历请求头，查找客户端 IP
        for (String header : headers) {
            String ipList = request.getHeader(header);
            if (StringUtils.hasText(ipList) && !"unknown".equalsIgnoreCase(ipList)) {
                // 处理 X-Forwarded-For 格式：client, proxy1, proxy2
                String ip = ipList.split(",")[0].trim();
                if (!"unknown".equalsIgnoreCase(ip)) {
                    return ip;
                }
            }
        }

        // 如果没有从请求头中获取到 IP，则使用 request.getRemoteAddr()
        return request.getRemoteAddr();
    }



    // 查询IP信息
    public static String queryIpInfo(String ip) throws IOException {
        // 创建HttpClient实例
        HttpClient httpClient = HttpClients.createDefault();

        // 构建请求URL
        String requestUrl = IP_QUERY_BASE_URL + ip;
        HttpGet httpGet = new HttpGet(requestUrl);

        // 添加必要的请求头（如果需要）
        httpGet.addHeader("Content-Type", "application/json");

        try {
            // 执行请求
            HttpResponse response = httpClient.execute(httpGet);

            // 检查响应状态码
            int statusCode = response.getStatusLine().getStatusCode();
            if (statusCode == 200) {
                // 成功响应，获取响应内容
                return EntityUtils.toString(response.getEntity(), "UTF-8");
            } else {
                // 错误响应
                throw new IOException("HTTP request failed with status code: " + statusCode);
            }
        } finally {
            // 释放资源
            httpGet.releaseConnection();
        }
    }
}