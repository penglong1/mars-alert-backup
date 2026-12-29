package com.mars.whiteboard.entity;

import com.mars.whiteboard.controller.WhiteboardController;
import junit.framework.TestCase;
import net.sf.json.JSONObject;

public class WhiteboardItemTest extends TestCase {
    public void testNullContentBecomesEmptyStringAndStatusUsesApiName() {
        WhiteboardItem item = new WhiteboardItem();
        item.setId(7L);
        item.setUid("1001");
        item.setCategory("troubleshoot");
        item.setContent(null);
        item.setStatus("processing");
        item.setCreatedAt("2026-10-30 08:00:00.0");
        item.setUpdatedAt("2026-10-30T09:00:00+08:00");
        item.setCreatedBy("zhangsan");

        JSONObject json = item.toJson();
        assertEquals(7L, json.getLong("id"));
        assertEquals("1001", json.getString("uid"));
        assertEquals("troubleshoot", json.getString("category"));
        assertEquals("", json.getString("content"));
        assertEquals("processing", json.getString("status"));
        assertFalse(json.has("item_status"));
        assertEquals("2026-10-30 08:00:00", json.getString("created_at"));
        assertEquals("2026-10-30 09:00:00", json.getString("updated_at"));
        assertEquals("zhangsan", json.getString("created_by"));
    }

    public void testNullTextFieldsBecomeEmptyStrings() {
        JSONObject json = new WhiteboardItem().toJson();
        assertEquals("", json.getString("uid"));
        assertEquals("", json.getString("category"));
        assertEquals("", json.getString("content"));
        assertEquals("", json.getString("status"));
        assertEquals("", json.getString("created_at"));
        assertEquals("", json.getString("updated_at"));
        assertEquals("", json.getString("created_by"));
    }

    public void testCategoryAndStatusWhitelist() {
        assertTrue(WhiteboardController.allowedCategory("troubleshoot"));
        assertTrue(WhiteboardController.allowedCategory("resource"));
        assertTrue(WhiteboardController.allowedCategory("development"));
        assertFalse(WhiteboardController.allowedCategory("other"));
        assertFalse(WhiteboardController.allowedCategory(""));
        assertTrue(WhiteboardController.allowedStatus("processing"));
        assertTrue(WhiteboardController.allowedStatus("done"));
        assertFalse(WhiteboardController.allowedStatus("closed"));
    }
}
