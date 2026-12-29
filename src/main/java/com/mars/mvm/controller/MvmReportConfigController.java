package com.mars.mvm.controller;

import com.mars.mvm.dao.MvmReportConfigDao;
import com.mars.mvm.entity.MvmReportConfig;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import net.sf.json.util.JSONUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@RestController
public class MvmReportConfigController {
    private static final Pattern TIME = Pattern.compile("^(?:[01]\\d|2[0-3]):[0-5]\\d$");
    private static final Pattern WEBHOOK = Pattern.compile("^https?://.+");

    @Autowired
    private MvmReportConfigDao dao;

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/report-config", method = RequestMethod.GET, produces = "application/json;charset=UTF-8")
    public String get(@RequestParam(required = false) String id) {
        try {
            MvmReportConfig config = dao.get(id == null ? 1 : parseId(id));
            if (config == null && id != null) return error("报告不存在");
            return success(toJson(config == null ? new MvmReportConfig() : config));
        } catch (Exception e) {
            return error(e);
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/report-configs", method = RequestMethod.GET, produces = "application/json;charset=UTF-8")
    public String list() {
        try {
            JSONArray data = new JSONArray();
            for (MvmReportConfig config : dao.list()) data.add(toJson(config));
            return success(data);
        } catch (Exception e) {
            return error(e);
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/report-config", method = RequestMethod.POST, produces = "application/json;charset=UTF-8")
    public String save(@RequestBody(required = false) String body) {
        try {
            MvmReportConfig config = parse(body);
            if (config.getId() > 0 && dao.get(config.getId()) == null) return error("报告不存在");
            int id = dao.save(config);
            MvmReportConfig saved = id > 0 ? dao.get(id) : null;
            if (saved == null) return error("报告不存在");
            return success(toJson(saved));
        } catch (IllegalArgumentException e) {
            return error(e.getMessage());
        } catch (Exception e) {
            return error(e);
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/report-config", method = RequestMethod.DELETE, produces = "application/json;charset=UTF-8")
    public String delete(@RequestParam String id) {
        try {
            int reportId = parseId(id);
            if (dao.delete(reportId) == 0) return error("报告不存在");
            JSONObject data = new JSONObject();
            data.put("id", reportId);
            return success(data);
        } catch (Exception e) {
            return error(e);
        }
    }

    private int parseId(String id) {
        try {
            if (id == null || !id.matches("[1-9][0-9]*")) throw new IllegalArgumentException();
            return Integer.parseInt(id);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("id必须是正整数");
        }
    }

    private MvmReportConfig parse(String body) {
        if (body == null || body.trim().length() == 0) throw new IllegalArgumentException("配置不能为空");
        JSONObject input;
        try {
            if (!body.trim().startsWith("{")) throw new IllegalArgumentException();
            input = JSONObject.fromObject(body);
        } catch (Exception e) { throw new IllegalArgumentException("配置JSON无效"); }
        MvmReportConfig config = new MvmReportConfig();
        if (input.containsKey("id")) config.setId(parseId(String.valueOf(input.get("id"))));
        config.setUid(input.optString("uid", "").trim());
        if (config.getUid().length() == 0 || JSONUtils.isNull(input.opt("uid"))) throw new IllegalArgumentException("uid不能为空");
        if (config.getUid().length() > 32) throw new IllegalArgumentException("uid长度不能超过32");
        config.setWebhooks(parseWebhooks(input.opt("webhooks"), input.opt("webhook")));
        if (config.getWebhooks().isEmpty()) throw new IllegalArgumentException("至少配置一个webhook");
        config.setTags(parseTags(input.opt("tags")));
        if (config.getTags().isEmpty()) throw new IllegalArgumentException("至少选择一个指标");
        config.setExtend(input.optBoolean("extend", false));
        config.setTime(input.optString("time", "09:00"));
        if (!TIME.matcher(config.getTime()).matches()) throw new IllegalArgumentException("time必须是HH:mm格式");
        config.setTopn(input.containsKey("topn") ? input.optInt("topn", -1) : 5);
        if (config.getTopn() < 1 || config.getTopn() > 100) throw new IllegalArgumentException("topn必须是1至100的整数");
        config.setEnabled(input.optBoolean("enabled", false));
        return config;
    }

    private List<String> parseWebhooks(Object primary, Object legacy) {
        Object value = primary == null || JSONUtils.isNull(primary) ? legacy : primary;
        List<String> result = new ArrayList<String>();
        if (value instanceof JSONArray) {
            for (Object item : (JSONArray) value) addWebhook(result, String.valueOf(item));
        } else if (value != null) {
            addWebhook(result, String.valueOf(value));
        }
        return result;
    }

    private void addWebhook(List<String> result, String value) {
        String webhook = value == null ? "" : value.trim();
        if (webhook.length() == 0) return;
        if (!WEBHOOK.matcher(webhook).matches()) throw new IllegalArgumentException("webhook必须是http或https地址");
        if (webhook.length() > 2048) throw new IllegalArgumentException("webhook长度不能超过2048");
        if (!result.contains(webhook)) result.add(webhook);
    }

    private List<String> parseTags(Object value) {
        Set<String> tags = new LinkedHashSet<String>();
        if (value instanceof JSONArray) {
            for (Object item : (JSONArray) value) tags.add(normalizeTag(String.valueOf(item)));
        } else if (value != null) {
            tags.add(normalizeTag(String.valueOf(value)));
        }
        for (String tag : tags) if (!MvmReportConfig.SUPPORTED_TAGS.contains(tag)) throw new IllegalArgumentException("不支持的指标: " + tag);
        return new ArrayList<String>(tags);
    }

    private String normalizeTag(String tag) { return "code".equals(tag) ? "err_code" : tag; }

    private JSONObject toJson(MvmReportConfig config) {
        JSONObject result = new JSONObject();
        result.put("id", config.getId());
        result.put("uid", config.getUid());
        result.put("webhook", JSONArray.fromObject(config.getWebhooks()));
        result.put("webhooks", JSONArray.fromObject(config.getWebhooks()));
        result.put("tags", JSONArray.fromObject(config.getTags()));
        result.put("extend", config.isExtend());
        result.put("time", config.getTime());
        result.put("topn", config.getTopn());
        result.put("enabled", config.isEnabled());
        result.put("last_sent_date", config.getLastSentDate());
        return result;
    }

    private String success(Object data) { JSONObject result = new JSONObject(); result.put("ok", true); result.put("data", data); return result.toString(); }
    private String error(Exception e) { return error(e.getMessage() == null ? "err" : e.getMessage()); }
    private String error(String message) { JSONObject result = new JSONObject(); result.put("ok", false); result.put("message", message); return result.toString(); }
}
