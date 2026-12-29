package com.mars.whiteboard.controller;

import com.mars.whiteboard.dao.WhiteboardDao;
import com.mars.whiteboard.entity.WhiteboardItem;
import junit.framework.TestCase;
import net.sf.json.JSONObject;

import javax.servlet.http.HttpServletRequest;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class WhiteboardControllerTest extends TestCase {
    private WhiteboardController controller;
    private MemoryWhiteboardDao dao;

    protected void setUp() throws Exception {
        controller = new WhiteboardController();
        dao = new MemoryWhiteboardDao();
        Field field = WhiteboardController.class.getDeclaredField("whiteboardDao");
        field.setAccessible(true);
        field.set(controller, dao);
    }

    public void testUpdateRequiresIdContentAndKnownCategory() {
        assertError("id is required", controller.update("{\"content\":\"x\"}", request(null)));
        assertError("id is required", controller.update("{\"id\":0,\"content\":\"x\"}", request(null)));
        assertError("id is invalid", controller.update("{\"id\":\"abc\",\"content\":\"x\"}", request(null)));
        assertError("content is required", controller.update("{\"id\":1}", request(null)));
        assertError("content is required", controller.update("{\"id\":1,\"content\":null}", request(null)));
        assertError("category must be troubleshoot, resource or development",
                controller.update("{\"id\":1,\"content\":\"x\",\"category\":\"other\"}", request(null)));
        assertError("uid is too long", controller.update(
                "{\"id\":1,\"content\":\"x\",\"uid\":\"" + repeat('u', 33) + "\"}", request(null)));
        assertError("invalid json", controller.update("[", request(null)));
        assertEquals(0, dao.updateCalls);
    }

    public void testUpdateRejectsMissingAndMismatchedUidWithoutWriting() {
        dao.put(sample(1L, "1001", "troubleshoot", "old"));
        assertError("item not found", controller.update("{\"id\":9,\"content\":\"x\"}", request(null)));
        assertError("item not found", controller.update(
                "{\"id\":1,\"uid\":\"9999\",\"content\":\"x\"}", request(null)));
        assertEquals(0, dao.updateCalls);
        assertEquals("old", dao.findStored(1L).getContent());
        assertEquals("troubleshoot", dao.findStored(1L).getCategory());
    }

    public void testUpdateRewritesContentAndOptionalCategory() {
        dao.put(sample(1L, "1001", "troubleshoot", "old"));
        String body = "{\"id\":1,\"uid\":\"1001\",\"content\":\"  新内容  \",\"category\":\" development \",\"demand_side\":\"qiniu\",\"scheduled_date\":\"2026-11-12\"}";
        JSONObject result = JSONObject.fromObject(controller.update(body, request(null)));
        assertEquals(0, result.getInt("code"));
        assertFalse(result.has("msg"));
        JSONObject data = result.getJSONObject("data");
        assertEquals(1L, data.getLong("id"));
        assertEquals("1001", data.getString("uid"));
        assertEquals("development", data.getString("category"));
        assertEquals("新内容", data.getString("content"));
        assertEquals("processing", data.getString("status"));
        assertEquals("zhangsan", data.getString("created_by"));
        assertEquals("qiniu", data.getString("demand_side"));
        assertEquals("2026-11-12", data.getString("scheduled_date"));
        assertEquals("2026-10-30 10:00:00", data.getString("updated_at"));
        assertEquals(1, dao.updateCalls);
        assertEquals("新内容", dao.findStored(1L).getContent());
        assertEquals("development", dao.findStored(1L).getCategory());
        assertEquals("qiniu", dao.findStored(1L).getDemandSide());
        assertEquals("2026-11-12", dao.findStored(1L).getScheduledDate());
    }

    public void testUpdateCanChangeSubmitterAndClearSchedule() {
        WhiteboardItem item = sample(3L, "1001", "development", "old");
        item.setDemandSide("customer");
        item.setScheduledDate("2026-11-12");
        dao.put(item);
        JSONObject result = JSONObject.fromObject(controller.update(
                "{\"id\":3,\"content\":\"new\",\"created_by\":\"lisi\",\"demand_side\":\"supplier\",\"scheduled_date\":null}", request(null)));
        assertEquals(0, result.getInt("code"));
        assertEquals("lisi", result.getJSONObject("data").getString("created_by"));
        assertEquals("supplier", result.getJSONObject("data").getString("demand_side"));
        assertEquals("", result.getJSONObject("data").getString("scheduled_date"));
        assertNull(dao.findStored(3L).getScheduledDate());
    }

    public void testUpdateKeepsCategoryWhenOmittedAndClearsBlankContent() {
        dao.put(sample(1L, "1001", "resource", "old"));
        JSONObject result = JSONObject.fromObject(controller.update(
                "{\"id\":1,\"content\":\"   \",\"category\":\"\"}", request(null)));
        assertEquals(0, result.getInt("code"));
        assertEquals("", result.getJSONObject("data").getString("content"));
        assertEquals("resource", result.getJSONObject("data").getString("category"));
        assertNull(dao.findStored(1L).getContent());
        assertEquals("resource", dao.findStored(1L).getCategory());
    }

    public void testUpdateAcceptsFormFields() {
        dao.put(sample(2L, "1001", "troubleshoot", "old"));
        Map<String, String> params = new HashMap<String, String>();
        params.put("id", "2");
        params.put("content", "from form");
        params.put("category", "resource");
        JSONObject result = JSONObject.fromObject(controller.update(null, request(params)));
        assertEquals(0, result.getInt("code"));
        assertEquals("from form", result.getJSONObject("data").getString("content"));
        assertEquals("resource", result.getJSONObject("data").getString("category"));
    }

    public void testUpdateReturnsErrWhenRowDisappearsAfterWrite() {
        dao.put(sample(1L, "1001", "troubleshoot", "old"));
        dao.hideAfterUpdate = true;
        assertError("err", controller.update("{\"id\":1,\"content\":\"x\"}", request(null)));
        assertEquals(1, dao.updateCalls);
    }

    public void testDeleteRequiresIdAndMatchingUid() {
        dao.put(sample(5L, "1001", "troubleshoot", "keep"));
        assertError("id is required", controller.delete("{}", request(null)));
        assertError("id is required", controller.delete("{\"id\":-1}", request(null)));
        assertError("id is invalid", controller.delete("{\"id\":\"nope\"}", request(null)));
        assertError("uid is too long", controller.delete(
                "{\"id\":5,\"uid\":\"" + repeat('u', 33) + "\"}", request(null)));
        assertError("invalid json", controller.delete("{", request(null)));
        assertError("item not found", controller.delete("{\"id\":8}", request(null)));
        assertError("item not found", controller.delete("{\"id\":5,\"uid\":\"9999\"}", request(null)));
        assertEquals(0, dao.deleteCalls);
        assertNotNull(dao.findStored(5L));
    }

    public void testDeleteRemovesRowAndReturnsId() {
        dao.put(sample(5L, "1001", "troubleshoot", "gone"));
        JSONObject result = JSONObject.fromObject(controller.delete(
                "{\"id\":5,\"uid\":\"1001\"}", request(null)));
        assertEquals(0, result.getInt("code"));
        assertFalse(result.has("msg"));
        JSONObject data = result.getJSONObject("data");
        assertEquals(5L, data.getLong("id"));
        assertEquals(1, data.size());
        assertNull(dao.findStored(5L));
        assertEquals(1, dao.deleteCalls);
    }

    public void testDeleteWithoutUidAndFromForm() {
        dao.put(sample(6L, "1001", "development", "form"));
        Map<String, String> params = new HashMap<String, String>();
        params.put("id", "6.0");
        JSONObject result = JSONObject.fromObject(controller.delete("  ", request(params)));
        assertEquals(0, result.getInt("code"));
        assertEquals(6L, result.getJSONObject("data").getLong("id"));
        assertNull(dao.findStored(6L));
    }

    public void testDeleteReturnsNotFoundWhenRowDisappears() {
        dao.put(sample(7L, "1001", "resource", "race"));
        dao.hideBeforeDelete = true;
        assertError("item not found", controller.delete("{\"id\":7}", request(null)));
        assertEquals(1, dao.deleteCalls);
    }

    private static void assertError(String msg, String body) {
        JSONObject result = JSONObject.fromObject(body);
        assertEquals(1, result.getInt("code"));
        assertEquals(msg, result.getString("msg"));
        assertFalse(result.has("data"));
    }

    private static WhiteboardItem sample(long id, String uid, String category, String content) {
        WhiteboardItem item = new WhiteboardItem();
        item.setId(id);
        item.setUid(uid);
        item.setCategory(category);
        item.setContent(content);
        item.setStatus("processing");
        item.setCreatedAt("2026-10-30 08:00:00");
        item.setUpdatedAt("2026-10-30 08:00:00");
        item.setCreatedBy("zhangsan");
        return item;
    }

    private static String repeat(char ch, int count) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < count; i++) {
            builder.append(ch);
        }
        return builder.toString();
    }

    private static HttpServletRequest request(final Map<String, String> params) {
        final Map<String, String> values = params == null ? new HashMap<String, String>() : params;
        return (HttpServletRequest) Proxy.newProxyInstance(
                HttpServletRequest.class.getClassLoader(),
                new Class<?>[]{HttpServletRequest.class},
                new InvocationHandler() {
                    public Object invoke(Object proxy, Method method, Object[] args) {
                        if ("getParameter".equals(method.getName())) {
                            return values.get(String.valueOf(args[0]));
                        }
                        Class<?> type = method.getReturnType();
                        if (type == boolean.class) {
                            return Boolean.FALSE;
                        }
                        if (type == int.class) {
                            return Integer.valueOf(0);
                        }
                        if (type == long.class) {
                            return Long.valueOf(0L);
                        }
                        return null;
                    }
                });
    }

    private static final class MemoryWhiteboardDao extends WhiteboardDao {
        private final Map<Long, WhiteboardItem> rows = new LinkedHashMap<Long, WhiteboardItem>();
        private int updateCalls;
        private int deleteCalls;
        private boolean hideAfterUpdate;
        private boolean hideBeforeDelete;

        private void put(WhiteboardItem item) {
            rows.put(Long.valueOf(item.getId()), copy(item));
        }

        private WhiteboardItem findStored(long id) {
            return rows.get(Long.valueOf(id));
        }

        @Override
        public WhiteboardItem findById(long id) {
            WhiteboardItem item = rows.get(Long.valueOf(id));
            return item == null ? null : copy(item);
        }

        @Override
        public int updateContent(long id, String content, String category, String createdBy,
                                 String demandSide, String scheduledDate) {
            updateCalls++;
            WhiteboardItem item = rows.get(Long.valueOf(id));
            if (item == null) {
                return 0;
            }
            item.setContent(content == null || content.length() == 0 ? null : content);
            if (category != null) {
                item.setCategory(category);
            }
            item.setCreatedBy(createdBy);
            item.setDemandSide(demandSide);
            item.setScheduledDate(scheduledDate);
            item.setUpdatedAt("2026-10-30 10:00:00");
            if (hideAfterUpdate) {
                rows.remove(Long.valueOf(id));
            }
            return 1;
        }

        @Override
        public int deleteById(long id) {
            deleteCalls++;
            if (hideBeforeDelete) {
                rows.remove(Long.valueOf(id));
                return 0;
            }
            return rows.remove(Long.valueOf(id)) == null ? 0 : 1;
        }

        private static WhiteboardItem copy(WhiteboardItem src) {
            WhiteboardItem item = new WhiteboardItem();
            item.setId(src.getId());
            item.setUid(src.getUid());
            item.setCategory(src.getCategory());
            item.setContent(src.getContent());
            item.setStatus(src.getStatus());
            item.setCreatedAt(src.getCreatedAt());
            item.setUpdatedAt(src.getUpdatedAt());
            item.setCreatedBy(src.getCreatedBy());
            item.setDemandSide(src.getDemandSide());
            item.setScheduledDate(src.getScheduledDate());
            return item;
        }
    }
}
