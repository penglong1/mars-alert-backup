package com.mars.util;

import net.sf.json.JSONObject;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
@Service
public class WorkFlow {

    public String callDifyWorkflow(String workflowId,String token, JSONObject params) throws Exception {
        String requestUrl = "https://dify-ts.qiniu.io/v1/workflows/" + workflowId + "/run";

        // 构建请求体
        JSONObject requestBody = new JSONObject();
        JSONObject input = new JSONObject();
        input.put("input","\""+params.toString()+"\"");
        requestBody.put("inputs", input);
        requestBody.put("user", "mars-alert");
        String jsonBody = requestBody.toString();
        System.out.println(jsonBody);

        CloseableHttpClient httpClient = null;
        CloseableHttpResponse response = null;
        try {
            // 创建HttpClient实例
            httpClient = HttpClients.createDefault();
            HttpPost httpPost = new HttpPost(requestUrl);

            // 设置请求头
            httpPost.setHeader("Authorization", "Bearer " + token);
            httpPost.setHeader("Content-Type", "application/json; charset=UTF-8");

            // 设置请求体（指定UTF-8编码）
            StringEntity requestEntity = new StringEntity(jsonBody, StandardCharsets.UTF_8);
            requestEntity.setContentEncoding("UTF-8");
            httpPost.setEntity(requestEntity);

            // 执行请求
            response = httpClient.execute(httpPost);

            // 获取响应状态和内容
            int statusCode = response.getStatusLine().getStatusCode();
            String responseBody = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);

            // 校验响应状态
            if (statusCode >= 200 && statusCode < 300) {
                return responseBody;
            } else {
                throw new RuntimeException(
                        "调用失败，状态码：" + statusCode + "，响应：" + responseBody
                );
            }
        } finally {
            // 关闭资源（JDK1.8 需手动关闭，避免资源泄漏）
            if (response != null) {
                try {
                    response.close();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }


}