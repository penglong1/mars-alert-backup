package com.mars.crm.controller;

import com.mars.crm.TrinoClient;
import junit.framework.TestCase;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

public class CrmControllerTest extends TestCase {
    public void testParseUidRejectsNonNumeric() {
        assertNull(CrmController.parseUid(null));
        assertNull(CrmController.parseUid(""));
        assertNull(CrmController.parseUid("abc"));
        assertEquals(Long.valueOf(1383689690L), CrmController.parseUid("1383689690"));
    }

    public void testBuildSqlUsesNumericUidWithoutLimit() {
        String sql = CrmController.buildSql(1383689690L, null, null);
        assertTrue(sql.contains("WHERE a.uid = 1383689690"));
        assertFalse(sql.contains("LIMIT"));
        assertFalse(sql.contains("'1383689690'"));
        assertTrue(sql.contains("activity_summary AS summary"));
    }

    public void testBuildSqlAppliesUnixRange() {
        String sql = CrmController.buildSql(1L, Long.valueOf(1000L), Long.valueOf(2000L));
        assertTrue(sql.contains("from_unixtime(1.0)"));
        assertTrue(sql.contains("from_unixtime(2.0)"));
        assertFalse(sql.contains("LIMIT"));
    }

    public void testToObjectsMapsSummary() {
        JSONArray columns = new JSONArray();
        JSONObject summary = new JSONObject();
        summary.put("name", "summary");
        columns.add(summary);
        JSONObject uid = new JSONObject();
        uid.put("name", "uid");
        columns.add(uid);
        JSONArray row = new JSONArray();
        row.add("客户跟进");
        row.add(1383689690L);
        List<JSONArray> pages = new ArrayList<JSONArray>();
        JSONArray data = new JSONArray();
        data.add(row);
        pages.add(data);
        JSONArray items = TrinoClient.toObjects(columns, pages);
        assertEquals(1, items.size());
        assertEquals("客户跟进", items.getJSONObject(0).getString("summary"));
        assertEquals(1383689690L, items.getJSONObject(0).getLong("uid"));
    }

    public void testLastTwelveMonthsIncludesCurrentAndElevenPrior() {
        Calendar now = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        now.set(2026, Calendar.DECEMBER, 28);
        List<String> months = CrmController.lastTwelveMonths(now);
        assertEquals(12, months.size());
        assertEquals("2026-01", months.get(0));
        assertEquals("2026-12", months.get(11));
    }

    public void testBuildBillSqlExcludesOrderAndUsesMonthWindow() {
        String sql = CrmController.buildBillSql(1383689690L, "2026-01", "2026-12");
        assertTrue(sql.contains("WHERE uid = 1383689690"));
        assertTrue(sql.contains("dt >= '2026-01-01'"));
        assertTrue(sql.contains("dt <= '2026-12-01'"));
        assertTrue(sql.contains("income_type <> 'order'"));
        assertTrue(sql.contains("SUM(money) AS amount"));
        assertFalse(sql.contains("'1383689690'"));
    }

    public void testMergeMonthlyAmountsFillsMissingMonthsWithZero() {
        List<String> months = new ArrayList<String>();
        months.add("2026-01");
        months.add("2026-02");
        JSONArray rows = new JSONArray();
        JSONObject row = new JSONObject();
        row.put("month", "2026-02");
        row.put("amount", 12.345);
        rows.add(row);
        JSONArray items = CrmController.mergeMonthlyAmounts(months, rows);
        assertEquals(2, items.size());
        assertEquals("2026-01", items.getJSONObject(0).getString("month"));
        assertEquals(0d, items.getJSONObject(0).getDouble("amount"));
        assertEquals("2026-02", items.getJSONObject(1).getString("month"));
        assertEquals(12.35d, items.getJSONObject(1).getDouble("amount"));
    }
}
