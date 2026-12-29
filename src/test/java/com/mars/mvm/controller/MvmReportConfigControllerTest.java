package com.mars.mvm.controller;

import com.mars.mvm.dao.MvmReportConfigDao;
import com.mars.mvm.entity.MvmReportConfig;
import junit.framework.TestCase;
import net.sf.json.JSONObject;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class MvmReportConfigControllerTest extends TestCase {
    private MvmReportConfigController controller;
    private MemoryDao dao;

    protected void setUp() throws Exception {
        controller = new MvmReportConfigController();
        dao = new MemoryDao();
        Field field = MvmReportConfigController.class.getDeclaredField("dao");
        field.setAccessible(true);
        field.set(controller, dao);
    }

    public void testMultipleReportsForSameUidCanBeReadUpdatedAndDeletedIndependently() {
        JSONObject first = success(controller.save(input(null, "09:00").toString()));
        JSONObject second = success(controller.save(input(null, "18:00").toString()));
        int firstId = first.getInt("id"), secondId = second.getInt("id");
        assertTrue(firstId > 0);
        assertTrue(secondId > firstId);
        assertEquals(2, JSONObject.fromObject(controller.list()).getJSONArray("data").size());
        assertEquals("18:00", success(controller.get(String.valueOf(secondId))).getString("time"));

        dao.rows.get(firstId).setLastSentDate("2026-12-16");
        JSONObject changed = input(firstId, "10:15");
        changed.put("uid", "another-customer");
        changed.put("topn", 20);
        JSONObject saved = success(controller.save(changed.toString()));
        assertEquals(firstId, saved.getInt("id"));
        assertEquals("10:15", saved.getString("time"));
        assertEquals("2026-12-16", saved.getString("last_sent_date"));
        assertEquals("1383561532", dao.rows.get(secondId).getUid());
        assertEquals("18:00", dao.rows.get(secondId).getTime());
        assertEquals(5, dao.rows.get(secondId).getTopn());

        assertEquals(firstId, success(controller.delete(String.valueOf(firstId))).getInt("id"));
        assertFalse(JSONObject.fromObject(controller.get(String.valueOf(firstId))).getBoolean("ok"));
        assertFalse(JSONObject.fromObject(controller.delete(String.valueOf(firstId))).getBoolean("ok"));
        assertEquals(1, dao.rows.size());
        assertEquals(secondId, success(controller.get(String.valueOf(secondId))).getInt("id"));
    }

    public void testMissingUpdateDoesNotCreateAndMissingIdDoesNotDelete() {
        assertFalse(JSONObject.fromObject(controller.save(input(42, "09:00").toString())).getBoolean("ok"));
        assertFalse(JSONObject.fromObject(controller.delete("42")).getBoolean("ok"));
        assertTrue(dao.rows.isEmpty());
    }

    public void testInvalidIdsNeverCreateOrWrite() {
        for (String id : new String[]{"0", "-1", "abc", "1.5", "2147483648"}) {
            assertFalse(JSONObject.fromObject(controller.get(id)).getBoolean("ok"));
            assertFalse(JSONObject.fromObject(controller.delete(id)).getBoolean("ok"));
            JSONObject invalid = input(null, "09:00"); invalid.put("id", id);
            assertFalse(JSONObject.fromObject(controller.save(invalid.toString())).getBoolean("ok"));
        }
        assertTrue(dao.rows.isEmpty());
    }

    public void testEmptyListAndLegacyGetDoNotCreatePlaceholderReports() {
        assertEquals(0, JSONObject.fromObject(controller.list()).getJSONArray("data").size());
        assertEquals(0, success(controller.get(null)).getInt("id"));
        assertTrue(dao.rows.isEmpty());
    }

    public void testDefaultsAndWebhookAliasArePreserved() {
        JSONObject body = input(null, "09:00");
        body.put("webhook", body.remove("webhooks"));
        body.remove("topn");
        JSONObject saved = success(controller.save(body.toString()));
        assertEquals(5, saved.getInt("topn"));
        assertEquals(saved.getJSONArray("webhook"), saved.getJSONArray("webhooks"));
        assertEquals("tps", saved.getJSONArray("tags").getString(1));
        assertEquals("hit_rate", saved.getJSONArray("tags").getString(2));
        assertEquals(saved.getInt("id"), success(controller.get(null)).getInt("id"));
    }

    public void testValidationRejectsInvalidConfigs() {
        assertFalse(JSONObject.fromObject(controller.save("null")).getBoolean("ok"));
        for (String field : new String[]{"uid", "tags", "webhooks", "time", "topn"}) {
            JSONObject body = input(null, "09:00");
            body.put(field, "topn".equals(field) ? -1 : "");
            assertFalse(field, JSONObject.fromObject(controller.save(body.toString())).getBoolean("ok"));
        }
        JSONObject removedMetric = input(null, "09:00");
        removedMetric.put("tags", Arrays.asList("requests"));
        assertFalse(JSONObject.fromObject(controller.save(removedMetric.toString())).getBoolean("ok"));
        JSONObject legacyCode = input(null, "09:00");
        legacyCode.put("tags", Arrays.asList("code"));
        JSONObject normalized = success(controller.save(legacyCode.toString()));
        assertEquals("err_code", normalized.getJSONArray("tags").getString(0));
        assertEquals(1, dao.rows.size());
    }

    private JSONObject input(Integer id, String time) {
        JSONObject body = JSONObject.fromObject("{uid:'1383561532',webhooks:['https://example.com/hooks/test'],tags:['tpm','tps','hit_rate','200_rate'],extend:false,enabled:true}");
        body.put("time", time);
        if (id != null) body.put("id", id);
        return body;
    }

    private JSONObject success(String body) {
        JSONObject response = JSONObject.fromObject(body);
        assertTrue(response.toString(), response.getBoolean("ok"));
        return response.getJSONObject("data");
    }

    private static class MemoryDao extends MvmReportConfigDao {
        private final Map<Integer, MvmReportConfig> rows = new LinkedHashMap<Integer, MvmReportConfig>();
        private int nextId = 1;
        public List<MvmReportConfig> list() { return new ArrayList<MvmReportConfig>(rows.values()); }
        public MvmReportConfig get(int id) { return rows.get(id); }
        public int save(MvmReportConfig config) {
            if (config.getId() == 0) config.setId(nextId++);
            MvmReportConfig previous = rows.get(config.getId());
            if (previous != null) config.setLastSentDate(previous.getLastSentDate());
            rows.put(config.getId(), config);
            return config.getId();
        }
        public int delete(int id) { return rows.remove(id) == null ? 0 : 1; }
    }
}
