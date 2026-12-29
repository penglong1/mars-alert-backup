package com.mars.alarmmessage.schedule;

import com.mars.alarm.schedule.AlarmCronJob;
import com.mars.alarm.service.CdnProviderService;
import com.mars.alarmmessage.dao.AlarmMessageDao;
import com.mars.alarmmessage.entity.AlarmMessage;
import com.mars.tools.WechatTool;
import com.mars.util.ConstValues;
import com.mars.util.MarsUtil;
import com.qiniu.http.Client;
import com.qiniu.http.Response;
import com.qiniu.util.Auth;
import com.qiniu.util.StringMap;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.DefaultHttpClient;
import org.apache.http.util.EntityUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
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
public class AlarmMessageCronJob {

    @Autowired
    AlarmMessageDao alarmMessageDao;
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());
    @Autowired
    private CdnProviderService cdnProviderService;

    public static void main(String[] args) {
        cdnEdgeMetricsSummary("2026-01-14 00:00:00", "2026-01-14 23:59:59","day","v5-se-qn-daily-cm.douyinvod.com","");
    }

    @Async
    @Scheduled(cron = "0 * * * * ?")
    public void AlarmMessageCronJob() {

        try {
            //获取需要通知的任务
            List<AlarmMessage> alarmMessages = alarmMessageDao.getAllNeedAlarmMessages();
            ExecutorService executorService = Executors.newFixedThreadPool(10);
            for (final AlarmMessage alarmMessage : alarmMessages) {
                executorService.submit(new Runnable() {
                    @Override
                    public void run() {
                        AlarmMessageCronJob sender = new AlarmMessageCronJob();
                        sender.sendMessageFromAlarmMessage(alarmMessage,alarmMessageDao,cdnProviderService);
                    }
                });
            }
            executorService.shutdown();
            executorService.awaitTermination(Long.MAX_VALUE, TimeUnit.SECONDS);

        } catch (Exception e) {
            logger.info("AlarmMessageCronJob Error:");
            e.printStackTrace();
        }


    }

    @Async
    @Scheduled(cron = "0 0 09 * * ?") // 每天早上9点执行
    public void executeDailySummaryTasks() {
        try {
            List<AlarmMessage> alarmMessages = alarmMessageDao.getAllNeedAlarmMessages();
            for (AlarmMessage alarmMessage : alarmMessages) {
                if ("2".equalsIgnoreCase(alarmMessage.getType())) {
                    //2、如果是日汇总任务
                    dailySummaryTask(alarmMessage);
                }
            }
        } catch (Exception e) {
            logger.error("Error in executeDailySummaryTasks:", e);
        }
    }

    // 每日数据内部群同步 add by hugo
    public void dailySummaryTask(AlarmMessage alarmMessage) {
        try {
            // Calculate the time range for the previous day
            LocalDateTime now = LocalDateTime.now();
            LocalDateTime startOfDay = now.minusDays(1).withHour(0).withMinute(0).withSecond(0);
            LocalDateTime endOfDay = now.minusDays(1).withHour(23).withMinute(59).withSecond(59);

            String from = startOfDay.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            String to = endOfDay.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

            // Use domains and dimensions from alarmMessage or predefined logic
            String domains = "";
            if ("1".equalsIgnoreCase(alarmMessage.getUidOrDomainType())) {
                String uids = alarmMessage.getUidOrDomainValue();
                System.out.println("hugo uids: " + uids);
                String[] uidsArr = uids.split(",");
                for (String uid : uidsArr) {
                    domains += getDomainsByUid(uid);
                }
            } else {
                domains = alarmMessage.getUidOrDomainValue();
            }

            System.out.println("hugo domains: " + domains);
            String dimension = "domain,status_code,hitmiss";

            // Fetch data
            JSONObject data = JSONObject.fromObject(cdnEdgeMetricsSummary(from, to, "day", domains, dimension));
//            System.out.println("hugo data: " + data);
            JSONArray metrics = data.getJSONObject("data").getJSONArray("domain_metrics");

            // Initialize summary variables
            double totalRequests = 0;
            double totalFlux = 0;
            double sum_200request = 0;
            double sum_300request = 0;
            double sum_400request = 0;
            double sum_500request = 0;
            double hitConnt = 0;
            double hitFlux = 0;

            // Process metrics
            for (Object obj : metrics) {
                JSONObject metric = (JSONObject) obj;
                totalRequests += metric.getDouble("count");
                totalFlux += metric.getDouble("flux");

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
                    sum_500request += metric.getDouble("count");
                }
                if (metric.getString("hitmiss").startsWith("HIT")) {
                    hitConnt += metric.getDouble("count");
                }
                if (metric.getString("hitmiss").startsWith("HIT")) {
                    hitFlux += metric.getDouble("flux");
                }
            }

            JSONObject data1 = JSONObject.fromObject(cdnEdgeMetricsSummary(from, to, "day", domains, "domain"));
            JSONArray metrics1 = data1.getJSONObject("data").getJSONArray("domain_metrics");
            double totalBandwidth = 0;
            for (Object obj : metrics1) {
                JSONObject metric1 = (JSONObject) obj;
                if (metric1.containsKey("domain") && metric1.getString("domain") != null) {
                    // 获取bw_peak值并累加到totalBandwidth
                    totalBandwidth += metric1.getDouble("bw_peak");
                }
            }

            // Construct the message
            String message = "**<font color='info'>每日数据通知</font>** \n";
            if (alarmMessage.getUidOrDomainType().equalsIgnoreCase("1")) {
                message += " > **uid：**" + alarmMessage.getUidOrDomainValue() + "\n";
            } else {
                message += " > **域名：**" + alarmMessage.getUidOrDomainValue() + "\n";
            }
            message += " > **时间:** " + startOfDay.toLocalDate() + "\n";
            message += " > **日峰值带宽:** " + convertBwToReadableUnit(totalBandwidth) + "\n";
            message += " > **2xx状态码:** " + convertToPercentage(sum_200request / totalRequests) + "\n";
            message += " > **3xx状态码:** " + convertToPercentage(sum_300request / totalRequests) + "\n";
            message += " > **4xx状态码:** " + convertToPercentage(sum_400request / totalRequests) + "\n";
            message += " > **5xx状态码:** " + convertToPercentage(sum_500request / totalRequests) + "\n";
            message += " > **请求命中率:** " + convertToPercentage(hitConnt / totalRequests) + "\n";
            message += " > **流量命中率:** " + convertToPercentage(hitFlux / totalFlux) + "\n";

            // Send the message
            WechatTool.sendMarkdownMessageToGroup(message, alarmMessage.getRoboturl());

        } catch (Exception e) {
            logger.error("Error in dailySummaryTask:", e);
        }
    }


    //根据alarmMessage发送message
    public void sendMessageFromAlarmMessage(AlarmMessage alarmMessage,AlarmMessageDao alarmMessageDao,CdnProviderService cdnProviderService) {
        logger.info("alarmMessage:",alarmMessage);
        try {
            String domains = "";
            String message = "";
            if ("1".equalsIgnoreCase(alarmMessage.getUidOrDomainType())) {
                String uids = alarmMessage.getUidOrDomainValue();
                String[] uidsArr = uids.split(",");
                for (String uid : uidsArr) {
                    domains += getDomainsByUid(uid);
                }
            } else {
                domains = alarmMessage.getUidOrDomainValue();
            }
            String dimension = "domain,";
            if (alarmMessage.getRegion().toString().indexOf("全国") < 0) {
                dimension += "client_region,";
            }
            if (alarmMessage.getIsp().toString().indexOf("所有") < 0 || alarmMessage.isNeedThreeIspRate()) {
                dimension += "client_isp,";
            }
            if (alarmMessage.getProvider().toString().indexOf("所有") < 0) {
                dimension += "cdn_provider,";
            }
            //获取302调度数据指标时序json

            /**
             * cnt_302: 真正调度到边缘节点请求数
             * cnt_sch_302: 发出调度到302请求数
             * cnt_sch_total: 调度总请求数
             */
            double cnt_302 = 0;
            double cnt_sch_302 = 0;
            double cnt_sch_total = 0;
            double cnt_sch_total2 = 0;
            if (alarmMessage.getProvider().toString().indexOf("qiniudcdn") >= 0 || alarmMessage.getProvider().toString().indexOf("所有") >= 0) {
                JSONObject dataFor302ScheduleSuccessResultTimeline = JSONObject.fromObject(AlarmCronJob.get302ScheduleResultTimeline("调度成功率", domains, roundToNearestFive((System.currentTimeMillis() / 1000 - 3000) * 1000), roundToNearestFive((System.currentTimeMillis() / 1000 - 2700) * 1000), "5min"));
                JSONArray schedule302SuccessMetrics = dataFor302ScheduleSuccessResultTimeline.getJSONObject("data").getJSONArray("metrics");

                JSONObject dataFor302ScheduleResultTimeline = JSONObject.fromObject(AlarmCronJob.get302ScheduleResultTimeline("调度率", domains, roundToNearestFive((System.currentTimeMillis() / 1000 - 900) * 1000), roundToNearestFive((System.currentTimeMillis() / 1000 - 600) * 1000), "5min"));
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


            ///////////////////////////
            //获取302回源数据指标时序json
            double edge302Flux = 0;
            double src302Flux = 0;
            //302特有时序值：302回源带宽，302分享率，302调度成功率
            if (alarmMessage.getProvider().toString().indexOf("qiniudcdn") >= 0 || alarmMessage.getProvider().toString().indexOf("所有") >= 0) {
                JSONObject dataFor302SrcBandwidthRate = JSONObject.fromObject(AlarmCronJob.getSrcBandwidthRateFor302(domains, roundToNearestFive((System.currentTimeMillis() / 1000 - 900) * 1000), roundToNearestFive((System.currentTimeMillis() / 1000 - 600) * 1000), "5min"));
                logger.info("dataFor302SrcBandwidthRate:" + dataFor302SrcBandwidthRate);
                JSONArray flux302Metrics = dataFor302SrcBandwidthRate.getJSONObject("data").getJSONArray("metrics");
                for (Object obj : flux302Metrics) {
                    boolean regionGood = false;
                    boolean ispGood = false;
                    boolean providerGood = false;
                    JSONObject metric = (JSONObject) obj;

                    //维度跟metric是否对的上
                    if (alarmMessage.getRegion().toString().indexOf("全国") >= 0) {
                        regionGood = true;
                    } else {
                        if (alarmMessage.getRegion().toString().indexOf(metric.getString("client_region")) >= 0) {
                            regionGood = true;
                        }
                    }

                    if (alarmMessage.getIsp().toString().indexOf("所有") >= 0) {
                        ispGood = true;
                    } else {
                        if (alarmMessage.getIsp().toString().indexOf("其他运营商") >= 0) {
                            if (metric.getString("client_isp").indexOf("电信") < 0 && metric.getString("client_isp").indexOf("移动") < 0 && metric.getString("client_isp").indexOf("联通") < 0) {
                                ispGood = true;
                            }
                        }
                        if (alarmMessage.getIsp().toString().indexOf(metric.getString("client_isp")) >= 0) {
                            ispGood = true;
                        }
                    }
                    if (alarmMessage.getProvider().toString().indexOf("所有") >= 0) {
                        providerGood = true;
                    } else {
                        if (alarmMessage.getProvider().toString().indexOf("qiniudcdn") >= 0) {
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
            if (alarmMessage.getStatuscode().toString().indexOf("不包含") < 0) {
                dimension += "status_code,";
            }

            logger.info("domains:" + domains);

            JSONObject data = JSONObject.fromObject(cdnAnalysisData(roundToNearestFive((System.currentTimeMillis() / 1000 - 900) * 1000), roundToNearestFive((System.currentTimeMillis() / 1000 - 600) * 1000), "5min", domains, dimension));
            System.out.println(data);

            JSONArray metrics = data.getJSONObject("data").getJSONArray("domain_metrics");
            System.out.println(metrics);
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
            double sum_403request = 0;
            for (Object obj : metrics) {
                boolean regionGood = false;
                boolean ispGood = false;
                boolean providerGood = false;
                JSONObject metric = (JSONObject) obj;


                if (alarmMessage.getRegion().toString().indexOf("全国") >= 0) {
                    regionGood = true;
                } else {
                    if (alarmMessage.getRegion().toString().indexOf(metric.getString("client_region")) >= 0) {
                        regionGood = true;
                    }
                }

                if (alarmMessage.getIsp().toString().indexOf("所有") >= 0) {
                    ispGood = true;
                } else {
                    if (alarmMessage.getIsp().toString().indexOf("其他运营商") >= 0) {
                        if (metric.getString("client_isp").indexOf("电信") < 0 && metric.getString("client_isp").indexOf("移动") < 0 && metric.getString("client_isp").indexOf("联通") < 0) {
                            ispGood = true;
                        }
                    }
                    if (alarmMessage.getIsp().toString().indexOf(metric.getString("client_isp")) >= 0) {
                        ispGood = true;
                    }
                }
                if (alarmMessage.getProvider().toString().indexOf("所有") >= 0) {
                    providerGood = true;
                } else {
                    if (alarmMessage.getProvider().toString().indexOf(metric.getString("cdn_provider")) >= 0) {
                        providerGood = true;
                    }
                }


                if (regionGood && ispGood && providerGood) {
                    //获取满足要求的Metric数据到每个变量


                    sum_bw += metric.getDouble("bw");
                    sum_request += metric.getDouble("count");

                    if (alarmMessage.isNeedSpeed()) {
                        sum_flux += metric.getDouble("flux");
                        sum_responsetime += metric.getDouble("response_time");
                    }
                    if (alarmMessage.isNeedThreeIspRate()) {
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
                    if (alarmMessage.isNeedFirstByteTime()) {
                        sum_fbt += metric.getDouble("first_byte_time");
                    }
                    if (alarmMessage.getStatuscode().toString().indexOf("不包含") < 0) {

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
                        if (metric.getString("status_code").equalsIgnoreCase("403")) {
                            sum_403request += metric.getDouble("count");
                        }
                    }
                }

            }
            double metricCount = metrics.size();
            if (metricCount > 0) {
                ConstValues constValues = new ConstValues();
                //拼message
                message = "**<font color='warning'>最新信息同步</font>** \n";
                if (!"".equalsIgnoreCase(alarmMessage.getComment())) {
                    message += " > **备注：**" + alarmMessage.getComment() + "\n";
                }
                if (alarmMessage.getUidOrDomainType().equalsIgnoreCase("1")) {
                    message += " > **uid：**" + alarmMessage.getUidOrDomainValue() + "\n";
                } else {
                    message += " > **域名：**" + alarmMessage.getUidOrDomainValue() + "\n";
                }

                message += " > **时间：**" + ((JSONObject) metrics.get(0)).getString("time") + "\n";
                System.out.println(alarmMessage.getProvider());
                message += " > **维度：**" + "地区：" + alarmMessage.getRegion().toString().replace("[", "").replace("]", "") + "|运营商：" + alarmMessage.getIsp().toString().replace("[", "").replace("]", "") + "|厂商：" + cdnProviderService.getNamesFromProviderMap(alarmMessage.getProvider().toString()) + "\n";
                //message += " > **域名：**" + domain + "\n";
                //metric数量

                //聚合数据，拼凑message
                if (alarmMessage.isNeedBw()) {
                    message += " > **总带宽：**" + convertBwToReadableUnit(sum_bw) + "\n";
                }
                if (alarmMessage.isNeedThreeIspRate()) {
                    message += " > **电信带宽：**" + convertBwToReadableUnit(sum_dianxin_bw) + " 比例：" + convertToPercentage(sum_dianxin_bw / sum_bw) + "\n";
                    message += " > **移动带宽：**" + convertBwToReadableUnit(sum_yidong_bw) + " 比例：" + convertToPercentage(sum_yidong_bw / sum_bw) + "\n";
                    message += " > **联通带宽：**" + convertBwToReadableUnit(sum_liantong_bw) + " 比例：" + convertToPercentage(sum_liantong_bw / sum_bw) + "\n";
                }
                if (alarmMessage.isNeedSpeed()) {
                    message += " > **平均下载速度：**" + convertSpeedToReadableUnit(sum_flux / sum_responsetime * 1000) + "\n";
                }
                if (alarmMessage.isNeedFirstByteTime()) {
                    message += " > **首包时间：**" + String.format("%.1f", sum_fbt / sum_request) + " ms" + "\n";
                }
                if (alarmMessage.isNeed302ScheRate()) {
                    message += " > **302调度率：**" + convertToPercentage(cnt_sch_302 / cnt_sch_total2) + "\n";
                }
                if (alarmMessage.isNeed302ScheSuccessRate()) {

                    message += " > **302调度成功率(当前时间" + roundToNearestFive((System.currentTimeMillis() / 1000 - 3000) * 1000) + ")：**" + convertToPercentage(cnt_302 / cnt_sch_total) + "\n";
                }
                if (alarmMessage.isNeed302SrcRate()) {
                    message += " > **302回源率：**" + convertToPercentage(src302Flux / edge302Flux) + "\n";
                }
                if (alarmMessage.getStatuscode().toString().indexOf("2xx_3xx_4xx_5xx") >= 0) {
                    message += " > **2xx状态码比例：**" + convertToPercentage(sum_200request / sum_request) + "\n";
                    message += " > **3xx状态码比例：**" + convertToPercentage(sum_300request / sum_request) + "\n";
                    message += " > **4xx状态码比例：**" + convertToPercentage(sum_400request / sum_request) + "\n";
                    message += " > **5xx状态码比例：**" + convertToPercentage(sum_500requset / sum_request) + "\n";
                }
                if (alarmMessage.getStatuscode().toString().indexOf("403") >= 0) {
                    message += " > **403状态码比例：**" + convertToPercentage(sum_403request / sum_request) + "\n";
                }
            }
            if (!"".equalsIgnoreCase(message)) {
                WechatTool.sendMarkdownMessageToGroup(message, alarmMessage.getRoboturl());
                alarmMessageDao.updateLastMessageDate(alarmMessage.getMessageId());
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
        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            return result;
        }
    }

    public static String cdnEdgeMetricsSummary(String from, String to, String g, String domain, String dimension) {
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

    /*
     频次：天
    区间范围：昨天
    302+各兜底厂商带宽峰值算数加和-uid下域名共峰峰值
     */
    @Async
    @Scheduled(cron = "0 15 00 * * *") // 每天早上9点执行
    public static void zijieDayPeakForTaoMessage() {
        try {
            LocalDate today = LocalDate.now();
            LocalDate yesterday = today.minusDays(1);
            Date yesterdayDate = Date.from(yesterday.atStartOfDay(ZoneId.systemDefault()).toInstant());
            SimpleDateFormat startOutputFormat = new SimpleDateFormat("yyyy-MM-dd 00:00:00");
            SimpleDateFormat endOutputFormat = new SimpleDateFormat("yyyy-MM-dd 23:59:59");
            SimpleDateFormat lastDay = new SimpleDateFormat("yyyy-MM-dd");

            //根据uid获取域名
            String domains = getDomainsByUid("1383004790");
            //String domains = "v18-daily-a.douyinvod.com,v18-lite-daily-a.douyinvod.com,v18-daily-coldb.douyinvod.com";

            //计算各厂商的峰值
            double peakForAllProviders = 0;
            Map<String, Double> othersMap = new HashMap<String, Double>();
            JSONObject dayData = JSONObject.fromObject(cdnEdgeMetricsSummary(startOutputFormat.format(yesterdayDate), endOutputFormat.format(yesterdayDate), "day", domains, "cdn_provider"));
            JSONArray dayDataArr = dayData.getJSONObject("data").getJSONArray("domain_metrics");
            for (Object dayDataObj : dayDataArr) {
                JSONObject readableDayData = (JSONObject) dayDataObj;
                    if (othersMap.containsKey(readableDayData.getString("cdn_provider"))) {
                        othersMap.put(readableDayData.getString("cdn_provider"), othersMap.get(readableDayData.getString("cdn_provider")) + readableDayData.getDouble("bw_peak95"));
                    } else {
                        othersMap.put(readableDayData.getString("cdn_provider"), readableDayData.getDouble("bw_peak95"));
                    }
            }

            for (Map.Entry<String, Double> entry : othersMap.entrySet()) {
                peakForAllProviders += entry.getValue();
            }


            //计算共峰
            double uidSummaryData = 0;
            JSONObject daysData = JSONObject.fromObject(cdnEdgeMetricsSummary(startOutputFormat.format(yesterdayDate), endOutputFormat.format(yesterdayDate), "day", domains, ""));
            JSONArray daysDataArr = daysData.getJSONObject("data").getJSONArray("domain_metrics");
            for (Object dayDataObj : daysDataArr) {
                JSONObject readableDayData = (JSONObject) dayDataObj;
                uidSummaryData += readableDayData.getDouble("bw_peak95");
            }

//            System.out.println("peakForAllProviders: "+peakForAllProviders);
//            System.out.println("uidSummaryData: "+uidSummaryData);
//            System.out.println(startOutputFormat.format(yesterdayDate));
//            System.out.println(endOutputFormat.format(yesterdayDate));

            String message = "**<font color='warning'>前一天各厂商峰值和与账号共峰峰值差异</font>** \n";
            message += " > ** 前一天日期：**" +   lastDay.format(yesterdayDate).toString() +"\n";
            message += " > ** (A)前一天各厂商日95累加：**" + convertBwToReadableUnit(peakForAllProviders, 4) + "\n";
            message += " > ** (B)前一天账号日95峰值：**" + convertBwToReadableUnit(uidSummaryData, 4) + "\n";
            message += " > ** (A减B)差值：**" + convertBwToReadableUnit(peakForAllProviders - uidSummaryData, 4) + "\n";
            message += " > ** 关注人：** <@zhenghong> <@taochuntang>\n";
            //System.out.println(message);
            WechatTool.sendMarkdownMessageToGroup(message, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=6c18b999-8b32-4c7b-940f-837b2f262105");


        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    /*
    频次：天
    区间范围：月初到昨天
    302日95月平均带宽+各兜底厂商带宽峰值算数加和-uid下域名共峰峰值
     */
    //字节定制化成本观察通知
    @Async
    @Scheduled(cron = "0 15 00 * * *") // 每天早上9点执行
    public static void zijieDay95AvageForTaoMessage() {
        try {
            //先算出到目前为止302每天的日95封，算出平均值
            Date now = new Date(); // 2025-04-06 22:08
            SimpleDateFormat dayFormat = new SimpleDateFormat("dd");
            SimpleDateFormat outputFormat = new SimpleDateFormat("yyyy-MM-dd 00:00:00");

            // 计算本月天数
            int currentDay = Integer.parseInt(dayFormat.format(now));

            List<String> dates = new ArrayList<String>();

            // 生成每一天的0点时间戳
            long millisPerDay = 86400000L;
            long baseMillis = now.getTime() - (currentDay - 1) * millisPerDay;

            for (int i = 0; i < currentDay; i++) {
                dates.add(outputFormat.format(new Date(baseMillis + i * millisPerDay)));
            }

            //根据uid获取域名
            String domains = getDomainsByUid("1383004790");
            //String domains = "v18-daily-a.douyinvod.com,v18-lite-daily-a.douyinvod.com,v18-daily-coldb.douyinvod.com";
            double daysPeak95SummaryFor302 = 0;
            double daysPeak95SummaryForOthers = 0;
            double uidSummaryData = 0;
            Map<String, Double> othersMap = new HashMap<String, Double>();
            for (int i = 0; i < dates.size() - 1; i++) {
                JSONObject daysData = JSONObject.fromObject(cdnEdgeMetricsSummary(dates.get(i), dates.get(i + 1), "day", domains, "cdn_provider"));
                JSONArray daysDataArr = daysData.getJSONObject("data").getJSONArray("domain_metrics");
                for (Object dayData : daysDataArr) {
                    JSONObject readableDayData = (JSONObject) dayData;

                    if (readableDayData.getString("cdn_provider").equalsIgnoreCase("qiniudcdn")) {
                        daysPeak95SummaryFor302 += readableDayData.getDouble("bw_peak95");
                    } else {
                        if (othersMap.containsKey(readableDayData.getString("cdn_provider"))) {
                            othersMap.put(readableDayData.getString("cdn_provider"), othersMap.get(readableDayData.getString("cdn_provider")) + readableDayData.getDouble("bw_peak95"));
                        } else {
                            othersMap.put(readableDayData.getString("cdn_provider"), readableDayData.getDouble("bw_peak95"));
                        }
                    }
                }
            }
            for (int i = 0; i < dates.size() - 1; i++) {
                JSONObject daysData = JSONObject.fromObject(cdnEdgeMetricsSummary(dates.get(i), dates.get(i + 1), "day", domains, ""));
                JSONArray daysDataArr = daysData.getJSONObject("data").getJSONArray("domain_metrics");
                for (Object dayData : daysDataArr) {
                    JSONObject readableDayData = (JSONObject) dayData;
                    uidSummaryData += readableDayData.getDouble("bw_peak95");
                }
            }

            double daysPeak95Avage = daysPeak95SummaryFor302 / (dates.size() - 1);
            for (Map.Entry<String, Double> entry : othersMap.entrySet()) {
                daysPeak95SummaryForOthers += entry.getValue();
            }
            double daysPeak95ForOthersAvage = daysPeak95SummaryForOthers / (dates.size() - 1);
            double uidDataAvage = uidSummaryData / (dates.size() - 1);


            System.out.println(daysPeak95Avage);
            System.out.println(daysPeak95ForOthersAvage);
            System.out.println(uidDataAvage);
            String message = "**<font color='warning'>天级别(302日95平均+各cdn厂商日峰平均)(账号共峰日峰平均)</font>** \n";
            message += " > ** 最新时间到：**" + dates.get(dates.size() - 2).split(" ")[0] + "\n";
            message += " > ** (A)302日95平均+各cdn厂商日95平均：**" + convertBwToReadableUnit(daysPeak95Avage + daysPeak95ForOthersAvage, 4) + "\n";
            message += " > ** (B)账号共峰日95峰平均：**" + convertBwToReadableUnit(uidDataAvage, 4) + "\n";
            message += " > ** (A减B)差值：**" + convertBwToReadableUnit(daysPeak95Avage + daysPeak95ForOthersAvage - uidDataAvage, 4) + "\n";
            message += " > ** 关注人：** <@zhenghong> <@taochuntang>\n";
            //System.out.println(message);
            WechatTool.sendMarkdownMessageToGroup(message, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=6c18b999-8b32-4c7b-940f-837b2f262105");
        } catch (Exception e) {
            e.printStackTrace();
        }


    }

    //格式化比例数据
    public static String convertToPercentage(double value) {
        // 将小数转换为百分比，乘以100并保留一位小数
        return String.format("%.2f%%", value * 100);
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

    /**
     * 格式化带宽值（不限制小数位数，缺位自动补零）
     *
     * @param bps           带宽值（单位：bps）
     * @param decimalPlaces 保留的小数位数（≥0）
     * @return 格式化后的带宽字符串（如 "1.50000 Gbps"）
     */
    public static String convertBwToReadableUnit(double bps, int decimalPlaces) {
        // 参数校验
        if (Double.isNaN(bps) || bps < 0) {
            return String.format("%." + Math.max(0, decimalPlaces) + "f bps", 0.0);
        }
        decimalPlaces = Math.max(0, decimalPlaces); // 允许任意非负小数位数

        final int unit = 1000;
        if (bps < unit) {
            return String.format("%." + decimalPlaces + "f bps", bps);
        }

        // 动态计算单位级别（支持到Exabit及以上）
        int exp = (int) (Math.log(bps) / Math.log(unit));
        char[] preUnits = {'K', 'M', 'G', 'T', 'P', 'E'};
        String unitPrefix = (exp <= preUnits.length) ?
                preUnits[exp - 1] + "bps" :
                (char) ('A' + (exp - preUnits.length - 1)) + "bps"; // 超范围时按字母表扩展（如Fbps）

        // 强制补零的格式化（如decimalPlaces=5时，1.5→"1.50000"）
        return String.format("%." + decimalPlaces + "f %s", bps / Math.pow(unit, exp), unitPrefix);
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


}