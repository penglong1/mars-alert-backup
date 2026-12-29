package com.mars.mvm.service;

import com.mars.mvm.controller.MvmController;
import com.mars.mvm.entity.MvmReportConfig;
import com.mars.mvm.dao.MvmReportRecordDao;
import com.mars.util.MarsUtil;
import com.mars.util.WorkFlow;
import com.qiniu.common.Zone;
import com.qiniu.http.Response;
import com.qiniu.storage.Configuration;
import com.qiniu.storage.UploadManager;
import com.qiniu.util.Auth;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartUtils;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.chart.title.LegendTitle;
import org.jfree.data.time.Minute;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.awt.Font;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import javax.imageio.ImageIO;

@Service
public class MvmReportService {
    private static final Logger logger = LoggerFactory.getLogger(MvmReportService.class);
    private static final Color[] CHART_COLORS = {
            new Color(29, 78, 216), new Color(4, 120, 87), new Color(124, 58, 237),
            new Color(180, 83, 9), new Color(15, 118, 110), new Color(185, 28, 28),
            new Color(51, 65, 85), new Color(127, 29, 29), new Color(30, 58, 138),
            new Color(76, 29, 149)
    };
    private static final ZoneId CHINA = ZoneId.of("Asia/Shanghai");
    private static final String LOG_DIR_KEY = "params.Mvm.reportLogDir";
    private static final String ANALYSIS_ID_KEY = "params.Mvm.analysisWorkflowId";
    private static final String ANALYSIS_TOKEN_KEY = "params.Mvm.analysisWorkflowToken";
    private static final String REPORT_BUCKET = "maas-report";
    private static final String REPORT_DOMAIN = "http://tqg1kpw02.hn-bkt.clouddn.com";

    @Autowired
    private MvmController mvmController;

    @Autowired
    private WorkFlow workFlow;

    @Autowired private MvmReportRecordDao recordDao;
    @Autowired private MvmReportWebhookSender webhookSender;

    private static final int MAX_QUERY_ATTEMPTS = 4; // Initial request plus three retries.

    public boolean send(MvmReportConfig expected, LocalDate reportDate) {
        MvmReportRecordDao.RunStart run;
        String reportTag = reportTag(expected == null ? null : expected.getUid());
        logger.info("{} 开始执行报告，reportId={}, reportDate={}", reportTag,
                expected == null ? 0 : expected.getId(), reportDate);
        try {
            run = recordDao.begin(expected, reportDate);
        } catch (Exception e) {
            logger.error("{} 无法创建maas发送记录，本次不执行数据查询或通知，reportId={}", reportTag, expected.getId(), e);
            return false;
        }
        if (run == null) {
            logger.info("{} 未领取到发送任务，跳过执行，reportId={}", reportTag, expected.getId());
            return false;
        }
        MvmReportConfig config = run.config;
        reportTag = reportTag(config.getUid());
        RunContext context = new RunContext();
        String status = "success", failureStage = "", failureReason = "";
        try {
            if (config.getUid().trim().length() == 0 || config.getTags().isEmpty() || config.getWebhooks().isEmpty()) {
                throw new ReportFailure("CONFIG_FAILED", "报告配置缺少UID、指标或Webhook");
            }
            long startMs = reportDate.atStartOfDay(CHINA).toInstant().toEpochMilli();
            long endMs = reportDate.plusDays(1).atStartOfDay(CHINA).toInstant().toEpochMilli();
            logger.info("{} 开始查询前一天数据，reportId={}, topn={}", reportTag, config.getId(), config.getTopn());
            JSONObject raw = queryWithRetry(config.getUid(), startMs, endMs, config.getTopn(), "前一天", context);
            ReportSnapshot snapshot;
            try {
                snapshot = buildSnapshot(config.getUid(), raw, config.getTags(), config.getTopn(), startMs, endMs);
                snapshot.json.put("report_id", config.getId());
                snapshot.json.put("send_record_id", run.id);
                context.modelCount = snapshot.models.size();
                logger.info("{} 数据处理完成，models={}", reportTag, context.modelCount);
            } catch (Exception e) { throw new ReportFailure("DATA_PROCESSING_FAILED", "数据解析失败：" + reason(e)); }
            if (config.isExtend()) addAnalysis(snapshot, config.getUid(), reportDate, config.getTopn(), context);

            File logDir = new File(logDirectory(), "report-" + config.getId());
            File reportFile = new File(logDir, safe(config.getUid()) + "-" + reportDate + ".json");
            try {
                if (!logDir.isDirectory() && !logDir.mkdirs()) throw new IllegalStateException("无法创建报告目录");
                context.logPath = reportFile.getAbsolutePath();
                writeText(reportFile, snapshot.json.toString(2));
            } catch (Exception e) { throw new ReportFailure("STORAGE_FAILED", "报告保存失败：" + reason(e)); }
            List<String> chartPaths;
            try {
                logger.info("{} 开始生成趋势图，tags={}", reportTag, config.getTags());
                chartPaths = writeCharts(snapshot, logDir, reportDate);
                logger.info("{} 趋势图生成完成，count={}", reportTag, chartPaths.size());
            }
            catch (Exception e) { throw new ReportFailure("RENDER_FAILED", "趋势图生成失败：" + reason(e)); }
            try {
                snapshot.json.put("chart_files", JSONArray.fromObject(chartPaths));
                writeText(reportFile, snapshot.json.toString(2));
            } catch (Exception e) { throw new ReportFailure("STORAGE_FAILED", "图表清单保存失败：" + reason(e)); }
            String text = buildText(snapshot, reportDate);
            String htmlUrl = "";
            if (htmlPublishingEnabled()) {
                try {
                    List<UploadedImage> uploadedImages = uploadChartImages(chartPaths, config.getUid(), reportDate);
                    String datePath = storageDate(reportDate);
                    File htmlFile = new File(logDir, safe(config.getUid()) + "-" + datePath + ".html");
                    String html = buildReportHtml(snapshot, reportDate, uploadedImages);
                    writeText(htmlFile, html);
                    String htmlKey = config.getUid() + "/" + datePath + "/" + md5(config.getUid() + "-" + datePath) + ".html";
                    htmlUrl = uploadReportAsset(htmlFile, htmlKey, "text/html; charset=UTF-8");
                    logger.info("{} HTML报告上传完成，url={}", reportTag, htmlUrl);
                    snapshot.json.put("report_html_url", htmlUrl);
                    writeText(reportFile, snapshot.json.toString(2));
                } catch (Exception e) { throw new ReportFailure("STORAGE_FAILED", "HTML报告上传失败：" + reason(e)); }
            }
            int failed = 0;
            String htmlLink = htmlUrl;
            for (int i = 0; i < config.getWebhooks().size(); i++) {
                String webhook = config.getWebhooks().get(i);
                JSONObject delivery = new JSONObject();
                delivery.put("index", i + 1); delivery.put("webhook", maskWebhook(webhook));
                delivery.put("images_sent", 0); delivery.put("html_url", htmlLink); delivery.put("failure_reason", "");
                String step = htmlUrl.length() > 0 ? "HTML地址发送" : "摘要发送";
                try {
                    if (htmlLink.length() > 0) {
                        String message = config.getUid() + "-" + storageDate(reportDate) + "，前一天数据报告\n"
                                + htmlLink;
                        logger.info("{} 开始发送HTML报告链接，webhookIndex={}", reportTag, i + 1);
                        webhookSender.sendText(webhook, message);
                    } else {
                        webhookSender.sendText(webhook, text);
                        for (int chart = 0; chart < chartPaths.size(); chart++) {
                            step = "图表发送（第" + (chart + 1) + "张）";
                            logger.info("{} 开始发送图表，webhookIndex={}, chartIndex={}", reportTag, i + 1, chart + 1);
                            webhookSender.sendImage(webhook, chartPaths.get(chart));
                            delivery.put("images_sent", chart + 1);
                        }
                    }
                    delivery.put("status", "success");
                } catch (Exception e) {
                    failed++;
                    delivery.put("status", "failed"); delivery.put("failure_reason", step + "失败：" + reason(e));
                }
                context.webhookResults.add(delivery);
            }
            if (failed > 0) throw new ReportFailure("WEBHOOK_FAILED", "Webhook发送失败：" + failed + "/"
                    + config.getWebhooks().size() + "个通知地址失败，详见各地址结果");
        } catch (ReportFailure e) {
            status = "failed"; failureStage = e.stage; failureReason = e.getMessage();
        } catch (Exception e) {
            status = "failed"; failureStage = "INTERNAL_ERROR"; failureReason = "报告执行异常：" + reason(e);
        }
        writeReceipt(run.id, config, reportDate, context, status, failureStage, failureReason);
        try {
            recordDao.finish(run.id, status, failureStage, failureReason, context.fetchAttempts,
                    context.modelCount, context.fetchErrors, context.webhookResults, context.logPath);
        } catch (Exception e) {
            logger.error("{} maas发送记录结束状态写入失败，recordId={}；本地发送凭据已尝试保留", reportTag, run.id, e);
            return false;
        }
        logger.info("{} maas报告执行完成，recordId={}, reportId={}, status={}, stage={}", reportTag, run.id, config.getId(), status, failureStage);
        return "success".equals(status);
    }

    private JSONObject queryWithRetry(String uid, long start, long end, int topn, String scope, RunContext context) throws ReportFailure {
        String lastError = "未知错误";
        String reportTag = reportTag(uid);
        for (int attempt = 1; attempt <= MAX_QUERY_ATTEMPTS; attempt++) {
            context.fetchAttempts++;
            logger.info("{} 开始查询{}，attempt={}, topn={}", reportTag, scope, attempt, topn);
            try {
                JSONObject data = mvmController.queryReport(uid, start, end, topn);
                validateQuery(data == null ? null : data.optJSONObject("metrics"), "指标查询");
                validateQuery(data.optJSONObject("hits"), "Token缓存查询");
                logger.info("{} 查询{}成功，attempt={}", reportTag, scope, attempt);
                return data;
            } catch (Exception e) {
                lastError = reason(e);
                logger.warn("{} 查询{}失败，attempt={}，reason={}", reportTag, scope, attempt, lastError);
                JSONObject item = new JSONObject(); item.put("scope", scope); item.put("attempt", attempt);
                item.put("reason", lastError); context.fetchErrors.add(item);
                if (attempt < MAX_QUERY_ATTEMPTS) {
                    try { pauseBeforeRetry(attempt); }
                    catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new ReportFailure("DATA_FETCH_FAILED", scope + "数据拉取重试被中断");
                    }
                }
            }
        }
        throw new ReportFailure("DATA_FETCH_FAILED", scope + "数据拉取失败：已查询4轮（含3次重试），最后原因：" + lastError);
    }

    protected void pauseBeforeRetry(int retry) throws InterruptedException { Thread.sleep(retry * 1000L); }

    private void validateQuery(JSONObject result, String name) {
        if (result == null || result.isNullObject()) throw new IllegalStateException(name + "返回空响应");
        if (result.containsKey("error")) throw new IllegalStateException(name + "失败："
                + result.optString("message", String.valueOf(result.get("error"))));
        if (result.optBoolean("timed_out", false)) throw new IllegalStateException(name + "超时");
        JSONObject shards = result.optJSONObject("_shards");
        if (shards != null && shards.optInt("failed", 0) > 0) throw new IllegalStateException(name + "存在失败分片，数据不完整");
        JSONObject aggregations = result.optJSONObject("aggregations");
        JSONObject models = aggregations == null ? null : aggregations.optJSONObject("models");
        if (models == null || !(models.opt("buckets") instanceof JSONArray)) throw new IllegalStateException(name + "缺少有效的模型聚合数据");
    }

    private String reason(Exception error) {
        String message = error.getMessage();
        if (message == null || message.trim().length() == 0) message = error.getClass().getSimpleName();
        message = message.replaceAll("(?i)([?&](?:key|token|access_token|secret)=)[^&\\s]+", "$1***");
        return message.length() > 500 ? message.substring(0, 500) + "…" : message;
    }

    private String maskWebhook(String webhook) {
        try {
            java.net.URI uri = new java.net.URI(webhook);
            return new java.net.URI(uri.getScheme(), null, uri.getHost(), uri.getPort(), uri.getPath(),
                    uri.getRawQuery() == null ? null : "***", null).toString();
        } catch (Exception e) { return "无效Webhook地址"; }
    }

    private void writeReceipt(long id, MvmReportConfig config, LocalDate date, RunContext context,
                              String status, String stage, String reason) {
        try {
            File directory = new File(logDirectory(), "report-" + config.getId());
            if (!directory.isDirectory() && !directory.mkdirs()) return;
            JSONObject receipt = new JSONObject(); receipt.put("id", id); receipt.put("report_id", config.getId());
            receipt.put("uid", config.getUid()); receipt.put("report_date", date.toString()); receipt.put("status", status);
            receipt.put("failure_stage", stage); receipt.put("failure_reason", reason); receipt.put("fetch_attempts", context.fetchAttempts);
            receipt.put("fetch_errors", context.fetchErrors); receipt.put("webhook_results", context.webhookResults);
            writeText(new File(directory, "send-" + id + ".json"), receipt.toString(2));
        } catch (Exception e) { logger.error("{} 本地发送凭据保存失败，recordId={}", reportTag(config.getUid()), id, e); }
    }

    private static class RunContext {
        private int fetchAttempts;
        private int modelCount;
        private String logPath = "";
        private JSONArray fetchErrors = new JSONArray();
        private JSONArray webhookResults = new JSONArray();
    }
    private static class ReportFailure extends Exception {
        private final String stage;
        private ReportFailure(String stage, String message) { super(message); this.stage = stage; }
    }

    private ReportSnapshot buildSnapshot(String uid, JSONObject raw, List<String> tags, int topn, long startMs, long endMs) {
        ReportSnapshot result = new ReportSnapshot();
        result.json.put("uid", uid);
        result.json.put("from", iso(startMs));
        result.json.put("to", iso(endMs));
        result.json.put("topn", topn);
        result.json.put("tags", JSONArray.fromObject(tags));
        JSONObject metrics = body(raw.optJSONObject("metrics"));
        JSONObject hits = body(raw.optJSONObject("hits"));
        Map<String, Map<Long, JSONObject>> hitBuckets = hitBuckets(hits);
        JSONArray modelBuckets = buckets(metrics, "models");
        for (Object value : modelBuckets) {
            JSONObject modelBucket = (JSONObject) value;
            String modelName = modelBucket.optString("key", "");
            if (modelName.length() == 0 || modelName.startsWith("__unknown_")) continue;
            result.models.add(modelSeries(modelName, modelBucket, hitBuckets.get(modelName), tags));
        }
        Collections.sort(result.models, new Comparator<ModelSeries>() {
            public int compare(ModelSeries left, ModelSeries right) {
                return Double.compare(right.peakTpm, left.peakTpm);
            }
        });
        JSONArray modelJson = new JSONArray();
        for (ModelSeries model : result.models) modelJson.add(model.toJson(tags));
        result.json.put("models", modelJson);
        return result;
    }

    private ModelSeries modelSeries(String name, JSONObject modelBucket, Map<Long, JSONObject> hit, List<String> tags) {
        ModelSeries result = new ModelSeries(name);
        JSONArray minutes = nestedBuckets(modelBucket, "minutes");
        for (Object value : minutes) {
            JSONObject bucket = (JSONObject) value;
            Point point = new Point();
            point.time = bucketTime(bucket);
            point.requests = bucket.optInt("doc_count", 0);
            point.tpm = metricValue(bucket, "prompt_tokens");
            point.completionTokens = metricValue(bucket, "completion_tokens");
            point.latencyAvg = metricValueNullable(bucket, "latency_avg");
            point.tps = metricValue(bucket, "otps_avg");
            point.rpm = point.requests;
            point.ttftAvg = metricValueNullable(bucket, "ttft_avg");
            point.ttftP95 = percentileValue(bucket, "ttft_p95", 95);
            point.codeCounts = codeCounts(bucket);
            point.status200 = point.codeCounts.containsKey("200") ? point.codeCounts.get("200") : 0d;
            point.rate200 = point.requests == 0 ? 0d : point.status200 / point.requests * 100d;
            JSONObject hitBucket = hit == null ? null : hit.get(point.time);
            double promptTokens = hitBucket == null ? 0d : metricValue(hitBucket, "prompt_tokens");
            double cacheTokens = hitBucket == null ? 0d : metricValue(hitBucket, "cache_tokens");
            point.promptTokens = promptTokens;
            point.cacheTokens = cacheTokens;
            point.hitRate = promptTokens == 0d ? 0d : cacheTokens / promptTokens * 100d;
            result.points.add(point);
            result.peakTpm = Math.max(result.peakTpm, point.tpm);
            result.peakTps = Math.max(result.peakTps, point.tps);
        }
        return result;
    }

    private Map<String, Map<Long, JSONObject>> hitBuckets(JSONObject hits) {
        Map<String, Map<Long, JSONObject>> result = new HashMap<String, Map<Long, JSONObject>>();
        JSONArray models = buckets(hits, "models");
        for (Object value : models) {
            JSONObject model = (JSONObject) value;
            String name = model.optString("key", "");
            Map<Long, JSONObject> points = new HashMap<Long, JSONObject>();
            for (Object item : nestedBuckets(model, "minutes")) {
                JSONObject bucket = (JSONObject) item;
                points.put(bucketTime(bucket), bucket);
            }
            result.put(name, points);
        }
        return result;
    }

    private void addAnalysis(ReportSnapshot snapshot, String uid, LocalDate reportDate, int topn, RunContext context) throws ReportFailure {
        String workflowId = property(ANALYSIS_ID_KEY);
        String token = property(ANALYSIS_TOKEN_KEY);
        if (workflowId.length() == 0 || token.length() == 0) {
            throw new ReportFailure("ANALYSIS_FAILED", "扩展分析失败：未配置大模型工作流ID或Token");
        }
        try {
            LocalDate fromDate = reportDate.minusDays(2);
            long start = fromDate.atStartOfDay(CHINA).toInstant().toEpochMilli();
            long end = reportDate.plusDays(1).atStartOfDay(CHINA).toInstant().toEpochMilli();
            JSONObject raw = queryWithRetry(uid, start, end, topn, "最近三天", context);
            ReportSnapshot threeDays = buildSnapshot(uid, raw, MvmReportConfig.SUPPORTED_TAGS, topn, start, end);
            JSONArray daily = dailySummary(threeDays);
            JSONObject params = new JSONObject();
            params.put("uid", uid);
            params.put("timezone", "Asia/Shanghai");
            params.put("report_date", reportDate.toString());
            params.put("daily_metrics", daily);
            params.put("instruction", "请分析最近三天MVM业务指标的变化、异常、可能原因和潜在风险。只基于提供的数据，输出简洁的中文结论，分为业务变化、潜在风险、建议关注三部分。");
            String response = workFlow.callDifyWorkflow(workflowId, token, params);
            String analysis = extractAnalysis(response);
            snapshot.analysis = analysis;
            snapshot.json.put("analysis", analysis);
            snapshot.json.put("analysis_daily_metrics", daily);
        } catch (ReportFailure e) { throw e;
        } catch (Exception e) {
            throw new ReportFailure("ANALYSIS_FAILED", "大模型分析失败：" + reason(e));
        }
    }

    private JSONArray dailySummary(ReportSnapshot snapshot) {
        Map<String, Map<String, List<Point>>> byDate = new LinkedHashMap<String, Map<String, List<Point>>>();
        for (ModelSeries model : snapshot.models) {
            for (Point point : model.points) {
                String date = formatChina(point.time, "yyyy-MM-dd");
                Map<String, List<Point>> models = byDate.get(date);
                if (models == null) { models = new LinkedHashMap<String, List<Point>>(); byDate.put(date, models); }
                List<Point> points = models.get(model.name);
                if (points == null) { points = new ArrayList<Point>(); models.put(model.name, points); }
                points.add(point);
            }
        }
        JSONArray dates = new JSONArray();
        for (Map.Entry<String, Map<String, List<Point>>> date : byDate.entrySet()) {
            JSONObject row = new JSONObject(); row.put("date", date.getKey());
            JSONArray models = new JSONArray();
            for (Map.Entry<String, List<Point>> model : date.getValue().entrySet()) {
                List<Point> points = model.getValue();
                double requests = 0d, tpmPeak = 0d, status200 = 0d, promptTokens = 0d, cacheTokens = 0d, ttftSum = 0d;
                int ttftCount = 0;
                for (Point point : points) {
                    requests += point.requests; tpmPeak = Math.max(tpmPeak, point.tpm); status200 += point.status200;
                    promptTokens += point.promptTokens; cacheTokens += point.cacheTokens;
                    if (point.ttftAvg != null) { ttftSum += point.ttftAvg; ttftCount++; }
                }
                JSONObject summary = new JSONObject(); summary.put("model", model.getKey()); summary.put("requests", requests); summary.put("tpm_peak", tpmPeak);
                summary.put("200_rate", requests == 0 ? null : status200 / requests * 100d);
                summary.put("ttft_avg", ttftCount == 0 ? null : ttftSum / ttftCount);
                summary.put("hit_rate", promptTokens == 0 ? null : cacheTokens / promptTokens * 100d);
                models.add(summary);
            }
            row.put("models", models); dates.add(row);
        }
        return dates;
    }

    private List<String> writeCharts(ReportSnapshot snapshot, File directory, LocalDate reportDate) throws Exception {
        List<String> paths = new ArrayList<String>();
        Set<String> tags = new HashSet<String>();
        for (Object item : snapshot.json.getJSONArray("tags")) tags.add(String.valueOf(item));
        for (String tag : tags) {
            if ("err_code".equals(tag)) {
                String path = writeChart(snapshot, directory, reportDate, tag, "err_code", "requests", true);
                if (path != null) paths.add(path);
            } else {
                String title = "tps".equals(tag) ? "TPS (completion/latency-avg)" : tag;
                String path = writeChart(snapshot, directory, reportDate, tag, title, tag, false);
                if (path != null) paths.add(path);
            }
        }
        return paths;
    }

    private String writeChart(ReportSnapshot snapshot, File directory, LocalDate date, String tag, String title, String unit, boolean code) throws Exception {
        TimeSeriesCollection dataset = new TimeSeriesCollection();
        for (ModelSeries model : snapshot.models) {
            if (code) {
                Set<String> codes = new HashSet<String>();
                for (Point point : model.points) codes.addAll(point.codeCounts.keySet());
                for (String status : codes) {
                    if ("200".equals(status)) continue;
                    addSeries(dataset, model.name + " · " + status, model.points, tag, status);
                }
            } else {
                addSeries(dataset, model.name, model.points, tag, null);
            }
        }
        if (dataset.getSeriesCount() == 0) return null;
        JFreeChart chart = ChartFactory.createTimeSeriesChart("MVM " + title + " · " + date, "时间", unit, dataset, true, true, false);
        chart.setBackgroundPaint(Color.WHITE);
        if (chart.getTitle() != null) chart.getTitle().setFont(new Font("SansSerif", Font.BOLD, 16));
        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(new Color(245, 247, 250));
        DateAxis axis = (DateAxis) plot.getDomainAxis();
        axis.setDateFormatOverride(new SimpleDateFormat("MM-dd HH:mm"));
        axis.setTickLabelFont(new Font("SansSerif", Font.PLAIN, 14));
        axis.setLabelFont(new Font("SansSerif", Font.BOLD, 15));
        NumberAxis rangeAxis = (NumberAxis) plot.getRangeAxis();
        rangeAxis.setAutoRangeIncludesZero(false);
        rangeAxis.setTickLabelFont(new Font("SansSerif", Font.PLAIN, 14));
        rangeAxis.setLabelFont(new Font("SansSerif", Font.BOLD, 15));
        if ("tpm".equals(tag) || "tps".equals(tag)) {
            rangeAxis.setNumberFormatOverride(new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(Locale.US)));
        }
        XYLineAndShapeRenderer renderer = (XYLineAndShapeRenderer) plot.getRenderer();
        renderer.setDefaultStroke(new BasicStroke(2.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        renderer.setDefaultShapesVisible(true);
        renderer.setDefaultShapesFilled(true);
        for (int series = 0; series < dataset.getSeriesCount(); series++) {
            renderer.setSeriesPaint(series, CHART_COLORS[series % CHART_COLORS.length]);
        }
        LegendTitle legend = chart.getLegend();
        if (legend != null) legend.setItemFont(new Font("SansSerif", Font.BOLD, 15));
        File file = new File(directory, safe(snapshot.json.getString("uid")) + "-" + date + "-" + safe(tag) + ".png");
        ChartUtils.saveChartAsPNG(file, chart, 1600, 900);
        return file.getAbsolutePath();
    }

    private void addSeries(TimeSeriesCollection dataset, String name, List<Point> points, String tag, String code) {
        TimeSeries series = new TimeSeries(name);
        for (Point point : points) {
            Double value = code == null ? point.value(tag) : point.codeCounts.get(code);
            if (value != null) series.addOrUpdate(new Minute(new Date(point.time)), value);
        }
        if (series.getItemCount() > 0) dataset.addSeries(series);
    }

    private String buildText(ReportSnapshot snapshot, LocalDate date) {
        StringBuilder message = new StringBuilder();
        message.append("MVM日报 ").append(date).append("\n");
        message.append("UID：").append(snapshot.json.getString("uid")).append("\n");
        message.append("时间：").append(snapshot.json.getString("from")).append(" ~ ").append(snapshot.json.getString("to")).append("\n");
        message.append("消耗量模型 TopN：").append(snapshot.json.getInt("topn")).append("\n");
        if (snapshot.models.isEmpty()) message.append("没有查询到模型数据。\n");
        for (ModelSeries model : snapshot.models) {
            message.append("\n").append(model.name);
            for (Object tagValue : snapshot.json.getJSONArray("tags")) {
                String tag = String.valueOf(tagValue);
                message.append("\n").append(tag).append("：").append(model.summary(tag));
            }
            message.append("\n");
        }
        if (snapshot.analysis != null && snapshot.analysis.length() > 0) message.append("\n三日趋势分析\n").append(snapshot.analysis).append("\n");
        if (snapshot.json.containsKey("analysis_error")) message.append("\n分析：").append(snapshot.json.getString("analysis_error")).append("\n");
        return message.toString();
    }

    private List<UploadedImage> uploadChartImages(List<String> chartPaths, String uid, LocalDate reportDate) throws Exception {
        List<UploadedImage> images = new ArrayList<UploadedImage>();
        String datePath = storageDate(reportDate);
        long timestamp = System.currentTimeMillis();
        for (String chartPath : chartPaths) {
            String type = chartType(chartPath);
            File jpeg = toJpeg(new File(chartPath));
            try {
                String key = uid + "/" + datePath + "/" + timestamp + "-" + type + ".jpg";
                String url = uploadReportAsset(jpeg, key, "image/jpeg");
                images.add(new UploadedImage(type, url));
            } finally {
                if (jpeg != null && jpeg.exists()) jpeg.delete();
            }
        }
        return images;
    }

    private File toJpeg(File source) throws Exception {
        BufferedImage image = ImageIO.read(source);
        if (image == null) throw new IllegalStateException("图表文件无法读取");
        BufferedImage rgb = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, rgb.getWidth(), rgb.getHeight());
            graphics.drawImage(image, 0, 0, null);
        } finally { graphics.dispose(); }
        File jpeg = File.createTempFile("mvm-report-", ".jpg", source.getParentFile());
        if (!ImageIO.write(rgb, "jpg", jpeg)) throw new IllegalStateException("图表无法转换为JPEG");
        return jpeg;
    }

    private String uploadReportAsset(File file, String key, String contentType) throws Exception {
        logger.info("{} 开始上传报告资源，key={}, contentType={}", reportTagFromKey(key), key, contentType);
        String accessKey = property("params.report.ak");
        String secretKey = property("params.report.sk");
        if (accessKey.length() == 0 || secretKey.length() == 0) {
            throw new IllegalStateException("未配置七牛报告上传AK/SK（params.report.ak、params.report.sk）");
        }
        Auth auth = Auth.create(accessKey, secretKey);
        String token = auth.uploadToken(REPORT_BUCKET, key);
        Configuration configuration = new Configuration(Zone.huanan());
        configuration.connectTimeout = 10;
        configuration.writeTimeout = 30;
        configuration.readTimeout = 30;
        UploadManager uploadManager = new UploadManager(configuration);
        Response response = uploadManager.put(file, key, token);
        if (!response.isOK()) throw new IllegalStateException("七牛上传失败：" + response.statusCode + " " + response.error);
        logger.info("{} 报告资源上传完成，key={}", reportTagFromKey(key), key);
        return REPORT_DOMAIN + "/" + key;
    }

    private String reportTag(String uid) {
        return "report-" + (uid == null || uid.trim().length() == 0 ? "unknown" : uid.trim());
    }

    private String reportTagFromKey(String key) {
        if (key == null || key.length() == 0) return reportTag(null);
        int slash = key.indexOf('/');
        return reportTag(slash < 0 ? key : key.substring(0, slash));
    }

    private String buildReportHtml(ReportSnapshot snapshot, LocalDate date, List<UploadedImage> images) {
        StringBuilder html = new StringBuilder();
        html.append("<!doctype html><html lang=\"zh-CN\"><head><meta charset=\"UTF-8\">");
        html.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">");
        String datePath = storageDate(date);
        html.append("<title>MVM日报 ").append(escapeHtml(snapshot.json.getString("uid"))).append("-").append(datePath).append("</title>");
        html.append("<style>body{font-family:-apple-system,BlinkMacSystemFont,Segoe UI,Arial,sans-serif;margin:0;padding:24px;background:#f5f7fb;color:#1f2937}main{max-width:1600px;margin:auto;background:#fff;padding:24px;border-radius:12px}p{line-height:1.6;font-size:15px}table{width:100%;border-collapse:collapse;margin:20px 0 28px;font-size:14px}th,td{border:1px solid #dbe2ea;padding:10px;text-align:left;vertical-align:top}th{background:#eef2f7;color:#1f2937}tbody tr:nth-child(even){background:#f8fafc}figure{margin:20px 0}img{display:block;max-width:100%;height:auto;border:1px solid #e5e7eb;border-radius:8px}figcaption{margin:8px 0;color:#374151;font-weight:600}pre{white-space:pre-wrap;line-height:1.6;font-size:15px}</style></head><body><main>");
        html.append("<h1>").append(escapeHtml(snapshot.json.getString("uid"))).append("-").append(datePath).append("，前一天数据报告</h1>");
        html.append("<p>统计时间：").append(escapeHtml(snapshot.json.getString("from"))).append(" ~ ")
                .append(escapeHtml(snapshot.json.getString("to"))).append("<br>消耗量模型 TopN：")
                .append(snapshot.json.getInt("topn")).append("</p>");
        html.append("<table><thead><tr><th>模型</th>");
        JSONArray tags = snapshot.json.getJSONArray("tags");
        for (Object tag : tags) html.append("<th>").append(escapeHtml(String.valueOf(tag))).append("</th>");
        html.append("</tr></thead><tbody>");
        if (snapshot.models.isEmpty()) {
            html.append("<tr><td colspan=\"").append(tags.size() + 1).append("\">没有查询到模型数据。</td></tr>");
        } else {
            for (ModelSeries model : snapshot.models) {
                html.append("<tr><td>").append(escapeHtml(model.name)).append("</td>");
                for (Object tag : tags) html.append("<td>").append(escapeHtml(model.summary(String.valueOf(tag)))).append("</td>");
                html.append("</tr>");
            }
        }
        html.append("</tbody></table>");
        if (snapshot.analysis != null && snapshot.analysis.length() > 0) {
            html.append("<h2>三日趋势分析</h2><pre>").append(escapeHtml(snapshot.analysis)).append("</pre>");
        }
        for (UploadedImage image : images) {
            html.append("<figure><figcaption>").append(escapeHtml(image.type)).append("</figcaption><img src=\"")
                    .append(escapeHtml(image.url)).append("\" alt=\"").append(escapeHtml(image.type)).append("\"></figure>");
        }
        html.append("</main></body></html>");
        return html.toString();
    }

    private String storageDate(LocalDate reportDate) {
        return reportDate.plusDays(1).format(java.time.format.DateTimeFormatter.BASIC_ISO_DATE);
    }

    private String chartType(String path) {
        String name = new File(path).getName();
        int suffix = name.lastIndexOf(".png");
        String raw = suffix < 0 ? name : name.substring(0, suffix);
        if (raw.endsWith("-ttft-avg")) return "ttft_avg";
        if (raw.endsWith("-ttft-p95")) return "ttft_p95";
        int separator = raw.lastIndexOf('-');
        String type = separator < 0 ? raw : raw.substring(separator + 1);
        if ("tps".equals(type)) return "otps_avg";
        return type.replace('-', '_');
    }

    private String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private String md5(String value) throws Exception {
        byte[] digest = MessageDigest.getInstance("MD5").digest(value.getBytes(StandardCharsets.UTF_8));
        StringBuilder result = new StringBuilder();
        for (byte item : digest) result.append(String.format("%02x", item & 0xff));
        return result.toString();
    }

    private static class UploadedImage {
        private final String type;
        private final String url;
        private UploadedImage(String type, String url) { this.type = type; this.url = url; }
    }

    private String extractAnalysis(String response) {
        JSONObject root;
        try { root = JSONObject.fromObject(response); }
        catch (Exception e) { throw new IllegalStateException("大模型分析响应不是有效JSON"); }
        JSONObject data = root.optJSONObject("data");
        if (root.containsKey("error") || (data != null && !"succeeded".equals(data.optString("status", "succeeded")))) {
            throw new IllegalStateException("大模型工作流执行失败：" + (data == null ? root.optString("error") : data.optString("error", data.optString("status"))));
        }
        JSONObject outputs = data == null ? null : data.optJSONObject("outputs");
        String[] keys = {"text", "result", "answer", "output", "content"};
        if (outputs != null) for (String key : keys) {
            String text = outputs.optString(key, "").trim();
            if (text.length() > 0 && !"null".equals(text)) return text;
        }
        String answer = root.optString("answer", root.optString("result", "")).trim();
        if (answer.length() > 0 && !"null".equals(answer)) return answer;
        throw new IllegalStateException("大模型分析结果为空");
    }

    protected File logDirectory() { return new File(property(LOG_DIR_KEY).length() == 0 ? "logs/mvm" : property(LOG_DIR_KEY)); }
    protected boolean htmlPublishingEnabled() { return true; }
    protected String property(String key) { String value = MarsUtil.getPropertiesValue(key); return value == null ? "" : value.trim(); }
    private String safe(String value) { return value == null ? "unknown" : value.replaceAll("[^A-Za-z0-9._-]", "_"); }
    private void writeText(File file, String value) throws Exception { Writer writer = new OutputStreamWriter(new FileOutputStream(file), "UTF-8"); try { writer.write(value); } finally { writer.close(); } }
    private String iso(long value) { return formatChina(value, "yyyy-MM-dd'T'HH:mm:ss.SSSXXX"); }
    private String formatChina(long value, String pattern) { SimpleDateFormat format = new SimpleDateFormat(pattern); format.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai")); return format.format(new Date(value)); }
    private JSONObject body(JSONObject value) { return value == null ? new JSONObject() : value; }
    private JSONArray buckets(JSONObject value, String name) { if (value == null || !value.containsKey("aggregations")) return new JSONArray(); JSONObject aggregations = value.getJSONObject("aggregations"); if (!aggregations.containsKey(name)) return new JSONArray(); JSONObject aggregation = aggregations.getJSONObject(name); return aggregation.containsKey("buckets") ? aggregation.getJSONArray("buckets") : new JSONArray(); }
    private long bucketTime(JSONObject bucket) { Object key = bucket.opt("key"); if (key instanceof Number) return ((Number) key).longValue(); try { return Long.parseLong(String.valueOf(key)); } catch (Exception ignored) { try { return javax.xml.bind.DatatypeConverter.parseDateTime(bucket.optString("key_as_string")).getTimeInMillis(); } catch (Exception e) { return 0L; } } }
    private double metricValue(JSONObject bucket, String name) { Double value = metricValueNullable(bucket, name); return value == null ? 0d : value; }
    private Double metricValueNullable(JSONObject bucket, String name) { if (bucket == null || !bucket.containsKey(name)) return null; Object value = bucket.getJSONObject(name).opt("value"); if (value == null || "null".equalsIgnoreCase(String.valueOf(value))) return null; try { return Double.valueOf(String.valueOf(value)); } catch (Exception e) { return null; } }
    private Double percentileValue(JSONObject bucket, String name, int percent) { if (bucket == null || !bucket.containsKey(name)) return null; JSONObject values = bucket.getJSONObject(name).optJSONObject("values"); if (values == null) return null; Object value = values.opt(String.valueOf(percent)); if (value == null) value = values.opt(percent + ".0"); try { return value == null ? null : Double.valueOf(String.valueOf(value)); } catch (Exception e) { return null; } }
    private JSONArray nestedBuckets(JSONObject value, String name) { if (value == null) return new JSONArray(); if (value.containsKey(name) && value.get(name) instanceof JSONObject) { JSONObject aggregation = value.getJSONObject(name); return aggregation.containsKey("buckets") ? aggregation.getJSONArray("buckets") : new JSONArray(); } return buckets(value, name); }
    private Map<String, Double> codeCounts(JSONObject bucket) { Map<String, Double> result = new LinkedHashMap<String, Double>(); if (!bucket.containsKey("codes")) return result; for (Object value : nestedBuckets(bucket, "codes")) { JSONObject code = (JSONObject) value; result.put(code.optString("key"), Double.valueOf(code.optInt("doc_count", 0))); } return result; }

    private static class ReportSnapshot {
        private JSONObject json = new JSONObject(); private List<ModelSeries> models = new ArrayList<ModelSeries>(); private String analysis;
    }
    private static class ModelSeries {
        private String name; private double peakTpm; private double peakTps; private List<Point> points = new ArrayList<Point>();
        private ModelSeries(String name) { this.name = name; }
        private JSONObject toJson(List<String> tags) { JSONObject result = new JSONObject(); result.put("model", name); result.put("tpm_peak", peakTpm); result.put("tps_peak", peakTps); JSONArray pointsJson = new JSONArray(); for (Point point : points) pointsJson.add(point.toJson(tags)); result.put("points", pointsJson); return result; }
        private String summary(String tag) {
            if (points.isEmpty()) return "-";
            if ("tpm".equals(tag)) return formatInteger(peakTpm);
            if ("tps".equals(tag)) return String.valueOf(round(peakTps));
            if ("requests".equals(tag)) { double total = 0d; for (Point point : points) total += point.requests; return String.valueOf(round(total)); }
            if ("200_rate".equals(tag)) { double total = 0d, good = 0d; for (Point point : points) { total += point.requests; good += point.status200; } return total == 0d ? "-" : String.valueOf(round(good / total * 100d)); }
            if ("hit_rate".equals(tag)) { double prompt = 0d, cache = 0d; for (Point point : points) { prompt += point.promptTokens; cache += point.cacheTokens; } return prompt == 0d ? "-" : String.valueOf(round(cache / prompt * 100d)); }
            if ("err_code".equals(tag)) { Map<String, Double> totals = new LinkedHashMap<String, Double>(); for (Point point : points) for (Map.Entry<String, Double> entry : point.codeCounts.entrySet()) totals.put(entry.getKey(), (totals.containsKey(entry.getKey()) ? totals.get(entry.getKey()) : 0d) + entry.getValue()); return totals.toString(); }
            double sum = 0d; int count = 0; for (Point point : points) { Double value = point.value(tag); if (value != null) { sum += value; count++; } }
            return count == 0 ? "-" : String.valueOf(round(sum / count));
        }
    }
    private static class Point {
        private long time; private int requests; private double tpm; private double tps; private double completionTokens; private Double latencyAvg; private int rpm; private Double ttftAvg; private Double ttftP95; private double status200; private double rate200; private double hitRate; private double promptTokens; private double cacheTokens; private Map<String, Double> codeCounts = new LinkedHashMap<String, Double>();
        private Double value(String tag) { if ("ttft-avg".equals(tag)) return ttftAvg; if ("ttft-p95".equals(tag)) return ttftP95; if ("tpm".equals(tag)) return tpm; if ("tps".equals(tag)) return tps; if ("rpm".equals(tag)) return Double.valueOf(rpm); if ("requests".equals(tag)) return Double.valueOf(requests); if ("200_rate".equals(tag)) return rate200; if ("hit_rate".equals(tag)) return hitRate; return null; }
        private JSONObject toJson(List<String> tags) { JSONObject result = new JSONObject(); result.put("time", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date(time))); for (String tag : tags) { if ("err_code".equals(tag)) result.put("err_code", JSONObject.fromObject(codeCounts)); else result.put(tag, value(tag)); } return result; }
    }
    private static double round(double value) { return Math.round(value * 100d) / 100d; }
    private static String formatInteger(double value) { return String.format(Locale.US, "%,.0f", value); }
}
