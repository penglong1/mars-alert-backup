package com.mars.mvm.dao;

import com.mars.mvm.entity.MvmReportConfig;
import junit.framework.TestCase;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public class MvmReportRecordDaoTest extends TestCase {
    private String url;
    private MvmReportRecordDao records;
    private MvmReportConfigDao configs;
    private MvmReportConfig config;
    private LocalDate date = LocalDate.parse("2026-12-16");

    protected void setUp() throws Exception {
        Class.forName("org.h2.Driver");
        url = "jdbc:h2:mem:" + UUID.randomUUID().toString() + ";MODE=MySQL;DB_CLOSE_DELAY=-1";
        records = new MvmReportRecordDao() { public Connection getConnection() { return connection(); } };
        configs = new MvmReportConfigDao() { public Connection getConnection() { return connection(); } };
        executeSchema("mvm_report.sql"); executeSchema("mvm_report_records.sql");
        config = new MvmReportConfig(); config.setUid("1383561532"); config.setEnabled(true);
        config.setWebhooks(Arrays.asList("https://example.com/test")); config.setId(configs.save(config));
    }

    protected void tearDown() throws Exception {
        try (Connection conn = connection(); Statement statement = conn.createStatement()) { statement.execute("drop all objects"); }
    }

    public void testClaimAndRecordAreAtomicAndDailyDuplicateIsSkipped() throws Exception {
        MvmReportRecordDao.RunStart first = records.begin(config, date);
        assertTrue(first.id > 0); assertNull(records.begin(config, date));
        assertEquals("2026-12-16", configs.get(config.getId()).getLastSentDate());
        JSONObject running = list().getJSONArray("items").getJSONObject(0);
        assertEquals("running", running.getString("status"));
        assertEquals(config.getId(), running.getInt("report_id"));
        records.finish(first.id, "failed", "DATA_FETCH_FAILED", "数据拉取失败：已重试3次", 4, 0, new JSONArray(), new JSONArray(), "");
        assertNull(records.begin(config, date));
        assertEquals("failed", list().getJSONArray("items").getJSONObject(0).getString("status"));
        assertNotNull(records.begin(config, date.plusDays(1)));
    }

    public void testMissingRecordTableRollsBackClaim() throws Exception {
        try (Connection conn = connection(); Statement statement = conn.createStatement()) { statement.execute("drop table mvm_report_send_record"); }
        try { records.begin(config, date); fail("expected missing table"); } catch (Exception expected) { }
        assertNull(configs.get(config.getId()).getLastSentDate());
    }

    public void testRecordsSurviveConfigurationDeletion() throws Exception {
        MvmReportRecordDao.RunStart run = records.begin(config, date);
        records.finish(run.id, "success", "", "", 1, 2, new JSONArray(), new JSONArray(), "logs/test.json");
        configs.delete(config.getId());
        assertEquals(1, list().getInt("total"));
        JSONObject record = list().getJSONArray("items").getJSONObject(0);
        assertEquals("success", record.getString("status")); assertNotNull(record.get("finished_at"));
    }

    public void testCurrentRecipientIsReadInsideClaimTransaction() throws Exception {
        MvmReportConfig edited = configs.get(config.getId()); edited.setUid("new-customer");
        edited.setWebhooks(Arrays.asList("https://example.com/new")); configs.save(edited);
        MvmReportRecordDao.RunStart run = records.begin(config, date);
        assertEquals("new-customer", run.config.getUid());
        assertEquals("https://example.com/new", run.config.getWebhooks().get(0));
        assertEquals("new-customer", list().getJSONArray("items").getJSONObject(0).getString("uid"));
    }

    public void testPaginationAndUidStatusReportFilters() throws Exception {
        MvmReportRecordDao.RunStart first = records.begin(config, date);
        records.finish(first.id, "failed", "WEBHOOK_FAILED", "HTTP 500", 1, 1, new JSONArray(), new JSONArray(), "");
        records.begin(config, date.plusDays(1));
        JSONObject page = records.list("", "", null, 1, 1);
        assertEquals(2, page.getInt("total")); assertEquals(1, page.getJSONArray("items").size());
        assertEquals(1, records.list(config.getUid(), "failed", config.getId(), 1, 20).getInt("total"));
        assertEquals(0, records.list("no-such-uid", "", null, 1, 20).getInt("total"));
        assertEquals(first.id, records.list("", "", null, 2, 1).getJSONArray("items").getJSONObject(0).getLong("id"));
    }

    public void testDisabledAndRescheduledConfigsAreNotClaimed() throws Exception {
        MvmReportConfig edited = configs.get(config.getId()); edited.setEnabled(false); configs.save(edited);
        assertNull(records.begin(config, date));
        edited.setEnabled(true); edited.setTime("18:00"); configs.save(edited);
        assertNull(records.begin(config, date)); assertEquals(0, list().getInt("total"));
    }

    public void testLegacyCodeTagIsRenamedWhenReading() throws Exception {
        try (Connection conn = connection(); Statement statement = conn.createStatement()) {
            statement.execute("update mvm_report_config set tags_json='[\"code\",\"tpm\"]'");
        }
        assertEquals(Arrays.asList("err_code", "tpm"), configs.get(config.getId()).getTags());
    }

    public void testConcurrentBeginsCreateOnlyOneRecord() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<RunResult>> futures = new ArrayList<Future<RunResult>>();
            for (int i = 0; i < 16; i++) futures.add(pool.submit(new Callable<RunResult>() {
                public RunResult call() throws Exception { return new RunResult(records.begin(config, date) != null); }
            }));
            int winners = 0;
            for (Future<RunResult> future : futures) if (future.get().started) winners++;
            assertEquals(1, winners); assertEquals(1, list().getInt("total"));
        } finally { pool.shutdownNow(); }
    }

    public void testConsolidatedScriptsUpgradeOldRowsAndCanBeRepeated() throws Exception {
        MvmReportRecordDao.RunStart run = records.begin(config, date);
        try (Connection conn = connection(); Statement statement = conn.createStatement()) {
            statement.execute("alter table mvm_report_config modify column last_sent_date date null");
            statement.execute("alter table mvm_report_send_record modify column finished_at datetime null");
            statement.execute("update mvm_report_config set last_sent_date=null");
            statement.execute("update mvm_report_send_record set finished_at=null");
        }
        for (int i = 0; i < 2; i++) {
            executeSchema("mvm_report.sql");
            executeSchema("mvm_report_records.sql");
        }
        assertEquals(config.getUid(), configs.get(config.getId()).getUid());
        assertEquals(config.getWebhooks(), configs.get(config.getId()).getWebhooks());
        assertEquals(1, list().getInt("total"));
        assertEquals(run.id, list().getJSONArray("items").getJSONObject(0).getLong("id"));
        try (Connection conn = connection(); Statement statement = conn.createStatement();
             ResultSet rs = statement.executeQuery("select last_sent_date from mvm_report_config")) {
            assertTrue(rs.next());
            assertEquals("1970-01-01", rs.getString(1));
        }
        try (Connection conn = connection(); Statement statement = conn.createStatement();
             ResultSet rs = statement.executeQuery("select finished_at from mvm_report_send_record")) {
            assertTrue(rs.next());
            assertTrue(rs.getString(1).startsWith("1970-01-01 00:00:00"));
        }
    }

    private static class RunResult {
        private final boolean started;
        private RunResult(boolean started) { this.started = started; }
    }

    private JSONObject list() throws Exception { return records.list("", "", null, 1, 20); }
    private Connection connection() {
        try { return DriverManager.getConnection(url, "sa", ""); }
        catch (Exception e) { throw new RuntimeException(e); }
    }
    private void executeSchema(String name) throws Exception {
        String ddl = new String(Files.readAllBytes(Paths.get(System.getProperty("basedir"), "sql", name)), "UTF-8");
        try (Connection conn = connection(); Statement statement = conn.createStatement()) {
            for (String part : ddl.replaceAll("(?m)^--[^\\r\\n]*", "").split(";")) {
                String sql = part.trim();
                if (sql.length() == 0 || sql.startsWith("USE ")) continue;
                // H2 accepts one MODIFY COLUMN per ALTER; MySQL runs the original combined ALTER.
                if (sql.startsWith("ALTER TABLE")) {
                    int modify = sql.indexOf("MODIFY COLUMN");
                    if (modify < 0) { statement.execute(sql); continue; }
                    String prefix = sql.substring(0, modify);
                    for (String column : sql.substring(modify).split(",\\s*\\n\\s*(?=MODIFY COLUMN)")) {
                        statement.execute(prefix + column);
                    }
                } else {
                    statement.execute(sql);
                }
            }
        }
    }
}
