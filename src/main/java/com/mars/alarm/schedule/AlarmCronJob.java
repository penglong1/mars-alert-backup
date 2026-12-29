package com.mars.alarm.schedule;

import com.mars.alarm.dao.AlarmDao;
import com.mars.alarm.dao.CdnProviderDao;
import com.mars.alarm.entity.Alarm;
import com.mars.alarm.service.CdnProviderService;
import com.mars.alarmmessage.schedule.AlarmMessageCronJob;
import com.mars.dataCollection.Fusion;
import com.mars.tools.VmsTool;
import com.mars.tools.WechatTool;
import com.mars.util.ConstValues;
import com.mars.util.MarsUtil;
import com.qiniu.common.QiniuException;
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
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.SimpleDateFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

@Component
@EnableAsync
public class AlarmCronJob {

    public static void main(String[] args) {
        try {
            System.out.println(get302ScheduleResultTimeline("调度率","upos-sz-302kodo.bilivideo.com","2025-07-02 15:00" ,"2025-07-02 16:00","5min"));
              } catch (Exception e) {
            e.printStackTrace();
        }
    }


    @Autowired
    AlarmDao alarmDao;

    @Autowired
    private CdnProviderDao cdnProviderDao;

    @Autowired
    private CdnProviderService cdnProviderService;

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    @Async
    @Scheduled(cron = "0 */5 * * * *")
    // @Scheduled(cron = "0 * * * * ?")
    public void AlarmCronJob() {
        try {
            // 创建一个固定大小为10的线程池
            ExecutorService executorService = Executors.newFixedThreadPool(10);

            // 获取所有需要报警的信息列表，这里假设alarmDao的getAllNeedAlarm方法返回List<Alarm>类型的数据
            List<Alarm> alarms = alarmDao.getAllNeedAlarm();

            // 循环向线程池提交任务，每个任务是调用AlarmCronJob的sendMessageFromAlarm方法处理一个报警信息
            for (final Alarm alarm : alarms) {
                executorService.submit(new Runnable() {
                    @Override
                    public void run() {
                        AlarmCronJob sender = new AlarmCronJob();
                        sender.sendMessageFromAlarm(alarm, alarmDao,cdnProviderService);
                    }
                });
            }

            // 关闭线程池，等待所有任务执行完毕
            executorService.shutdown();
            executorService.awaitTermination(Long.MAX_VALUE, TimeUnit.SECONDS);
            logger.info("所有报警任务执行完毕");
        } catch (Exception e) {
            logger.info("AlarmCronJob Error:");
            e.printStackTrace();
        }
    }

    /*
   频次：天
   区间范围：月初到昨天
   302日95月平均带宽+各兜底厂商带宽峰值算数加和-uid下域名共峰峰值
    */
    //字节定制化成本观察告警
    @Async
    @Scheduled(cron = "0 0 * * * ?")
    public  void zijieForTaoAlarm() {
        try {
            //先算出到目前为止302每天的日95封，算出平均值
            Date now = new Date(); // 2025-04-06 22:08
            SimpleDateFormat dayFormat = new SimpleDateFormat("dd");
            SimpleDateFormat outputFormat = new SimpleDateFormat("yyyy-MM-dd");
            SimpleDateFormat outputFormat1 = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

            //当前时间
            String currentTime = outputFormat1.format(now);

            //当前day
            String today = outputFormat.format(now);

            //根据uid获取域名
            String domains = getDomainsByUid("1383004790");
            //String domains = "v18-daily-a.douyinvod.com,v18-lite-daily-a.douyinvod.com,v18-daily-coldb.douyinvod.com";


            JSONObject daysDataForProviders = JSONObject.fromObject(AlarmMessageCronJob.cdnEdgeMetricsSummary(today + " 00:00:00", today + " 23:59:59", "day", domains, "cdn_provider"));
            JSONObject daysDataForAll = JSONObject.fromObject(AlarmMessageCronJob.cdnEdgeMetricsSummary(today + " 00:00:00", today + " 23:59:59", "day", domains, ""));


            double daysPeakSummaryForProviders = 0;
            double uidSummaryData = 0;

            JSONArray daysDataForProvidersArr = daysDataForProviders.getJSONObject("data").getJSONArray("domain_metrics");
            for (Object dayData : daysDataForProvidersArr) {
                JSONObject readableDayData = (JSONObject) dayData;
                daysPeakSummaryForProviders += readableDayData.getDouble("bw_peak95");

            }

            JSONArray daysDataForAllArr = daysDataForAll.getJSONObject("data").getJSONArray("domain_metrics");
            for (Object dayData : daysDataForAllArr) {
                JSONObject readableDayData = (JSONObject) dayData;
                uidSummaryData += readableDayData.getDouble("bw_peak95");

            }


            System.out.println(daysPeakSummaryForProviders);
            System.out.println(uidSummaryData);

            double diffRate = (daysPeakSummaryForProviders - uidSummaryData) / uidSummaryData;
            if (diffRate > 0.5) {
                String message = "**<font color='warning'>告警</font>** \n";
                message += " > ** 告警项：** 1383004790各厂商峰值带宽和与账号峰值差值比\n";
                message += " > ** 当前时间：**" + currentTime + "\n";
                message += " > ** (A)302当日95峰值+各cdn厂商当日95峰值：**" + AlarmMessageCronJob.convertBwToReadableUnit(daysPeakSummaryForProviders, 4) + "\n";
                message += " > ** (B)账号当日95峰值：**" + AlarmMessageCronJob.convertBwToReadableUnit(uidSummaryData, 4) + "\n";
                message += " > ** [(A-B)/B]差值比例：**" + convertToPercentage(diffRate) + " 大于百分之5\n";
                message += " > ** 关注人：** <@zhenghong> <@taochuntang>\n";
                WechatTool.sendMarkdownMessageToGroup(message, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=6c18b999-8b32-4c7b-940f-837b2f262105");
            }
            //System.out.println(message);
        } catch (Exception e) {
            e.printStackTrace();
        }


    }


    //@Async
    //@Scheduled(cron = "0 */5 * * * *")
    public void xiaohongshu() {

        try {
            String yestodayDataStr = getSrcBandwidth1("sns-video-exp1-qn.xhscdn.com", 1382900783, LocalDate.now().minusDays(1).toString());
            String todayDataStr = getSrcBandwidth1("sns-video-exp1-qn.xhscdn.com", 1382900783, LocalDate.now().toString());
            String newestSrcBandWidthAndTimestamp = todayBandwidthProcessor(todayDataStr);
            if (!"".equalsIgnoreCase(newestSrcBandWidthAndTimestamp)) {
                String[] values = newestSrcBandWidthAndTimestamp.split("@");
                String yesterdayBandwidth = yesterdayBandwidthProcessor(yestodayDataStr, Long.parseLong(values[0]));

                System.out.println("newestTodayTimestamp:" + values[0]);
                System.out.println("newestTodayBandWidth:" + values[1]);
                System.out.println("yestodayBandWidth:" + yesterdayBandwidth);
                double rateForCircle = (Double.parseDouble(values[1]) - Double.parseDouble(yesterdayBandwidth)) / Double.parseDouble(yesterdayBandwidth);

                //环比告警
                if (rateForCircle > 0.2) {
                    LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(Long.parseLong(values[0])), ZoneId.systemDefault());
                    DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
                    String formattedDate = dateTime.format(formatter);
                    String message = "**<font color='warning'>回源带宽告警</font>** \n";
                    message += "> **当前时间： **" + formattedDate + "\n";
                    message += "> **当前回源带宽对比前一天的环比值增加： **" + convertToPercentage(rateForCircle) + "\n";
                    message += "> **当前回源带宽：**" + convertBwToReadableUnit(Double.parseDouble(values[1])) + "\n";
                    message += "> ** 昨天回源带宽：**" + convertBwToReadableUnit(Double.parseDouble(yesterdayBandwidth)) + "\n";
                    //WechatTool.sendMarkdownMessageToGroup(message, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=923cdbfb-e7a5-4481-bb9f-8911ed69bdcd");
                }
                Date fromDateTimestamp = new Date(Long.parseLong(values[0]) * 1000L);
                Date toDateTimestamp = new Date((Long.parseLong(values[0]) + 300) * 1000L);
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
                String from = sdf.format(fromDateTimestamp);
                String to = sdf.format(toDateTimestamp);

                String bandwidthData = cdnAnalysisData(from, to, "5min", "sns-video-exp1-qn.xhscdn.com", "domain");
                JSONObject bandwidthDataObj = JSONObject.fromObject(bandwidthData);
                JSONObject domain_metrics = (JSONObject) bandwidthDataObj.getJSONObject("data").getJSONArray("domain_metrics").get(0);
                double bw = domain_metrics.getDouble("bw");
                double rate = Double.parseDouble(values[1]) / bw;
                if (rate > 0.22) {
                    LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(Long.parseLong(values[0])), ZoneId.systemDefault());
                    DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
                    String formattedDate = dateTime.format(formatter);
                    String message = "**<font color='warning'>回源率告警</font>** \n";
                    message += "> **当前时间： **" + formattedDate + "\n";
                    message += "> **当前回源率： **" + convertToPercentage(rate) + "\n";
                    message += "> **当前回源带宽：**" + convertBwToReadableUnit(Double.parseDouble(values[1])) + "\n";
                    WechatTool.sendMarkdownMessageToGroup(message, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=923cdbfb-e7a5-4481-bb9f-8911ed69bdcd");
                    //电话给到叶苓
                    VmsTool.singleCallByTts("小红书告警","15201822316");
                    //电话到李敏
                    VmsTool.singleCallByTts("小红书告警","15601625696");
                }

            }

        } catch (Exception e) {
            logger.info("AlarmCronJob Error:");
            e.printStackTrace();
        }

    }

    //定时更新cdn厂商的信息
    @Async
    @Scheduled(cron = "0 0 8,12,17 * * *")
    public void getCdnProviders() {
        try {
            logger.info("[cdnProvider/get] in");
            //1.从接口拉取数据
            Auth auth = Auth.create(MarsUtil.getPropertiesValue("parmas.Fusion.admin.ak"), MarsUtil.getPropertiesValue("parmas.Fusion.admin.sk"));
            String url = "http://api.qiniu.com/admin/cdn/account/brief";
            Client client = new Client();
            StringMap headers = auth.authorization(url);
            headers.put("account", "ts@qiniu.com");
            Response response = client.get(url, headers);
            logger.info("[cdnProvider from fusion statusCode : {}]", response.statusCode);
            if (!response.isOK()) {
                return;
            }
            String bodyString = response.bodyString();
            logger.info("[cdnProvider/get] bodyString:{}", bodyString);
            JSONObject bodyObj = JSONObject.fromObject(bodyString);
            if (bodyObj.isEmpty()) {
                return;
            }
            JSONArray list = bodyObj.getJSONArray("list");
            if (list.isEmpty()) {
                return;
            }
            //2.定时更新，删除数据库之前的数据
            cdnProviderDao.deleteCdnProvider();
            //3.批量插入数据
            // 转换为 List<Object[]>
            List<Object[]> result = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                JSONObject item = list.getJSONObject(i);
                Object[] arr = new Object[]{
                        item.getString("cdn"),
                        item.getString("account"),
                        item.getString("name"),
                        item.getString("geoCover"),
                        1
                };
                result.add(arr);
            }
            cdnProviderDao.batchInsertCdnProvider(result);
            logger.info("[cdnProvider from fusion save success]");
        } catch (Exception e) {
            logger.info("[cdnProvider/get] fail");
            throw new RuntimeException(e);
        }

    }

    public static String get302ScheduleResultTimeline(String type, String domainsStr, String start, String end, String freq) {
        System.out.println(domainsStr + "|" + start + "|" + end + "|" + freq);
        String url = "";
        if (type.equalsIgnoreCase("调度率")) {
            url = "http://defy.qiniuapi.com/v1/stat/ecdn/schedule_metrics_timeline";
        } else {
            url = "http://defy.qiniuapi.com/v1/stat/ecdn/schedule_result_timeline";
        }
        // 构造请求体
        JSONObject object = new JSONObject();
        object.put("from", start);
        object.put("to", end);
        object.put("g", freq);

        JSONArray dimension = new JSONArray();
        dimension.add("domain");
        object.put("dimension", dimension);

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

    private static String scheduleRate() {
        return "";
    }

    private static String getSrcBandwidth1(String domain, int uid, String date) throws Exception {
        Client client = new Client();
        Auth auth = Auth.create(MarsUtil.getPropertiesValue("parmas.Fusion.admin.ak"), MarsUtil.getPropertiesValue("parmas.Fusion.admin.sk"));
        String url = "http://api.qiniu.com/v2/admin/domain/source/bandwidth";
        Response r = null;
        JSONObject object = new JSONObject();
        object.put("StartDate", date);
        object.put("EndDate", date);
        object.put("freq", "5min");
        object.put("uid", uid);
        JSONArray arr = new JSONArray();
        arr.add(domain);
        object.put("Domains", arr);
        System.out.println(object.toString());
        StringMap headers = auth.authorizationV2(url, "POST", object.toString().getBytes(), Client.JsonMime);
        headers.put("account", "ts@qiniu.com");
        try {
            r = client.post(url, object.toString().getBytes(), headers, Client.JsonMime);
            System.out.println(r.bodyString());
        } catch (QiniuException e) {
            e.printStackTrace();
        }

        return r.bodyString();
    }

    //小红书回源带宽方法
    private static String getSrcBandwidth(String domain, String uid, String date) throws Exception {
        String url = "http://fusiondomain_query.fusion.internal.qiniu.io/v1/domain/source/bandwidth";

        // 构造请求体
        JSONObject object = new JSONObject();
        object.put("startDate", date);
        object.put("endDate", date);
        object.put("freq", "5min");
        JSONArray domains = new JSONArray();
        domains.add("sns-video-exp1-qn.xhscdn.com");
        object.put("domains", domains);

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
            post.setHeader("user", "{\"account\":\"x\",\"uid\":" + uid + "}");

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

    public static String yesterdayBandwidthProcessor(String yesterdayJsonDataStr, Long newestTodayTimestamp) {
        // 解析昨天的 JSON 数据
        JSONObject yesterdayJsonData = JSONObject.fromObject(yesterdayJsonDataStr);
        JSONObject yesterdayData = yesterdayJsonData.getJSONObject("data");
        JSONArray yesterdayPoints = yesterdayData.getJSONArray("points");
        JSONArray yesterdayTraffic = yesterdayData.getJSONObject("bandwidth").getJSONArray("all");

        // 查找对应时间戳的带宽数据
        long correspondingBandwidth = 0;

        for (int i = 0; i < yesterdayPoints.size(); i++) {
            long timestamp = yesterdayPoints.getLong(i);

            // 如果找到对应时间戳，则获取带宽
            if (timestamp == newestTodayTimestamp - 86400) {
                correspondingBandwidth = yesterdayTraffic.getLong(i);
                break; // 找到后退出循环
            }
        }

        // 输出结果
        if (correspondingBandwidth != 0) {
            return Long.toString(correspondingBandwidth);
        } else {
            return "";
        }

    }


    public static String todayBandwidthProcessor(String jsonDataStr) {
        JSONObject jsonData = JSONObject.fromObject(jsonDataStr);
        JSONObject data = jsonData.getJSONObject("data");
        JSONArray points = data.getJSONArray("points");
        JSONArray traffic = data.getJSONObject("bandwidth").getJSONArray("all");

        // 获取当前时间戳
        long currentTime = System.currentTimeMillis() / 1000L;

        // 创建列表存储有效的带宽数据和时间戳
        List<Long> validBandwidths = new ArrayList<>();
        List<Long> validTimestamps = new ArrayList<>();

        // 遍历 points 和 traffic，过滤掉未来的时间并获取有效的带宽
        for (int i = 0; i < points.size(); i++) {
            long timestamp = points.getLong(i);
            long bandwidth = traffic.getLong(i);

            if (timestamp <= currentTime) {
                validTimestamps.add(timestamp);
                validBandwidths.add(bandwidth);
            } else {
                break; // 如果时间戳超过当前时间，停止处理
            }
        }

        // 查找倒数第二个有效带宽及其时间戳
        long validLatestBandwidth = 0;
        long validLatestTimestamp = 0;
        int count = 0;
        for (int i = validBandwidths.size() - 1; i >= 0; i--) {
            long bandwidth = validBandwidths.get(i);
            long timestamp = validTimestamps.get(i);

            if (bandwidth != 0) {
                if (count < 2) {
                    count++;
                } else {
                    validLatestBandwidth = bandwidth;
                    validLatestTimestamp = timestamp;
                    break; // 找到倒数有效带宽，退出循环
                }

            }
        }

        // 输出结果
        if (validLatestBandwidth != 0 && validLatestTimestamp != 0) {
            return validLatestTimestamp + "@" + validLatestBandwidth;

        } else {
            return "";
        }

    }


    //根据Alarm发送message
    public void sendMessageFromAlarm(Alarm alarm, AlarmDao alarmDao,CdnProviderService cdnProviderService) {
        try {
            logger.info("待处理告警项:" + alarm);
            String domains = "";
            String message = "";
            ConstValues constValues = new ConstValues();
            if ("1".equalsIgnoreCase(alarm.getUidOrDomainType())) {
                logger.info("开始根据uid获取域名:" + alarm.getUidOrDomainValue());
                String uids = alarm.getUidOrDomainValue();
                String[] uidsArr = uids.split(",");
                for (String uid : uidsArr) {
                    domains += getDomainsByUid(alarm.getUidOrDomainValue());

                }
                logger.info("根据uid拿到的域名是:" + domains);
            } else {
                domains = alarm.getUidOrDomainValue();
            }
            String dimension = "domain,";
            if (alarm.getRegion().toString().indexOf("全国") < 0) {
                dimension += "client_region,";
            }
            if (alarm.getIsp().toString().indexOf("所有") < 0 || alarm.getTemplate().toString().indexOf("三网比例") >= 0) {
                dimension += "client_isp,";
            }
            if (alarm.getProvider().toString().indexOf("所有") < 0) {
                dimension += "cdn_provider,";
            }


            /**
             * cnt_302: 真正调度到边缘节点请求数
             * cnt_sch_302: 发出调度到302请求数
             * cnt_sch_total: 调度总请求数
             */
            double cnt_302 = 0;
            double cnt_sch_302 = 0;
            double cnt_sch_total = 0;
            double cnt_sch_total2 = 0;
            String scheduleWindowStart = roundToNearestFive((System.currentTimeMillis() / 1000 - 3000) * 1000);
            String scheduleWindowEnd = roundToNearestFive((System.currentTimeMillis() / 1000 - 2700) * 1000);
            if (alarm.getProvider().toString().indexOf("qiniudcdn") >= 0 || alarm.getProvider().toString().indexOf("所有") >= 0) {
                //获取302调度数据指标时序json
                JSONObject dataFor302ScheduleSuccessResultTimeline = JSONObject.fromObject(get302ScheduleResultTimeline("调度成功率", domains, scheduleWindowStart, scheduleWindowEnd, "5min"));
                JSONArray schedule302SuccessMetrics = dataFor302ScheduleSuccessResultTimeline.getJSONObject("data").getJSONArray("metrics");

                JSONObject dataFor302ScheduleResultTimeline = JSONObject.fromObject(get302ScheduleResultTimeline("调度率", domains, roundToNearestFive((System.currentTimeMillis() / 1000 - 900) * 1000), roundToNearestFive((System.currentTimeMillis() / 1000 - 600) * 1000), "5min"));
                JSONArray schedule302Metrics = dataFor302ScheduleResultTimeline.getJSONObject("data").getJSONArray("metrics");

                logger.info("schedule302Metrics:" + schedule302Metrics);
                logger.info("time:" + roundToNearestFive((System.currentTimeMillis() / 1000 - 2700) * 1000));
                for (Object obj : schedule302SuccessMetrics) {
                    JSONObject metric = (JSONObject) obj;
                    cnt_302 += metric.getDouble("cnt_302");
                    cnt_sch_total += metric.getDouble("cnt_sch_total");
                }

                for (Object obj : schedule302SuccessMetrics) {
                    JSONObject metric = (JSONObject) obj;
                    cnt_sch_302 += metric.getDouble("cnt_sch_302");
                    cnt_sch_total2 += metric.getDouble("cnt_sch_total");
                }

            }

            //获取调度中心时序json
            double nonshedule302Count = 0;
            double all302sheduleCodeCount = 0;

            //获取自定义状态码的值列表
            Map<String, Double> selfScheduleDefineStatusCodeMap = new HashMap<String, Double>();
            if (alarm.getTemplate().toString().indexOf("自定义状态码比例") >= 0) {
                for (String obj : alarm.getTemplate()) {
                    JSONObject jsonObj = JSONObject.fromObject(obj);
                    if (jsonObj.getString("alarmType").equalsIgnoreCase("调度中心自定义状态码比例")) {
                        selfScheduleDefineStatusCodeMap.put(jsonObj.getString("selfDefinedStatusCode"), 0.0);
                    }
                }
            }
            if (alarm.getProvider().toString().indexOf("qiniudcdn") >= 0 || alarm.getProvider().toString().indexOf("所有") >= 0) {
                JSONObject dataFor302ScheduleResultTimeline = JSONObject.fromObject(Fusion.get302ScheduleResultTimeline(domains, scheduleWindowStart, scheduleWindowEnd, "5min","status_code"));
                JSONArray scheduleResultTimelineMetrics = dataFor302ScheduleResultTimeline.getJSONObject("data").getJSONArray("metrics");
                for (Object obj : scheduleResultTimelineMetrics) {
                    boolean regionGood = false;
                    boolean ispGood = false;
                    boolean providerGood = false;
                    JSONObject metric = (JSONObject) obj;

                    //维度跟metric是否对的上
                    if (alarm.getRegion().toString().indexOf("全国") >= 0) {
                        regionGood = true;
                    } else {
                        if (alarm.getRegion().toString().indexOf(metric.getString("client_region")) >= 0) {
                            regionGood = true;
                        }
                    }

                    if (alarm.getIsp().toString().indexOf("所有") >= 0) {
                        ispGood = true;
                    } else {
                        if (alarm.getIsp().toString().indexOf("其他运营商") >= 0) {
                            if (metric.getString("client_isp").indexOf("电信") < 0 && metric.getString("client_isp").indexOf("移动") < 0 && metric.getString("client_isp").indexOf("联通") < 0) {
                                ispGood = true;
                            }
                        }
                        if (alarm.getIsp().toString().indexOf(metric.getString("client_isp")) >= 0) {
                            ispGood = true;
                        }
                    }
                    if (alarm.getProvider().toString().indexOf("所有") >= 0) {
                        providerGood = true;
                    } else {
                        if (alarm.getProvider().toString().indexOf("qiniudcdn") >= 0) {
                            providerGood = true;
                        }
                    }


                    if (regionGood && ispGood && providerGood) {
                        all302sheduleCodeCount += metric.getDouble("cnt_sch_total");
                        String status_code = metric.getString("status_code");
                        if(!"302".equalsIgnoreCase(status_code)){
                            nonshedule302Count += metric.getDouble("cnt_sch_total");
                        }

                        for (Map.Entry<String, Double> entry : selfScheduleDefineStatusCodeMap.entrySet()) {
                            String key = entry.getKey();
                            Double value = entry.getValue();
                            if (metric.getString("status_code").equalsIgnoreCase(key)) {
                                value += metric.getDouble("cnt_sch_total");
                            }
                            selfScheduleDefineStatusCodeMap.put(key, value);
                        }

                    }
                }

            }


            ///////////////////////////
            //获取302回源数据指标时序json

            double edge302Flux = 0;
            double src302Flux = 0;
            //302特有时序值：302回源带宽，302分享率，302调度成功率
            if (alarm.getProvider().toString().indexOf("qiniudcdn") >= 0 || alarm.getProvider().toString().indexOf("所有") >= 0) {
                JSONObject dataFor302SrcBandwidthRate = JSONObject.fromObject(getSrcBandwidthRateFor302(domains, roundToNearestFive((System.currentTimeMillis() / 1000 - 900) * 1000), roundToNearestFive((System.currentTimeMillis() / 1000 - 600) * 1000), "5min"));
                JSONArray flux302Metrics = dataFor302SrcBandwidthRate.getJSONObject("data").getJSONArray("metrics");
                for (Object obj : flux302Metrics) {
                    boolean regionGood = false;
                    boolean ispGood = false;
                    boolean providerGood = false;
                    JSONObject metric = (JSONObject) obj;

                    //维度跟metric是否对的上
                    if (alarm.getRegion().toString().indexOf("全国") >= 0) {
                        regionGood = true;
                    } else {
                        if (alarm.getRegion().toString().indexOf(metric.getString("client_region")) >= 0) {
                            regionGood = true;
                        }
                    }

                    if (alarm.getIsp().toString().indexOf("所有") >= 0) {
                        ispGood = true;
                    } else {
                        if (alarm.getIsp().toString().indexOf("其他运营商") >= 0) {
                            if (metric.getString("client_isp").indexOf("电信") < 0 && metric.getString("client_isp").indexOf("移动") < 0 && metric.getString("client_isp").indexOf("联通") < 0) {
                                ispGood = true;
                            }
                        }
                        if (alarm.getIsp().toString().indexOf(metric.getString("client_isp")) >= 0) {
                            ispGood = true;
                        }
                    }
                    if (alarm.getProvider().toString().indexOf("所有") >= 0) {
                        providerGood = true;
                    } else {
                        if (alarm.getProvider().toString().indexOf("qiniudcdn") >= 0) {
                            providerGood = true;
                        }
                    }


                    if (regionGood && ispGood && providerGood) {
                        edge302Flux += metric.getDouble("flux_edge");
                        src302Flux += metric.getDouble("flux_src");
                    }
                }
            }
            //////////////////////////获取302回源数据结束
            if (alarm.getTemplate().toString().indexOf("状态码") >= 0) {
                dimension += "status_code,";
            }

            //传统cdn时序值
            JSONObject data = JSONObject.fromObject(cdnAnalysisData(roundToNearestFive((System.currentTimeMillis() / 1000 - 900) * 1000), roundToNearestFive((System.currentTimeMillis() / 1000 - 600) * 1000), "5min", domains, dimension));
            JSONArray metrics = data.getJSONObject("data").getJSONArray("domain_metrics");
            logger.info("metrics:" + metrics.toString());
            double sum_bw = 0;
            double sum_flux = 0;
            double sum_responsetime = 0;
            double sum_request = 0;
            double sum_fbt = 0;
            double sum_yidong_bw = 0;
            double sum_liantong_bw = 0;
            double sum_dianxin_bw = 0;
            double sum_200request = 0;
            double sum_300request = 0;
            double sum_400request = 0;
            double sum_500requset = 0;


            //获取自定义状态码的值列表
            Map<String, Double> selfDefineStatusCodeMap = new HashMap<String, Double>();
            if (alarm.getTemplate().toString().indexOf("自定义状态码比例") >= 0) {
                for (String obj : alarm.getTemplate()) {
                    JSONObject jsonObj = JSONObject.fromObject(obj);
                    if (jsonObj.getString("alarmType").equalsIgnoreCase("自定义状态码比例")) {
                        selfDefineStatusCodeMap.put(jsonObj.getString("selfDefinedStatusCode"), 0.0);
                    }
                }
            }


            for (Object obj : metrics) {
                boolean regionGood = false;
                boolean ispGood = false;
                boolean providerGood = false;
                JSONObject metric = (JSONObject) obj;

                //维度跟metric是否对的上
                if (alarm.getRegion().toString().indexOf("全国") >= 0) {
                    regionGood = true;
                } else {
                    if (alarm.getRegion().toString().indexOf(metric.getString("client_region")) >= 0) {
                        regionGood = true;
                    }
                }

                if (alarm.getIsp().toString().indexOf("所有") >= 0) {
                    ispGood = true;
                } else {
                    if (alarm.getIsp().toString().indexOf("其他运营商") >= 0) {
                        if (metric.getString("client_isp").indexOf("电信") < 0 && metric.getString("client_isp").indexOf("移动") < 0 && metric.getString("client_isp").indexOf("联通") < 0) {
                            ispGood = true;
                        }
                    }
                    if (alarm.getIsp().toString().indexOf(metric.getString("client_isp")) >= 0) {
                        ispGood = true;
                    }
                }
                if (alarm.getProvider().toString().indexOf("所有") >= 0) {
                    providerGood = true;
                } else {
                    if (alarm.getProvider().toString().indexOf(metric.getString("cdn_provider")) >= 0) {
                        providerGood = true;
                    }
                }


                if (regionGood && ispGood && providerGood) {
                    //获取满足要求的Metric数据到每个变量

                    sum_flux += metric.getDouble("flux");
                    sum_bw += metric.getDouble("bw");
                    sum_request += metric.getDouble("count");
                    sum_responsetime += metric.getDouble("response_time");
                    sum_fbt += metric.getDouble("first_byte_time");
                    if (alarm.getTemplate().toString().indexOf("三网比例") >= 0) {
                        if (metric.getString("client_isp").indexOf("电信") >= 0) {
                            sum_dianxin_bw += metric.getDouble("bw");
                        }
                        if (metric.getString("client_isp").indexOf("移动") >= 0) {
                            sum_yidong_bw += metric.getDouble("bw");
                        }
                        if (metric.getString("client_isp").indexOf("联通") >= 0) {
                            sum_liantong_bw += metric.getDouble("bw");
                        }

                    }
                    if (alarm.getTemplate().toString().indexOf("状态码") >= 0) {

                        if (metric.getString("status_code").startsWith("2")) {
                            sum_200request += metric.getDouble("count");
                        }
                        if (metric.getString("status_code").startsWith("3")) {
                            sum_300request += metric.getDouble("count");
                        }
                        if (metric.getString("status_code").startsWith("4")) {
                            sum_400request += metric.getDouble("count");
                        }
                        if (metric.getString("status_code").startsWith("5")) {
                            sum_500requset += metric.getDouble("count");
                        }

                        for (Map.Entry<String, Double> entry : selfDefineStatusCodeMap.entrySet()) {
                            String key = entry.getKey();
                            Double value = entry.getValue();
                            if (metric.getString("status_code").equalsIgnoreCase(key)) {
                                value += metric.getDouble("count");
                            }
                            selfDefineStatusCodeMap.put(key, value);
                        }
                    }

                }


            }
            ////////////////////////////////////获取cdn常用数据结束


            logger.info("sum_flux：" + sum_flux);
            logger.info("sum_bw：" + sum_bw);
            logger.info("sum_request：" + sum_request);
            logger.info("sum_responsetime：" + sum_responsetime);
            logger.info("sum_fbt：" + sum_fbt);
            logger.info("sum_yidong_bw：" + sum_yidong_bw);
            logger.info("sum_liantong_bw：" + sum_liantong_bw);
            logger.info("sum_dianxin_bw：" + sum_dianxin_bw);
            logger.info("sum_200request：" + sum_200request);
            logger.info("sum_300request：" + sum_300request);
            logger.info("sum_400request：" + sum_400request);
            logger.info("sum_500requset：" + sum_500requset);


            message = "**<font color='warning'>告警</font>** \n";
            if (!"".equalsIgnoreCase(alarm.getComment())) {
                message += " > **备注：**" + alarm.getComment() + "\n";
            }
            if (alarm.getUidOrDomainType().equalsIgnoreCase("1")) {
                message += " > **uid：**" + alarm.getUidOrDomainValue() + "\n";
            } else {
                message += " > **域名：**" + alarm.getUidOrDomainValue() + "\n";
            }
            if (metrics.size() > 0) {
                message += " > **时间：**" + ((JSONObject) metrics.get(0)).getString("time") + "\n";
            }
            message += " > **维度：**" + "地区：" + alarm.getRegion().toString().replace("[", "").replace("]", "") + "|运营商：" + alarm.getIsp().toString().replace("[", "").replace("]", "") + "|厂商：" + cdnProviderService.getNamesFromProviderMap(alarm.getProvider().toString()) + "\n";

            boolean needSend = false;
            boolean hasConsecutiveRule = false;
            boolean repeatedNotification = false;
            String firstTriggeredAt = "";
            for (int templateIndex = 0; templateIndex < alarm.getTemplate().size(); templateIndex++) {
                JSONObject jsonObj = JSONObject.fromObject(alarm.getTemplate().get(templateIndex));
                if (jsonObj.optInt("consecutiveCount", 1) > 1 || jsonObj.optInt("repeatAlertHours", 0) > 0) {
                    hasConsecutiveRule = true;
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("带宽")) {
                    if (matchesConsecutively(jsonObj, compare(sum_bw, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前带宽 " + convertBwToReadableUnit(sum_bw) + " " + jsonObj.getString("biggerOrLess") + convertBwToReadableUnit(jsonObj.getDouble("alarmValue")) + "\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("下载速度")) {
                    if (matchesConsecutively(jsonObj, compare(sum_flux / sum_responsetime * 1000, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前速度 " + convertSpeedToReadableUnit(sum_flux / sum_responsetime * 1000) + " " + jsonObj.getString("biggerOrLess") + convertSpeedToReadableUnit(jsonObj.getDouble("alarmValue")) + "\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("首包时间")) {
                    if (matchesConsecutively(jsonObj, compare(sum_fbt / sum_request, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前首包时间 " + String.format("%.1f", sum_fbt / sum_request) + "ms " + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "ms\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("2xx状态码比例")) {
                    if (matchesConsecutively(jsonObj, compare(sum_200request / sum_request * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前2xx状态码比例 " + convertToPercentage(sum_200request / sum_request) + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("3xx状态码比例")) {
                    if (matchesConsecutively(jsonObj, compare(sum_300request / sum_request * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前3xx状态码比例 " + convertToPercentage(sum_300request / sum_request) + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("4xx状态码比例")) {
                    if (matchesConsecutively(jsonObj, compare(sum_400request / sum_request * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前4xx状态码比例 " + convertToPercentage(sum_400request / sum_request) + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("5xx状态码比例")) {
                    if (matchesConsecutively(jsonObj, compare(sum_500requset / sum_request * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前5xx状态码比例 " + convertToPercentage(sum_500requset / sum_request) + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("自定义状态码比例")) {

                    if (matchesConsecutively(jsonObj, compare(selfDefineStatusCodeMap.get(jsonObj.getString("selfDefinedStatusCode")) / sum_request * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前" + jsonObj.getString("selfDefinedStatusCode") + "状态码比例 " + convertToPercentage(selfDefineStatusCodeMap.get(jsonObj.getString("selfDefinedStatusCode")) / sum_request) + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("三网比例-电信带宽比例")) {
                    if (matchesConsecutively(jsonObj, compare(sum_dianxin_bw / sum_bw * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前电信带宽 " + convertBwToReadableUnit(sum_dianxin_bw) + " 比例：" + convertToPercentage(sum_dianxin_bw / sum_bw) + " " + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("三网比例-移动带宽比例")) {
                    if (matchesConsecutively(jsonObj, compare(sum_yidong_bw / sum_bw * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前移动带宽 " + convertBwToReadableUnit(sum_yidong_bw) + " 比例：" + convertToPercentage(sum_yidong_bw / sum_bw) + " " + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("三网比例-联通带宽比例")) {
                    if (matchesConsecutively(jsonObj, compare(sum_liantong_bw / sum_bw * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前联通带宽 " + convertBwToReadableUnit(sum_liantong_bw) + " 比例：" + convertToPercentage(sum_liantong_bw / sum_bw) + " " + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("302回源率")) {
                    if (matchesConsecutively(jsonObj, compare(src302Flux / edge302Flux * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前302回源率 " + convertToPercentage(src302Flux / edge302Flux) + " " + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }

                if (jsonObj.getString("alarmType").equalsIgnoreCase("302调度率")) {
                    if (cnt_sch_total == 0) {
                        matchesConsecutively(jsonObj, false);
                        message += " > **告警项：**" + "当前302调度率：当前302没有调度次数\n";
                    } else if (matchesConsecutively(jsonObj, compare(cnt_sch_302 / cnt_sch_total2 * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前302调度率：" + convertToPercentage(cnt_sch_302 / cnt_sch_total2) + " " + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.getString("alarmType").equalsIgnoreCase("302调度成功率")) {
                    if (cnt_sch_total == 0) {
                        matchesConsecutively(jsonObj, false);
                        message += " > **告警项：**" + "302调度成功率：当前302没有调度次数\n";
                    } else if (matchesConsecutively(jsonObj, compare(cnt_302 / cnt_sch_302 * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前302调度成功率(包含所有区域运营商，数据窗口：" + scheduleWindowStart + "～" + scheduleWindowEnd + ") " + convertToPercentage(cnt_302 / cnt_sch_302) + "（cnt_302/cnt_sch_302=" + formatMetricCount(cnt_302) + "/" + formatMetricCount(cnt_sch_302) + "）" + " " + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }

                if (jsonObj.getString("alarmType").equalsIgnoreCase("调度中心非302比例")) {
                    if (matchesConsecutively(jsonObj, compare( nonshedule302Count/ all302sheduleCodeCount * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "调度中心非302比例(当前数据包含所有区域运营商，时间：" + roundToNearestFive((System.currentTimeMillis() / 1000 - 3000) * 1000) + ") " + convertToPercentage(nonshedule302Count / all302sheduleCodeCount) + " " + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }

                if (jsonObj.getString("alarmType").equalsIgnoreCase("调度中心自定义状态码比例")) {
                    if (matchesConsecutively(jsonObj, compare( selfScheduleDefineStatusCodeMap.get(jsonObj.getString("selfDefinedStatusCode")) / all302sheduleCodeCount * 100, jsonObj.getDouble("alarmValue"), jsonObj.getString("biggerOrLess")))) {
                        needSend = true;
                        message += " > **告警项：**" + "当前调度中心"+ jsonObj.getString("selfDefinedStatusCode") + "状态码比例 (当前数据包含所有区域运营商，时间：" + roundToNearestFive((System.currentTimeMillis() / 1000 - 3000) * 1000) + ") "  + convertToPercentage(selfScheduleDefineStatusCodeMap.get(jsonObj.getString("selfDefinedStatusCode")) / all302sheduleCodeCount) + jsonObj.getString("biggerOrLess") + jsonObj.getDouble("alarmValue") + "%\n";
                    }
                }
                if (jsonObj.optBoolean("_repeatNotification", false)) {
                    repeatedNotification = true;
                    long firstTriggeredTimestamp = jsonObj.optLong("firstTriggeredAt", 0L);
                    if (firstTriggeredAt.isEmpty() && firstTriggeredTimestamp > 0) {
                        firstTriggeredAt = formatTimestamp(firstTriggeredTimestamp);
                    }
                }
                jsonObj.remove("_repeatNotification");
                alarm.getTemplate().set(templateIndex, jsonObj.toString());
            }
            if (hasConsecutiveRule) {
                alarmDao.updateAlarmTemplate(alarm.getAlarmId(), MarsUtil.listToJson(alarm.getTemplate()));
            }
            if (needSend) {
                String consecutiveRuleMessage = buildConsecutiveRuleMessage(alarm.getTemplate());
                if (!consecutiveRuleMessage.isEmpty()) {
                    message += " > **连续触发条件：**" + consecutiveRuleMessage + "\n";
                }
                if (repeatedNotification && !firstTriggeredAt.isEmpty()) {
                    message += " > **告警持续提醒：**首次触发时间：" + firstTriggeredAt + "\n";
                }
                if(alarm.getOncallPhones().size()>0){
                    for (String phone : alarm.getOncallPhones()) {
                        VmsTool.alarmCall(alarm.getComment(),phone);
                    }
                }
                WechatTool.sendMarkdownMessageToGroup(message, alarm.getRoboturl());
            }
        } catch (Exception e) {
            logger.error("单个任务报错");
            e.printStackTrace();
        }
    }

    //时序数据接口
    public static String cdnAnalysisData(String from, String to, String g, String domain, String dimension) {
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

    //根据uid获取域名列表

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

    //格式化比例数据
    public static String convertToPercentage(double value) {
        // 将小数转换为百分比，乘以100并保留一位小数
        return String.format("%.1f%%", value * 100);
    }

    //格式化下载速度数据
    public static String convertSpeedToReadableUnit(double speed) {
        if (Double.isNaN(speed)) {
            return "0";
        }
        // 定义单位
        final int unit = 1000; // 进制为1000

        if (speed < unit) {
            return String.format("%.1f B/s", speed); // 小于1000 B/s，直接返回B/s并保留1位小数
        }

        int exp = (int) (Math.log(speed) / Math.log(unit)); // 计算适合的单位
        char[] preUnits = {'K', 'M', 'G'}; // 单位前缀
        String unitPrefix = preUnits[exp - 1] + "B/s"; // 选择合适的单位前缀

        return String.format("%.1f %s", speed / Math.pow(unit, exp), unitPrefix); // 保留1位小数
    }

    // 格式化带宽值
    public static String convertBwToReadableUnit(double bps) {
        if (Double.isNaN(bps)) {
            return "0";
        }
        // 定义单位
        final int unit = 1000;

        if (bps < unit) {
            return String.format("%.1f bps", bps); // 小于1000 bps，直接返回bps并保留1位小数
        }

        int exp = (int) (Math.log(bps) / Math.log(unit)); // 计算适合的单位
        char[] preUnits = {'K', 'M', 'G', 'T'}; // 单位前缀，包括Kbps, Mbps, Gbps, Tbps

        // 选择合适的单位前缀，确保不会超出数组长度
        String unitPrefix;
        if (exp - 1 < preUnits.length) {
            unitPrefix = preUnits[exp - 1] + "bps";
        } else {
            unitPrefix = "Pbps"; // 超出Tbps的处理，假设到Pbps (Petabit per second)
        }

        return String.format("%.1f %s", bps / Math.pow(unit, exp), unitPrefix); // 保留1位小数
    }

    public static String roundToNearestFive(long timestamp) {
        // 将时间戳转换为LocalDateTime对象
        LocalDateTime time = LocalDateTime.ofInstant(Instant.ofEpochMilli(timestamp), ZoneId.systemDefault());

        // 获取当前的分钟数
        int minute = time.getMinute();
        // 计算最接近的5的倍数的分钟数
        int roundedMinute = (minute + 4) / 5 * 5;
        if (roundedMinute == 60) {
            // 增加一个小时，并将分钟数设置为0
            time = time.plusHours(1).withMinute(0);
        } else {
            time = time.withMinute(roundedMinute);
        }

        // 将秒和纳秒设置为0
        LocalDateTime roundedTime = time.truncatedTo(ChronoUnit.MINUTES);

        // 定义时间格式化器
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        // 格式化为字符串并返回
        return roundedTime.format(formatter);
    }

    public boolean compare(double caculateFromJson, double vaule, String compareFlag) {
        if (compareFlag.equalsIgnoreCase("大于") && caculateFromJson > vaule) {
            return true;
        }
        if (compareFlag.equalsIgnoreCase("小于") && caculateFromJson < vaule) {
            return true;
        }
        return false;
    }

    /**
     * Applies the optional consecutive-hit rule to one alarm item.
     * Existing items without consecutiveCount retain their old behavior and
     * notify on every scheduled run that matches the condition.
     */
    private boolean matchesConsecutively(JSONObject item, boolean conditionMatched) {
        int required = item.optInt("consecutiveCount", 1);
        int repeatAlertHours = item.optInt("repeatAlertHours", 0);
        if (required <= 1 && repeatAlertHours <= 0) {
            return conditionMatched;
        }

        int hitCount = conditionMatched ? item.optInt("consecutiveHitCount", 0) + 1 : 0;
        boolean alerted = item.optBoolean("consecutiveAlerted", false);
        item.put("consecutiveHitCount", hitCount);
        if (!conditionMatched) {
            item.put("consecutiveAlerted", false);
            item.remove("firstTriggeredAt");
            item.remove("lastNotifiedAt");
            item.remove("_repeatNotification");
            return false;
        }
        long now = System.currentTimeMillis();
        if (hitCount >= required && !alerted) {
            item.put("consecutiveAlerted", true);
            item.put("firstTriggeredAt", now);
            item.put("lastNotifiedAt", now);
            item.put("_repeatNotification", false);
            return true;
        }
        if (alerted && repeatAlertHours > 0) {
            long lastNotifiedAt = item.optLong("lastNotifiedAt", item.optLong("firstTriggeredAt", 0L));
            long repeatIntervalMillis = repeatAlertHours * 60L * 60L * 1000L;
            if (lastNotifiedAt <= 0 || now - lastNotifiedAt >= repeatIntervalMillis) {
                item.put("lastNotifiedAt", now);
                item.put("_repeatNotification", true);
                return true;
            }
        }
        return false;
    }

    private String formatMetricCount(double value) {
        return String.format("%.0f", value);
    }

    private String formatTimestamp(long timestamp) {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(timestamp));
    }

    private String buildConsecutiveRuleMessage(List<String> template) {
        StringBuilder result = new StringBuilder();
        for (String obj : template) {
            JSONObject item = JSONObject.fromObject(obj);
            int count = item.optInt("consecutiveCount", 1);
            if (count <= 1) {
                continue;
            }
            if (result.length() > 0) {
                result.append("；");
            }
            result.append(item.getString("alarmType"));
            if (item.containsKey("selfDefinedStatusCode") && !item.getString("selfDefinedStatusCode").isEmpty()) {
                result.append(item.getString("selfDefinedStatusCode"));
            }
            result.append(item.getString("biggerOrLess"));
            result.append(item.getDouble("alarmValue"));
            result.append(item.optString("alarmunit", ""));
            result.append("，连续").append(count).append("个数据点满足条件后触发");
            int repeatAlertHours = item.optInt("repeatAlertHours", 0);
            if (repeatAlertHours > 0) {
                result.append("，持续").append(repeatAlertHours).append("小时后重复通知");
            }
        }
        return result.toString();
    }


}
