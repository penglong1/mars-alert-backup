package com.mars.mvm.controller;

import com.mars.mvm.dao.MvmReportRecordDao;
import junit.framework.TestCase;
import net.sf.json.JSONObject;
import java.lang.reflect.Field;

public class MvmReportRecordControllerTest extends TestCase {
    public void testInvalidFiltersDoNotReachDatabase() {
        MvmReportRecordController controller = new MvmReportRecordController();
        assertFalse(ok(controller.list("", "", null, 0, 20)));
        assertFalse(ok(controller.list("", "", null, 1, 101)));
        assertFalse(ok(controller.list("", "invalid", null, 1, 20)));
        assertFalse(ok(controller.list("", "", "-1", 1, 20)));
        assertFalse(ok(controller.list("", "", "2147483648", 1, 20)));
    }
    public void testValidFiltersArePassedToDao() throws Exception {
        MvmReportRecordController controller = new MvmReportRecordController();
        MvmReportRecordDao dao = new MvmReportRecordDao() {
            public JSONObject list(String uid, String status, Integer id, int page, int size) {
                assertEquals("1383561532", uid); assertEquals("failed", status); assertEquals(Integer.valueOf(12), id);
                assertEquals(2, page); assertEquals(20, size); return JSONObject.fromObject("{items:[],total:0}");
            }
        };
        Field field = MvmReportRecordController.class.getDeclaredField("dao"); field.setAccessible(true); field.set(controller, dao);
        assertTrue(ok(controller.list("1383561532", "failed", "12", 2, 20)));
    }
    private boolean ok(String response) { return JSONObject.fromObject(response).getBoolean("ok"); }
}
