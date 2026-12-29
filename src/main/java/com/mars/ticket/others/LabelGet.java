package com.mars.ticket.others;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.gson.JsonObject;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import net.sf.json.JSONSerializer;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.DefaultHttpClient;
import org.apache.http.util.EntityUtils;
import org.slf4j.LoggerFactory;


import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * type: 0 自动识别lbel 1 自动识别类型
 */
public class LabelGet {



    public static String getGptResponse(String content,String product,String type) throws IOException {
        // 固定参数和URL
        final String apiUrl = "https://fastai.qiniu.io/api/v1/chat/completions";

        String authToken = "";
        if("0".equalsIgnoreCase(type)){
            //label分类
            authToken = "fastgpt-dHoR49d0Dt5kJvdlQa7A9bh8TfniFpfitqOciIfEmFJ2Xs6t7SSKE8iUHY";
        }else  if("1".equalsIgnoreCase(type)){
            //工单类型分类
            authToken = "fastgpt-os2L4bmIeddRO7rFE131fLPb7SYCiW5xpgHxJhQc9UrzwiJsumI8uQ4Sb5pH";
        }else  if("2".equalsIgnoreCase(type)){
            //产线分类
            authToken = "fastgpt-eKJ0vk51O6nhwBNWMzVB67pEizJxg7wQABBGk9MLdF5PbEVSpdTHPoBL";
        }else  if("3".equalsIgnoreCase(type)){
            //情绪判断
            authToken = "fastgpt-q6YuA3l8m5u38zqoDxGDltpgz2ijU3EJBqRCBdrbJunKrQb93wbuH1TiOa";
        }else  if("4".equalsIgnoreCase(type)){
            //需求分类
            authToken = "fastgpt-oYHzH4J1zRs8G8HzuiAPtGkrKFLGQ1afRRbOQzIioJIH3m2e35ZraunE0J8e";
        }
        content =  content.replaceAll("\"","''");

        JSONObject requestBody = new JSONObject();
        requestBody.put("stream",  false);
        requestBody.put("detail",  false);
        if("3".equalsIgnoreCase(type)){
            JSONObject variables= new JSONObject();
            variables.put("extract_type","extract_account_sentiment");
            requestBody.put("variables",  variables);
        }else if("4".equalsIgnoreCase(type)){
            JSONObject variables= new JSONObject();
            variables.put("product",product);
            requestBody.put("variables",  variables);
        }
        JSONArray messages = new JSONArray();
        JSONObject message = new JSONObject();
        message.put("role",  "user");
        message.put("content",  content);

        messages.add(message);

        requestBody.put("messages",  messages);


        // ============= 打印请求信息 =============
        System.out.println("\n============  HTTP 请求信息 ============");
        System.out.println(" 请求URL: " + apiUrl);
        System.out.println(" 请求方法: POST");
        System.out.println(" 请求头:");
        System.out.println("   Content-Type: application/json");
        System.out.println("   Authorization: Bearer " + authToken);
        System.out.println(" 请求体:\n" + requestBody.toString(2));  // 格式化输出
        System.out.println("======================================\n");
        // ============= 请求信息打印结束 =============
        // 发送HTTP请求
        HttpURLConnection conn = (HttpURLConnection) new URL(apiUrl).openConnection();
        conn.setRequestMethod("POST");
        conn.setRequestProperty("Content-Type",  "application/json");
        conn.setRequestProperty("Authorization",  "Bearer " + authToken);
        conn.setReadTimeout(100000);
        conn.setDoOutput(true);

        try (OutputStream os = conn.getOutputStream())  {
            byte[] input = requestBody.toString().getBytes("utf-8");
            os.write(input,  0, input.length);
        }



        // ============= 打印响应头（兼容 Java 1.8） =============
        System.out.println("\n============  HTTP 响应头信息 ============");

        // 获取响应码和状态信息
        int responseCode = conn.getResponseCode();
        String responseMessage = conn.getResponseMessage();
        System.out.println("HTTP  Status: " + responseCode + " " + responseMessage);

        // 获取并打印所有响应头
        Map<String, List<String>> headerFields = conn.getHeaderFields();
        for (Map.Entry<String, List<String>> entry : headerFields.entrySet())  {
            String headerName = entry.getKey();
            // 处理状态行（key 为 null 的情况）
            if (headerName == null) {
                headerName = "Status-Line";
            }

            List<String> values = entry.getValue();
            // 手动拼接多值头字段
            StringBuilder valueBuilder = new StringBuilder();
            for (int i = 0; i < values.size();  i++) {
                valueBuilder.append(values.get(i));
                if (i < values.size()  - 1) {
                    valueBuilder.append(",  ");
                }
            }

            System.out.printf("%-25s:  %s\n", headerName, valueBuilder.toString());
        }
        System.out.println("=======================================\n");
        // ============= 响应头打印结束 =============


        // 处理响应
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(conn.getInputStream(),  "utf-8"))) {
            StringBuilder response = new StringBuilder();
            String line;
            while ((line = br.readLine())  != null) {
                response.append(line.trim());
            }

            // 解析目标字段
            JSONObject jsonResponse =  JSONObject.fromObject(response.toString());
            JSONArray choices = jsonResponse.getJSONArray("choices");
            if (choices.size()  > 0) {
                System.out.println("返回值是:"+choices.getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content").trim());
                return choices.getJSONObject(0)
                        .getJSONObject("message")
                        .getString("content").trim();
            }
        } finally {
            conn.disconnect();
        }
        return null;
    }

    // 示例调用
    public static void main(String[] args) {
        try {
            getGptResponse("存储能做一个智能分层的能力不，对访问量不大的存储自动转成低频","对象存储","0");
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }
}