package com.mars.whiteboard.controller;

import com.mars.whiteboard.dao.WhiteboardDao;
import com.mars.whiteboard.entity.WhiteboardItem;
import net.sf.json.JSONArray;
import net.sf.json.JSONException;
import net.sf.json.JSONObject;
import net.sf.json.util.JSONUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.List;

/**
 * 客户白板。给 mars 的 /tamtickets/whiteboard 页面使用，风格对齐
 * api/mars_alert/mvm 与 api/mars_alert/qq/tam：无独立登录态，由 mars 站点代理后调用。
 * 库表字段 item_status 在响应里叫 status；content 为 NULL 时返回空串。
 */
@RestController
@CrossOrigin
public class WhiteboardController {
    private static final Logger logger = LoggerFactory.getLogger(WhiteboardController.class);
    private static final int UID_MAX = 32;
    private static final int CREATED_BY_MAX = 64;
    private static final int CONTENT_MAX = 2000;

    @Autowired
    private WhiteboardDao whiteboardDao;

    @RequestMapping(value = "api/mars_alert/whiteboard/items", method = RequestMethod.GET,
            produces = "application/json;charset=UTF-8")
    public String list(@RequestParam(required = false) String uid,
                       @RequestParam(required = false) String category) {
        logger.info("[api/mars_alert/whiteboard/items] list uid={} category={}", uid, category);
        try {
            String normalizedUid = normalizeUid(uid);
            if (normalizedUid == null) {
                return error("uid is required");
            }
            if (normalizedUid.length() > UID_MAX) {
                return error("uid is too long");
            }
            String normalizedCategory = normalizeOptionalCategory(category);
            if (normalizedCategory == null) {
                return error("category must be troubleshoot, resource or development");
            }
            List<WhiteboardItem> items = whiteboardDao.listByUid(normalizedUid,
                    normalizedCategory.length() == 0 ? null : normalizedCategory);
            JSONArray data = new JSONArray();
            for (WhiteboardItem item : items) {
                data.add(item.toJson());
            }
            return ok(data);
        } catch (Exception e) {
            logger.error("[api/mars_alert/whiteboard/items] list err", e);
            return error("err");
        }
    }

    @RequestMapping(value = "api/mars_alert/whiteboard/items", method = RequestMethod.POST,
            produces = "application/json;charset=UTF-8")
    public String create(@RequestBody(required = false) String body, HttpServletRequest request) {
        logger.info("[api/mars_alert/whiteboard/items] create body={}", body);
        try {
            JSONObject bodyJson = parseBody(body);
            String uid = normalizeUid(field(request, bodyJson, "uid"));
            if (uid == null) {
                return error("uid is required");
            }
            if (uid.length() > UID_MAX) {
                return error("uid is too long");
            }
            String category = field(request, bodyJson, "category");
            category = category == null ? "" : category.trim();
            if (!allowedCategory(category)) {
                return error("category must be troubleshoot, resource or development");
            }
            String content = field(request, bodyJson, "content");
            if (content != null) {
                content = content.trim();
            }
            if (content == null || content.length() == 0) {
                return error("content is required");
            }
            if (content.length() > CONTENT_MAX) {
                return error("content is too long");
            }
            String createdBy = firstNonBlank(request, bodyJson, "created_by", "createdBy", "username");
            if (createdBy.length() == 0) {
                return error("created_by is required");
            }
            if (createdBy.length() > CREATED_BY_MAX) {
                return error("created_by is too long");
            }
            String demandSide = demandSide(field(request, bodyJson, "demand_side"), category);
            String scheduledDate = scheduledDate(field(request, bodyJson, "scheduled_date"), category);
            long id = whiteboardDao.insert(uid, category, content, createdBy, demandSide, scheduledDate);
            WhiteboardItem item = whiteboardDao.findById(id);
            if (item == null) {
                return error("err");
            }
            return ok(item.toJson());
        } catch (JSONException e) {
            logger.error("[api/mars_alert/whiteboard/items] create invalid json", e);
            return error("invalid json");
        } catch (Exception e) {
            logger.error("[api/mars_alert/whiteboard/items] create err", e);
            return error("err");
        }
    }

    @RequestMapping(value = "api/mars_alert/whiteboard/items/status", method = RequestMethod.POST,
            produces = "application/json;charset=UTF-8")
    public String updateStatus(@RequestBody(required = false) String body, HttpServletRequest request) {
        logger.info("[api/mars_alert/whiteboard/items/status] body={}", body);
        try {
            JSONObject bodyJson = parseBody(body);
            Long id = longField(request, bodyJson, "id");
            if (id == null || id.longValue() <= 0) {
                return error("id is required");
            }
            String status = field(request, bodyJson, "status");
            status = status == null ? "" : status.trim();
            if (!allowedStatus(status)) {
                return error("status must be processing or done");
            }
            String uid = normalizeUid(field(request, bodyJson, "uid"));
            if (uid != null && uid.length() > UID_MAX) {
                return error("uid is too long");
            }
            WhiteboardItem existing = whiteboardDao.findById(id.longValue());
            if (existing == null || (uid != null && !uid.equals(existing.getUid()))) {
                return error("item not found");
            }
            if (whiteboardDao.updateStatus(id.longValue(), status) == 0) {
                return error("item not found");
            }
            WhiteboardItem item = whiteboardDao.findById(id.longValue());
            if (item == null) {
                return error("err");
            }
            return ok(item.toJson());
        } catch (JSONException e) {
            logger.error("[api/mars_alert/whiteboard/items/status] invalid json", e);
            return error("invalid json");
        } catch (NumberFormatException e) {
            return error("id is invalid");
        } catch (Exception e) {
            logger.error("[api/mars_alert/whiteboard/items/status] err", e);
            return error("err");
        }
    }

    @RequestMapping(value = "api/mars_alert/whiteboard/items/update", method = RequestMethod.POST,
            produces = "application/json;charset=UTF-8")
    public String update(@RequestBody(required = false) String body, HttpServletRequest request) {
        logger.info("[api/mars_alert/whiteboard/items/update] body={}", body);
        try {
            JSONObject bodyJson = parseBody(body);
            Long id = longField(request, bodyJson, "id");
            if (id == null || id.longValue() <= 0) {
                return error("id is required");
            }
            String content = field(request, bodyJson, "content");
            if (content == null) {
                return error("content is required");
            }
            content = content.trim();
            if (content.length() > CONTENT_MAX) {
                return error("content is too long");
            }
            String category = normalizeOptionalCategory(field(request, bodyJson, "category"));
            if (category == null) {
                return error("category must be troubleshoot, resource or development");
            }
            String uid = normalizeUid(field(request, bodyJson, "uid"));
            if (uid != null && uid.length() > UID_MAX) {
                return error("uid is too long");
            }
            WhiteboardItem existing = whiteboardDao.findById(id.longValue());
            if (existing == null || (uid != null && !uid.equals(existing.getUid()))) {
                return error("item not found");
            }
            String createdBy = firstNonBlank(request, bodyJson, "created_by", "createdBy", "username");
            if (createdBy.length() == 0) createdBy = existing.getCreatedBy();
            if (createdBy.length() > CREATED_BY_MAX) {
                return error("created_by is too long");
            }
            String categoryToWrite = category.length() == 0 ? null : category;
            String effectiveCategory = categoryToWrite == null ? existing.getCategory() : categoryToWrite;
            String demandSide = demandSide(field(request, bodyJson, "demand_side"), effectiveCategory,
                    existing.getDemandSide());
            boolean hasScheduledDate = (bodyJson != null && bodyJson.has("scheduled_date")) ||
                    request.getParameter("scheduled_date") != null;
            String scheduledDate = scheduledDate(field(request, bodyJson, "scheduled_date"), effectiveCategory,
                    hasScheduledDate ? null : existing.getScheduledDate());
            if (whiteboardDao.updateContent(id.longValue(), content, categoryToWrite, createdBy,
                    demandSide, scheduledDate) == 0) {
                return error("item not found");
            }
            WhiteboardItem item = whiteboardDao.findById(id.longValue());
            if (item == null) {
                return error("err");
            }
            return ok(item.toJson());
        } catch (JSONException e) {
            logger.error("[api/mars_alert/whiteboard/items/update] invalid json", e);
            return error("invalid json");
        } catch (NumberFormatException e) {
            return error("id is invalid");
        } catch (Exception e) {
            logger.error("[api/mars_alert/whiteboard/items/update] err", e);
            return error("err");
        }
    }

    @RequestMapping(value = "api/mars_alert/whiteboard/items/delete", method = RequestMethod.POST,
            produces = "application/json;charset=UTF-8")
    public String delete(@RequestBody(required = false) String body, HttpServletRequest request) {
        logger.info("[api/mars_alert/whiteboard/items/delete] body={}", body);
        try {
            JSONObject bodyJson = parseBody(body);
            Long id = longField(request, bodyJson, "id");
            if (id == null || id.longValue() <= 0) {
                return error("id is required");
            }
            String uid = normalizeUid(field(request, bodyJson, "uid"));
            if (uid != null && uid.length() > UID_MAX) {
                return error("uid is too long");
            }
            WhiteboardItem existing = whiteboardDao.findById(id.longValue());
            if (existing == null || (uid != null && !uid.equals(existing.getUid()))) {
                return error("item not found");
            }
            if (whiteboardDao.deleteById(id.longValue()) == 0) {
                return error("item not found");
            }
            JSONObject data = new JSONObject();
            data.put("id", id.longValue());
            return ok(data);
        } catch (JSONException e) {
            logger.error("[api/mars_alert/whiteboard/items/delete] invalid json", e);
            return error("invalid json");
        } catch (NumberFormatException e) {
            return error("id is invalid");
        } catch (Exception e) {
            logger.error("[api/mars_alert/whiteboard/items/delete] err", e);
            return error("err");
        }
    }

    public static boolean allowedCategory(String category) {
        return "troubleshoot".equals(category) || "resource".equals(category) || "development".equals(category);
    }

    public static boolean allowedStatus(String status) {
        return "processing".equals(status) || "done".equals(status);
    }

    public static boolean allowedDemandSide(String demandSide) {
        return "customer".equals(demandSide) || "qiniu".equals(demandSide) || "supplier".equals(demandSide);
    }

    private static String demandSide(String value, String category) {
        return demandSide(value, category, null);
    }

    private static String demandSide(String value, String category, String fallback) {
        if (!"development".equals(category)) {
            return null;
        }
        String normalized = value == null || value.trim().length() == 0 ? fallback : value.trim();
        if (!allowedDemandSide(normalized)) {
            throw new IllegalArgumentException("demand_side must be customer, qiniu or supplier");
        }
        return normalized;
    }

    private static String scheduledDate(String value, String category) {
        return scheduledDate(value, category, null);
    }

    private static String scheduledDate(String value, String category, String fallback) {
        if (!"development".equals(category)) {
            return null;
        }
        if (value == null || value.trim().length() == 0) {
            return value == null ? fallback : null;
        }
        String normalized = value.trim();
        if (!normalized.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new IllegalArgumentException("scheduled_date must be yyyy-MM-dd");
        }
        return normalized;
    }

    private static String normalizeUid(String uid) {
        if (uid == null) {
            return null;
        }
        String value = uid.trim();
        return value.length() == 0 ? null : value;
    }

    /** @return empty string when omitted, null when present but invalid */
    private static String normalizeOptionalCategory(String category) {
        if (category == null || category.trim().length() == 0) {
            return "";
        }
        String value = category.trim();
        return allowedCategory(value) ? value : null;
    }

    private static JSONObject parseBody(String body) {
        if (body == null) {
            return null;
        }
        String trimmed = body.trim();
        if (trimmed.length() == 0) {
            return null;
        }
        if (trimmed.charAt(0) != '{') {
            throw new JSONException("invalid json");
        }
        return JSONObject.fromObject(trimmed);
    }

    private static String field(HttpServletRequest request, JSONObject body, String name) {
        if (body != null && body.has(name)) {
            Object value = body.get(name);
            // json-lib 把 JSON null 解析成 isNullObject 的 JSONObject，不是 JSONNull。
            if (!JSONUtils.isNull(value)) {
                return String.valueOf(value);
            }
            return null;
        }
        return request.getParameter(name);
    }

    private static String firstNonBlank(HttpServletRequest request, JSONObject body, String... names) {
        for (int i = 0; i < names.length; i++) {
            String value = field(request, body, names[i]);
            if (value != null && value.trim().length() > 0) {
                return value.trim();
            }
        }
        return "";
    }

    private static Long longField(HttpServletRequest request, JSONObject body, String name) {
        String value = field(request, body, name);
        if (value == null || value.trim().length() == 0) {
            return null;
        }
        String text = value.trim();
        int dot = text.indexOf('.');
        if (dot > 0 && text.substring(dot + 1).matches("0+")) {
            text = text.substring(0, dot);
        }
        return Long.valueOf(text);
    }

    private static String ok(Object data) {
        JSONObject result = new JSONObject();
        result.put("code", 0);
        result.put("data", data);
        return result.toString();
    }

    private static String error(String msg) {
        JSONObject result = new JSONObject();
        result.put("code", 1);
        result.put("msg", msg);
        return result.toString();
    }
}
