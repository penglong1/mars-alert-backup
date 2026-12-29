package com.mars.dataCollection;

import com.mars.util.MarsUtil;
import com.qiniu.http.Client;
import com.qiniu.http.Response;
import com.qiniu.util.Auth;
import com.qiniu.util.StringMap;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.HttpHeaders;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.DefaultHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

public class Fusion {


    public static void main(String[] args) {
        System.out.println(get302ScheduleResultTimeline("upos-sz-302kodo.bilivideo.com","2025-07-08 09:25:00","2025-07-08 09:30:00","5min","status_code"));
    }


    /**
     * 发送 HTTP GET 请求，使用指定的 uid，其他参数写死。
     *
     * @param uid 用户的 uid
     * @return 服务器响应内容
     * @throws Exception 任何可能的异常
     */
    public static String getDomainsByUid(String uid) throws Exception {

        Client client = new Client();
        StringBuffer resultBuiler = new StringBuffer();
        Auth auth = Auth.create(MarsUtil.getPropertiesValue("parmas.Fusion.admin.ak"), MarsUtil.getPropertiesValue("parmas.Fusion.admin.sk"));
        String urlString = "http://api.qiniu.com/admin/domainsearch?size=10000&uid=" + uid;
        Response r = null;
        StringMap headers = auth.authorizationV2(urlString, "GET", null, Client.FormMime);
        headers.put("account", "ts@qiniu.com");


        URL url = new URL(urlString);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        try {
            // 设置请求方法
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(5000);

            // 设置请求头
            String userHeader = "{\"isAdmin\":false,\"uid\":" + uid + "}";
            connection.setRequestProperty("account", "ts@qiniu.com");
            connection.setRequestProperty("Content-type", "application/x-www-form-urlencoded");
            connection.setRequestProperty("Authorization", (String) headers.get("Authorization"));


            // 获取响应码
            int responseCode = connection.getResponseCode();
            if (responseCode == HttpURLConnection.HTTP_OK) {
                InputStream inputStream = connection.getInputStream();
                InputStreamReader reader = new InputStreamReader(inputStream);
                BufferedReader bufferedReader = new BufferedReader(reader);
                StringBuilder stringBuilder = new StringBuilder();
                String line;
                String result = "";
                while ((line = bufferedReader.readLine()) != null) {
                    stringBuilder.append(line);
                }
                result = stringBuilder.toString();
                JSONObject jsonObject = JSONObject.fromObject(result);


                JSONArray domainsArray = jsonObject.getJSONArray("domains");
                for (int i = 0; i < domainsArray.size(); i++) {
                    JSONObject domainObject = domainsArray.getJSONObject(i);
                    String name = domainObject.getString("name");
                    if (i > 0) {
                        resultBuiler.append(",");
                    }
                    resultBuiler.append(name);
                }

            } else {
                throw new Exception("请求失败，响应码: " + responseCode);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println(resultBuiler.toString());
        return resultBuiler.toString();

    }

    /**
     * 302调度中心时序指标
     * 302调度成功率：cnt_302 / cnt_sch_302，过滤掉 cnt_sch_302 = 0 的情况，cnt_sch_302 为 0 说明没调度，自然无需输出调度成功率。
     * 302调度率： cnt_sch_302 / cnt_sch_total
     */
    public static String get302ScheduleMetricsTimeline(String domainsStr, String start, String end, String freq,String dimension) {
        System.out.println(domainsStr + "|" + start + "|" + end + "|" + freq);
        String url =  "http://defy.qiniuapi.com/v1/stat/ecdn/schedule_metrics_timeline";
        // 构造请求体
        JSONObject object = new JSONObject();
        object.put("from", start);
        object.put("to", end);
        object.put("g", freq);

        String[] dimensionArr = dimension.split(",");
        JSONArray dimensionJArr = new JSONArray();
        for(String dimensionStr : dimensionArr){
            dimensionJArr.add(dimensionStr);
        }
        object.put("dimension", dimensionJArr);

        String[] domainsArr = domainsStr.split(",");
        JSONArray domains = new JSONArray();
        for (String domain : domainsArr) {
            domains.add(domain);
        }
        object.put("domain", domains);

        // 打印请求体JSON
        System.out.println("Request Body: " + object.toString());
        String responseBody = "";

        // 使用HttpClient发送POST请求
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost post = new HttpPost(url);

            // 设置请求超时时间
            RequestConfig requestConfig = RequestConfig.custom()
                    .setConnectTimeout(5000)
                    .setSocketTimeout(5000)
                    .build();
            post.setConfig(requestConfig);

            // 设置请求头
            post.setHeader("Content-Type", "application/json");

            // 设置请求体
            StringEntity entity = new StringEntity(object.toString(), "UTF-8");
            post.setEntity(entity);

            // 执行请求并获取响应
            try (CloseableHttpResponse response = httpClient.execute(post)) {
                responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return responseBody;
    }

    /**
     * 302调度中心汇总指标
     */
    public static String get302ScheduleResultTimeline(String domainsStr, String start, String end, String freq,String dimension) {
        System.out.println(domainsStr + "|" + start + "|" + end + "|" + freq);
        String url =  "http://defy.qiniuapi.com/v1/stat/ecdn/schedule_result_timeline";
        // 构造请求体
        JSONObject object = new JSONObject();
        object.put("from", start);
        object.put("to", end);
        object.put("g", freq);

        String[] dimensionArr = dimension.split(",");
        JSONArray dimensionJArr = new JSONArray();
        for(String dimensionStr : dimensionArr){
            dimensionJArr.add(dimensionStr);
        }
        object.put("dimension", dimensionJArr);

        String[] domainsArr = domainsStr.split(",");
        JSONArray domains = new JSONArray();
        for (String domain : domainsArr) {
            domains.add(domain);
        }
        object.put("domain", domains);

        // 打印请求体JSON
        System.out.println("Request Body: " + object.toString());
        String responseBody = "";

        // 使用HttpClient发送POST请求
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost post = new HttpPost(url);

            // 设置请求超时时间
            RequestConfig requestConfig = RequestConfig.custom()
                    .setConnectTimeout(5000)
                    .setSocketTimeout(5000)
                    .build();
            post.setConfig(requestConfig);

            // 设置请求头
            post.setHeader("Content-Type", "application/json");

            // 设置请求体
            StringEntity entity = new StringEntity(object.toString(), "UTF-8");
            post.setEntity(entity);

            // 执行请求并获取响应
            try (CloseableHttpResponse response = httpClient.execute(post)) {
                responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return responseBody;
    }


    /**
     * 302回源数据
     */
    public static String getSrcBandwidthRateFor302(String domainsStr, String start, String end, String freq) {
        String url = "http://defy.qiniuapi.com/v1/stat/ecdn/edge_src_timeline";

        /**
         *
         * curl -XPOST -H "Content-type: application/json" -d
         * '{"from": "2024-12-02 14:00:00","to": "2024-12-02 15:00:00", "g": "5min", "domain": ["sns-video-exp1-qn.xhscdn.com"], "client_country": "中国"}'
         * http://defy.qiniuapi.com/v1/stat/ecdn/edge_src_timeline | jq .
         */
        // 构造请求体
        JSONObject object = new JSONObject();
        object.put("from", start);
        object.put("to", end);
        object.put("g", freq);
        String[] domainsArr = domainsStr.split(",");
        JSONArray domains = new JSONArray();
        for (String domain : domainsArr) {
            domains.add(domain);
        }
        object.put("domain", domains);
        JSONArray dimensions = new JSONArray();
        object.put("client_country", "中国");

        // 打印请求体 JSON
        System.out.println("Request Body: " + object.toString());
        String responseBody = "";
        // 生成鉴权 Token（假设你有相关的鉴权逻辑，比如生成签名）

        // 使用 HttpClient 发送 POST 请求
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            HttpPost post = new HttpPost(url);

            // 设置请求超时时间
            RequestConfig requestConfig = RequestConfig.custom()
                    .setConnectTimeout(5000)
                    .setSocketTimeout(5000)
                    .build();
            post.setConfig(requestConfig);
            // 设置请求头
            post.setHeader(HttpHeaders.CONTENT_TYPE, "application/json");

            // 设置请求体
            StringEntity entity = new StringEntity(object.toString(), "UTF-8");
            post.setEntity(entity);

            // 执行请求并获取响应
            try (CloseableHttpResponse response = httpClient.execute(post)) {
                responseBody = EntityUtils.toString(response.getEntity(), "UTF-8");

            }
        } catch (IOException e) {
            e.printStackTrace();
        }
        return responseBody;

    }

    /**
     * 融合基础时序指标
     */
    public static String getCdnScheduleMetricsTimeline(String domain,String from, String to, String g, String dimension) {
        HttpClient httpClient = new DefaultHttpClient();
        String url = "http://defy.qiniuapi.com/v1/stat/cdn/analyze_domain_metrics_timeline";
        String result = "";

        HttpPost httpPost = new HttpPost(url);
        httpPost.setHeader("Content-type", "application/json");
        JSONObject jsonParam = new JSONObject();
        jsonParam.put("from", from);
        jsonParam.put("to", to);
        String[] domains = domain.split(",");
        JSONArray domainArr = new JSONArray();
        for (String domainStr : domains) {
            domainArr.add(domainStr);
        }
        jsonParam.put("domain", domainArr);
        jsonParam.put("g", g);
        JSONArray dimensionArr = new JSONArray();
        String[] dimensions = dimension.split(",");
        for (String dimensionStr : dimensions) {
            dimensionArr.add(dimensionStr);
        }
        jsonParam.put("dimension", dimensionArr);
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        try {
            HttpResponse r = httpClient.execute(httpPost);
            JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
            result = obj.toString();
            //System.out.println(result);
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            return result;
        }
    }


    public static String getCdnEdgeMetricsSummary (String domain,String from, String to, String g,  String dimension) {
        HttpClient httpClient = new DefaultHttpClient();
        String url = "http://defy.qiniuapi.com/v1/stat/cdn/analyze_domain_metrics";
        String result = "";

        HttpPost httpPost = new HttpPost(url);
        httpPost.setHeader("Content-type", "application/json");
        JSONObject jsonParam = new JSONObject();
        jsonParam.put("from", from);
        jsonParam.put("to", to);

        // Add domains to JSON
        String[] domains = domain.split(",");
        JSONArray domainArr = new JSONArray();
        for (String domainStr : domains) {
            domainArr.add(domainStr);
        }
        jsonParam.put("domain", domainArr);

        // Add dimensions to JSON if provided
        if (dimension != null && !dimension.isEmpty()) {
            String[] dimensions = dimension.split(",");
            JSONArray dimensionArr = new JSONArray();
            for (String dimensionStr : dimensions) {
                dimensionArr.add(dimensionStr);
            }
            jsonParam.put("dimension", dimensionArr);
        }

        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");
        httpPost.setEntity(entity);

        try {
            HttpResponse response = httpClient.execute(httpPost);
            JSONObject responseObject = JSONObject.fromObject(EntityUtils.toString(response.getEntity(), "UTF-8"));
            result = responseObject.toString();
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            return result;
        }
    }

}
