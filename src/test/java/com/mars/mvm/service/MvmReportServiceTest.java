package com.mars.mvm.service;

import com.mars.mvm.controller.MvmController;
import com.mars.mvm.dao.MvmReportRecordDao;
import com.mars.mvm.entity.MvmReportConfig;
import com.mars.util.WorkFlow;
import junit.framework.TestCase;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.Arrays;

public class MvmReportServiceTest extends TestCase {
    private TestedService service;
    private MemoryRecords records;
    private Source source;
    private Sender sender;
    private MvmReportConfig config;
    private final LocalDate date = LocalDate.parse("2026-12-16");

    protected void setUp() throws Exception {
        service = new TestedService(); records = new MemoryRecords(); source = new Source(); sender = new Sender();
        inject("recordDao", records); inject("mvmController", source); inject("webhookSender", sender);
        inject("workFlow", new WorkFlow() {
            public String callDifyWorkflow(String id, String token, JSONObject params) {
                return "{data:{status:'succeeded',outputs:{text:'测试分析'}}}";
            }
        });
        config = new MvmReportConfig(); config.setId(1); config.setUid("1383561532"); config.setEnabled(true);
        config.setWebhooks(Arrays.asList("https://example.com/hook?key=hidden"));
    }

    public void testSuccessIsRecorded() {
        assertTrue(service.send(config, date));
        assertEquals("success", records.status); assertEquals(1, records.attempts);
        assertEquals(1, sender.markdowns); assertEquals("", records.stage);
        assertEquals("success", records.results.getJSONObject(0).getString("status"));
        assertFalse(records.results.toString().contains("hidden"));
    }

    public void testFailureThenRecoveryRecordsAllAttempts() {
        source.failures = 3;
        assertTrue(service.send(config, date));
        assertEquals(4, source.calls); assertEquals(4, records.attempts);
        assertEquals(3, records.errors.size()); assertEquals(3, service.pauses);
        assertEquals(1, sender.markdowns); assertEquals("success", records.status);
    }

    public void testFourFailedQueriesStopWithoutWebhookAndRecordReason() {
        source.failures = 10;
        assertFalse(service.send(config, date));
        assertEquals(4, source.calls); assertEquals(0, sender.markdowns);
        assertEquals("failed", records.status); assertEquals("DATA_FETCH_FAILED", records.stage);
        assertTrue(records.reason.contains("3次重试")); assertTrue(records.reason.contains("模拟上游失败"));
        assertEquals(4, records.errors.size());
    }

    public void testCacheFailuresAndFailedShardsAreRetried() {
        source.variant = "cache"; source.failures = 10;
        assertFalse(service.send(config, date));
        assertEquals(4, records.attempts); assertTrue(records.reason.contains("Token缓存查询"));
        assertEquals(0, sender.markdowns);
    }

    public void testTimeoutPartialShardsAndMalformedSuccessAreFailures() {
        for (String variant : Arrays.asList("timeout", "shards", "missing", "exception")) {
            source.calls = 0; source.failures = 10; source.variant = variant;
            assertFalse(variant, service.send(config, date));
            assertEquals(variant, 4, source.calls);
            assertEquals("DATA_FETCH_FAILED", records.stage);
        }
    }

    public void testMultipleWebhooksKeepSuccessAndFailureDetails() {
        config.setWebhooks(Arrays.asList("https://example.com/failed?key=hidden", "https://example.com/ok"));
        sender.failFirst = true;
        assertFalse(service.send(config, date));
        assertEquals(2, sender.markdowns); assertEquals("WEBHOOK_FAILED", records.stage);
        assertEquals("failed", records.results.getJSONObject(0).getString("status"));
        assertTrue(records.results.getJSONObject(0).getString("failure_reason").contains("HTTP 500"));
        assertEquals("success", records.results.getJSONObject(1).getString("status"));
    }

    public void testImageFailureIsExplicitlyRecorded() {
        source.models = true; sender.failImage = true; config.setTopn(10); config.setTags(Arrays.asList("tpm"));
        assertFalse(service.send(config, date));
        assertEquals("WEBHOOK_FAILED", records.stage);
        assertTrue(records.results.getJSONObject(0).getString("failure_reason").contains("图表发送（第1张）"));
        assertEquals(0, records.results.getJSONObject(0).getInt("images_sent"));
    }

    public void testTpsUsesCompletionTokensPerLatencyAverage() throws Exception {
        source.models = true; config.setTags(Arrays.asList("tps"));
        assertTrue(service.send(config, date));
        File report = new File(new File(service.directory, "report-1"), "1383561532-2026-12-16.json");
        JSONObject json = JSONObject.fromObject(new String(Files.readAllBytes(report.toPath()), "UTF-8"));
        double tps = json.getJSONArray("models").getJSONObject(0).getJSONArray("points").getJSONObject(0).getDouble("tps");
        assertEquals(200d, tps, 0.001d);
    }

    public void testExtendedDataFailureUsesSameRetryRule() {
        config.setExtend(true); source.failAfterFirst = true;
        assertFalse(service.send(config, date));
        assertEquals(5, records.attempts); assertEquals(0, sender.markdowns);
        assertTrue(records.reason.contains("最近三天数据拉取失败"));
    }

    public void testAnalysisErrorsAreDistinctFromQueryErrors() throws Exception {
        config.setExtend(true);
        inject("workFlow", new WorkFlow() {
            public String callDifyWorkflow(String id, String token, JSONObject params) {
                return "{data:{status:'failed',error:'模拟工作流失败'}}";
            }
        });
        assertFalse(service.send(config, date));
        assertEquals("ANALYSIS_FAILED", records.stage); assertEquals(2, records.attempts);
        assertEquals(0, sender.markdowns);
    }

    public void testNoRecordMeansNoQueryOrNotification() {
        records.skip = true;
        assertFalse(service.send(config, date));
        assertEquals(0, source.calls); assertEquals(0, sender.markdowns); assertNull(records.status);
    }

    public void testRecordCreationFailureDoesNotSend() {
        records.failBegin = true;
        assertFalse(service.send(config, date));
        assertEquals(0, source.calls); assertEquals(0, sender.markdowns);
    }

    public void testInterruptedRetryStopsAndRecordsFailure() {
        source.failures = 10; service.interrupt = true;
        try {
            assertFalse(service.send(config, date));
            assertEquals(1, source.calls); assertEquals("DATA_FETCH_FAILED", records.stage);
            assertTrue(Thread.currentThread().isInterrupted());
        } finally { Thread.interrupted(); }
    }

    public void testFailureReasonsDoNotExposeWebhookKeys() throws Exception {
        inject("webhookSender", new MvmReportWebhookSender() {
            public void sendText(String webhook, String text) {
                throw new IllegalStateException("invalid https://example.com/hook?key=supersecret&token=sensitive");
            }
        });
        assertFalse(service.send(config, date));
        assertFalse(records.results.toString().contains("supersecret"));
        assertFalse(records.results.toString().contains("sensitive"));
    }

    public void testStorageFailureStillHasDurableFailureRecord() throws Exception {
        service.directory = Files.createTempFile("mvm-not-directory", ".tmp").toFile();
        assertFalse(service.send(config, date));
        assertEquals("STORAGE_FAILED", records.stage); assertEquals("failed", records.status);
        assertEquals(0, sender.markdowns);
    }

    private void inject(String name, Object value) throws Exception {
        Field field = MvmReportService.class.getDeclaredField(name); field.setAccessible(true); field.set(service, value);
    }

    private static class TestedService extends MvmReportService {
        private File directory;
        private int pauses;
        private boolean interrupt;
        private TestedService() throws Exception { directory = Files.createTempDirectory("mvm-service-test").toFile(); }
        protected File logDirectory() { return directory; }
        protected String property(String key) { return "test-workflow"; }
        protected boolean htmlPublishingEnabled() { return false; }
        protected void pauseBeforeRetry(int retry) throws InterruptedException {
            pauses++; if (interrupt) throw new InterruptedException("test");
        }
    }

    private static class MemoryRecords extends MvmReportRecordDao {
        private boolean skip, failBegin;
        private String status, stage, reason;
        private int attempts;
        private JSONArray errors, results;
        public RunStart begin(MvmReportConfig expected, LocalDate day) {
            if (failBegin) throw new IllegalStateException("模拟记录库不可用");
            return skip ? null : new RunStart(1, expected);
        }
        public void finish(long id, String status, String stage, String reason, int attempts, int count,
                           JSONArray errors, JSONArray results, String path) {
            this.status = status; this.stage = stage; this.reason = reason; this.attempts = attempts;
            this.errors = errors; this.results = results;
        }
    }

    private static class Sender extends MvmReportWebhookSender {
        private int markdowns;
        private boolean failFirst, failImage;
        public void sendText(String webhook, String text) {
            markdowns++; if (failFirst && markdowns == 1) throw new IllegalStateException("Webhook HTTP 500");
        }
        public void sendImage(String webhook, String file) { if (failImage) throw new IllegalStateException("图片拒收"); }
    }

    private static class Source extends MvmController {
        private int failures, calls;
        private String variant = "metrics";
        private boolean failAfterFirst, models;
        public JSONObject queryReport(String uid, long start, long end, int topn) {
            calls++;
            if (calls <= failures || (failAfterFirst && calls > 1)) {
                if ("exception".equals(variant)) throw new IllegalStateException("模拟HTTP异常");
                if ("cache".equals(variant)) return JSONObject.fromObject("{metrics:{aggregations:{models:{buckets:[]}}},hits:{error:'upstream_error',message:'模拟缓存失败'}}");
                if ("timeout".equals(variant)) return JSONObject.fromObject("{metrics:{timed_out:true},hits:{}}");
                if ("shards".equals(variant)) return JSONObject.fromObject("{metrics:{_shards:{failed:1},aggregations:{models:{buckets:[]}}},hits:{}}");
                if ("missing".equals(variant)) return JSONObject.fromObject("{metrics:{},hits:{}}");
                return JSONObject.fromObject("{metrics:{error:'upstream_error',message:'模拟上游失败'},hits:{}}");
            }
        if (models) return JSONObject.fromObject("{metrics:{aggregations:{models:{buckets:[{key:'test-model',minutes:{buckets:[{key:1797350400000,doc_count:10,prompt_tokens:{value:1000000},completion_tokens:{value:1200},latency_avg:{value:6000},otps_avg:{value:200}}]}}]}}},hits:{aggregations:{models:{buckets:[]}}}}");
            return JSONObject.fromObject("{metrics:{aggregations:{models:{buckets:[]}}},hits:{aggregations:{models:{buckets:[]}}}}");
        }
    }
}
