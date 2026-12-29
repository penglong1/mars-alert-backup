package com.mars.fusion.controller;

import com.mars.util.MarsUtil;
import com.qiniu.http.Client;
import com.qiniu.util.Auth;
import com.qiniu.util.StringMap;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.HttpResponse;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TimeZone;

@RestController
public class FusionController {
    private static final String TIMEZONE = "Asia/Shanghai";
    private static final String DOMAIN_SEARCH_URL = "http://api.qiniu.com/admin/domainsearch";
    private static final String CDN_TIMELINE_URL = "http://defy.qiniuapi.com/v1/stat/cdn/analyze_domain_metrics_timeline";
    private static final int HTTP_TIMEOUT_MS = 60000;

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/fusion/domains", produces = "application/json;charset=UTF-8")
    public String domains(@RequestParam String uid) {
        if (uid == null || uid.trim().isEmpty()) return badRequest("uid is required");
        DomainList domains = listDomains(uid.trim());
        if (domains.error != null) return domains.error;
        JSONObject result = new JSONObject();
        result.put("ok", true);
        result.put("uid", uid.trim());
        result.put("domains", toJsonArray(domains.names));
        return result.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/fusion/hourly-bandwidth", produces = "application/json;charset=UTF-8")
    public String hourlyBandwidth(@RequestParam String uid,
                                  @RequestParam String from,
                                  @RequestParam String to) {
        return bandwidthResponse(uid, from, to, null, false);
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/fusion/hourly-bandwidth-by-domain", produces = "application/json;charset=UTF-8")
    public String hourlyBandwidthByDomain(@RequestParam String uid,
                                          @RequestParam String from,
                                          @RequestParam String to,
                                          @RequestParam String domain) {
        if (domain == null || domain.trim().isEmpty()) return badRequest("domain is required");
        return bandwidthResponse(uid, from, to, domain.trim(), false);
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/fusion/daily-traffic", produces = "application/json;charset=UTF-8")
    public String dailyTraffic(@RequestParam String uid,
                               @RequestParam String from,
                               @RequestParam String to) {
        return bandwidthResponse(uid, from, to, null, true);
    }

    private String bandwidthResponse(String uid, String from, String to, String domain, boolean daily) {
        String invalid = requireUidAndRange(uid, from, to);
        if (invalid != null) return invalid;
        TimeRange range = parseRange(from, to, daily || isDateOnly(to));
        if (range.error != null) return range.error;

        List<String> queryDomains = new ArrayList<String>();
        if (domain != null) {
            queryDomains.add(domain);
        } else {
            DomainList domains = listDomains(uid.trim());
            if (domains.error != null) return domains.error;
            queryDomains.addAll(domains.names);
        }

        JSONObject result = ok(uid, range);
        if (domain != null) result.put("domain", domain);
        if (queryDomains.isEmpty()) {
            result.put("points", new JSONArray());
            return result.toString();
        }

        JSONObject response = queryTimeline(queryDomains, range, daily ? "day" : "hour");
        if (response.containsKey("error")) return response.toString();
        result.put("points", daily ? dailyPoints(response) : hourlyPoints(response));
        return result.toString();
    }

    private DomainList listDomains(String uid) {
        DomainList result = new DomainList();
        String ak = MarsUtil.getPropertiesValue("parmas.Fusion.admin.ak");
        String sk = MarsUtil.getPropertiesValue("parmas.Fusion.admin.sk");
        if (ak == null || ak.trim().isEmpty() || sk == null || sk.trim().isEmpty()) {
            result.error = upstream("fusion admin ak/sk is missing");
            return result;
        }
        HttpURLConnection connection = null;
        try {
            String url = DOMAIN_SEARCH_URL + "?size=10000&uid=" + uid;
            Auth auth = Auth.create(ak, sk);
            StringMap headers = auth.authorizationV2(url, "GET", null, Client.FormMime);
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(HTTP_TIMEOUT_MS);
            connection.setReadTimeout(HTTP_TIMEOUT_MS);
            connection.setRequestProperty("account", "ts@qiniu.com");
            connection.setRequestProperty("Content-type", "application/x-www-form-urlencoded");
            connection.setRequestProperty("Authorization", String.valueOf(headers.get("Authorization")));
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String body = readStream(stream);
            if (status >= 400) {
                result.error = error(status, body);
                return result;
            }
            JSONObject json = JSONObject.fromObject(body);
            if (!json.containsKey("domains")) return result;
            JSONArray domains = json.getJSONArray("domains");
            for (int i = 0; i < domains.size(); i++) {
                String name = domains.getJSONObject(i).optString("name");
                if (name != null && !name.trim().isEmpty()) result.names.add(name.trim());
            }
            return result;
        } catch (Exception e) {
            result.error = upstream(e.getMessage());
            return result;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private String readStream(InputStream stream) throws Exception {
        if (stream == null) return "";
        BufferedReader reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
        StringBuilder body = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) body.append(line);
        return body.toString();
    }

    private JSONObject queryTimeline(List<String> domains, TimeRange range, String grain) {
        JSONObject payload = new JSONObject();
        payload.put("from", formatChina(range.startMs, "yyyy-MM-dd HH:mm:ss"));
        payload.put("to", formatChina(Math.max(range.startMs, range.endMs - 1), "yyyy-MM-dd HH:mm:ss"));
        payload.put("g", grain);
        JSONArray domainArr = new JSONArray();
        for (String domain : domains) domainArr.add(domain);
        payload.put("domain", domainArr);
        try {
            HttpPost post = new HttpPost(CDN_TIMELINE_URL);
            post.setHeader("Content-Type", "application/json");
            post.setConfig(RequestConfig.custom()
                    .setConnectTimeout(HTTP_TIMEOUT_MS)
                    .setSocketTimeout(HTTP_TIMEOUT_MS)
                    .build());
            post.setEntity(new StringEntity(payload.toString(), "UTF-8"));
            CloseableHttpClient client = HttpClients.createDefault();
            try {
                HttpResponse response = client.execute(post);
                String body = EntityUtils.toString(response.getEntity(), "UTF-8");
                int status = response.getStatusLine().getStatusCode();
                if (status >= 400) return errorObject(status, body);
                JSONObject json = JSONObject.fromObject(body);
                Object code = json.opt("code");
                if (code != null && !"200".equals(String.valueOf(code))) {
                    return errorObject(502, json.optString("message", body));
                }
                return json;
            } finally {
                client.close();
            }
        } catch (Exception e) {
            return errorObject(502, e.getMessage());
        }
    }

    private JSONArray hourlyPoints(JSONObject response) {
        Map<String, Point> points = new LinkedHashMap<String, Point>();
        JSONArray metrics = domainMetrics(response);
        for (int i = 0; i < metrics.size(); i++) {
            JSONObject metric = metrics.getJSONObject(i);
            long timeMs = metricTimeMs(metric);
            if (timeMs <= 0) continue;
            String key = formatChina(timeMs, "yyyy-MM-dd HH:mm:ss");
            Point point = points.get(key);
            if (point == null) {
                point = new Point();
                point.timeMs = timeMs;
                points.put(key, point);
            }
            point.bandwidth += number(metric, "bw");
            point.traffic += number(metric, "flux");
        }
        JSONArray result = new JSONArray();
        for (Map.Entry<String, Point> entry : points.entrySet()) {
            JSONObject point = new JSONObject();
            point.put("time", entry.getKey());
            point.put("bandwidth", round4(entry.getValue().bandwidth));
            point.put("traffic", round4(entry.getValue().traffic));
            result.add(point);
        }
        return result;
    }

    private JSONArray dailyPoints(JSONObject response) {
        Map<String, Point> points = new LinkedHashMap<String, Point>();
        JSONArray metrics = domainMetrics(response);
        for (int i = 0; i < metrics.size(); i++) {
            JSONObject metric = metrics.getJSONObject(i);
            long timeMs = metricTimeMs(metric);
            if (timeMs <= 0) continue;
            String key = formatChina(timeMs, "yyyy-MM-dd");
            Point point = points.get(key);
            if (point == null) {
                point = new Point();
                point.timeMs = timeMs;
                points.put(key, point);
            }
            point.traffic += number(metric, "flux");
        }
        JSONArray result = new JSONArray();
        for (Map.Entry<String, Point> entry : points.entrySet()) {
            JSONObject point = new JSONObject();
            point.put("date", entry.getKey());
            point.put("traffic", round4(entry.getValue().traffic));
            result.add(point);
        }
        return result;
    }

    private JSONArray domainMetrics(JSONObject response) {
        if (!response.containsKey("data")) return new JSONArray();
        JSONObject data = response.getJSONObject("data");
        if (!data.containsKey("domain_metrics")) return new JSONArray();
        return data.getJSONArray("domain_metrics");
    }

    private long metricTimeMs(JSONObject metric) {
        Object value = metric.opt("time");
        if (value == null) value = metric.opt("timestamp");
        if (value == null) return 0L;
        if (value instanceof Number) {
            long number = ((Number) value).longValue();
            return number < 100000000000L ? number * 1000L : number;
        }
        String text = String.valueOf(value).trim();
        if (text.matches("^\\d{13}$")) return Long.parseLong(text);
        if (text.matches("^\\d{10}$")) return Long.parseLong(text) * 1000L;
        Long parsed = parseUserTime(text, false);
        return parsed == null ? 0L : parsed;
    }

    private double number(JSONObject metric, String name) {
        if (!metric.containsKey(name)) return 0d;
        Object value = metric.opt(name);
        if (value == null || "null".equalsIgnoreCase(String.valueOf(value))) return 0d;
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return 0d;
        }
    }

    private JSONArray toJsonArray(List<String> values) {
        JSONArray array = new JSONArray();
        for (String value : values) array.add(value);
        return array;
    }

    private String requireUidAndRange(String uid, String from, String to) {
        if (uid == null || uid.trim().isEmpty()) return badRequest("uid is required");
        if (from == null || from.trim().isEmpty() || to == null || to.trim().isEmpty()) return badRequest("from and to are required");
        return null;
    }

    private JSONObject ok(String uid, TimeRange range) {
        JSONObject result = new JSONObject();
        result.put("ok", true);
        result.put("uid", uid.trim());
        result.put("from", iso(range.startMs));
        result.put("to", iso(range.endMs));
        return result;
    }

    private String badRequest(String message) {
        JSONObject result = new JSONObject();
        result.put("ok", false);
        result.put("error", "bad_request");
        result.put("message", message);
        return result.toString();
    }

    private String upstream(String message) {
        return error(502, message);
    }

    private String error(int status, String message) {
        return errorObject(status, message).toString();
    }

    private JSONObject errorObject(int status, String message) {
        JSONObject result = new JSONObject();
        result.put("ok", false);
        result.put("error", "upstream_error");
        result.put("status", status);
        result.put("message", message == null ? "upstream request failed" : message);
        return result;
    }

    private TimeRange parseRange(String from, String to, boolean datesInclusive) {
        TimeRange range = new TimeRange();
        Long start = parseUserTime(from, false);
        Long end = parseUserTime(to, datesInclusive || isDateOnly(to));
        if (start == null || end == null) {
            range.error = badRequest("from and to must be yyyy-MM-dd, yyyy-MM-dd HH:mm:ss or ISO-8601");
            return range;
        }
        if (start >= end) {
            range.error = badRequest("from must be earlier than to");
            return range;
        }
        range.startMs = start;
        range.endMs = end;
        return range;
    }

    private boolean isDateOnly(String value) {
        return value != null && value.trim().matches("^\\d{4}-\\d{2}-\\d{2}$");
    }

    private Long parseUserTime(String value, boolean endExclusiveIfDate) {
        if (value == null) return null;
        String text = value.trim();
        if (text.isEmpty()) return null;
        if (text.matches("^\\d{13}$")) return Long.parseLong(text);
        if (text.matches("^\\d{10}$")) return Long.parseLong(text) * 1000L;
        TimeZone china = TimeZone.getTimeZone(TIMEZONE);
        if (text.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
            try {
                SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
                format.setTimeZone(china);
                format.setLenient(false);
                Calendar calendar = Calendar.getInstance(china);
                calendar.setTime(format.parse(text));
                calendar.set(Calendar.HOUR_OF_DAY, 0);
                calendar.set(Calendar.MINUTE, 0);
                calendar.set(Calendar.SECOND, 0);
                calendar.set(Calendar.MILLISECOND, 0);
                if (endExclusiveIfDate) calendar.add(Calendar.DATE, 1);
                return calendar.getTimeInMillis();
            } catch (ParseException e) {
                return null;
            }
        }
        if (text.matches("^\\d{4}-\\d{2}-\\d{2}[ T]\\d{2}:\\d{2}:\\d{2}$")) {
            try {
                SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
                format.setTimeZone(china);
                format.setLenient(false);
                return format.parse(text.replace('T', ' ')).getTime();
            } catch (ParseException e) {
                return null;
            }
        }
        try {
            return javax.xml.bind.DatatypeConverter.parseDateTime(text).getTimeInMillis();
        } catch (Exception e) {
            return null;
        }
    }

    private String formatChina(long value, String pattern) {
        SimpleDateFormat format = new SimpleDateFormat(pattern);
        format.setTimeZone(TimeZone.getTimeZone(TIMEZONE));
        return format.format(new Date(value));
    }

    private String iso(long value) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(value));
    }

    private double round4(double value) {
        return Math.round(value * 10000d) / 10000d;
    }

    private static class TimeRange {
        long startMs;
        long endMs;
        String error;
    }

    private static class DomainList {
        List<String> names = new ArrayList<String>();
        String error;
    }

    private static class Point {
        long timeMs;
        double bandwidth;
        double traffic;
    }
}
