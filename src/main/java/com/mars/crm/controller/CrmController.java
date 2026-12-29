package com.mars.crm.controller;

import com.mars.crm.TrinoClient;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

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
public class CrmController {
    private static final String TIMEZONE = "Asia/Shanghai";

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/crm/activities", produces = "application/json;charset=UTF-8")
    public String activities(@RequestParam String uid,
                             @RequestParam(required = false) String from,
                             @RequestParam(required = false) String to) {
        Long parsedUid = parseUid(uid);
        if (parsedUid == null) return badRequest("uid is required and must be numeric");

        Long startMs = null;
        Long endMs = null;
        boolean hasRange = (from != null && !from.trim().isEmpty()) || (to != null && !to.trim().isEmpty());
        if (hasRange) {
            if (from == null || from.trim().isEmpty() || to == null || to.trim().isEmpty()) {
                return badRequest("from and to are required together");
            }
            startMs = parseUserTime(from, false);
            endMs = parseUserTime(to, isDateOnly(to));
            if (startMs == null || endMs == null) {
                return badRequest("from and to must be yyyy-MM-dd, yyyy-MM-dd HH:mm:ss or ISO-8601");
            }
            if (startMs.longValue() >= endMs.longValue()) return badRequest("from must be earlier than to");
        }

        try {
            JSONArray items = new TrinoClient().query(buildSql(parsedUid.longValue(), startMs, endMs));
            JSONObject result = new JSONObject();
            result.put("ok", true);
            result.put("uid", String.valueOf(parsedUid));
            if (startMs != null) result.put("from", iso(startMs.longValue()));
            if (endMs != null) result.put("to", iso(endMs.longValue()));
            result.put("items", items);
            return result.toString();
        } catch (Exception e) {
            return error(502, e.getMessage());
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/crm/monthly-bills", produces = "application/json;charset=UTF-8")
    public String monthlyBills(@RequestParam String uid) {
        Long parsedUid = parseUid(uid);
        if (parsedUid == null) return badRequest("uid is required and must be numeric");
        List<String> months = lastTwelveMonths(Calendar.getInstance(TimeZone.getTimeZone(TIMEZONE)));
        String fromMonth = (String) months.get(0);
        String toMonth = (String) months.get(months.size() - 1);
        try {
            JSONArray rows = new TrinoClient().query(buildBillSql(parsedUid.longValue(), fromMonth, toMonth));
            JSONObject result = new JSONObject();
            result.put("ok", true);
            result.put("uid", String.valueOf(parsedUid));
            result.put("from", fromMonth);
            result.put("to", toMonth);
            result.put("items", mergeMonthlyAmounts(months, rows));
            return result.toString();
        } catch (Exception e) {
            return error(502, e.getMessage());
        }
    }

    static String buildSql(long uid, Long startMs, Long endMs) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT ");
        sql.append("CAST(a._id AS varchar) AS id, ");
        sql.append("a.uid AS uid, ");
        sql.append("format_datetime(a.activity_date AT TIME ZONE 'Asia/Shanghai', 'yyyy-MM-dd HH:mm:ss') AS activity_date, ");
        sql.append("a.activity_subject AS subject, ");
        sql.append("a.activity_summary AS summary, ");
        sql.append("a.activity_long_summary AS long_summary, ");
        sql.append("a.activity_description AS description, ");
        sql.append("a.owner_ldap AS owner, ");
        sql.append("a.activity_type AS type, ");
        sql.append("a.activity_status AS status ");
        sql.append("FROM iblake.mongodb_sf_crm.activity a ");
        sql.append("WHERE a.uid = ").append(uid);
        if (startMs != null) {
            sql.append(" AND a.activity_date >= from_unixtime(").append(startMs.longValue() / 1000.0d).append(")");
        }
        if (endMs != null) {
            sql.append(" AND a.activity_date < from_unixtime(").append(endMs.longValue() / 1000.0d).append(")");
        }
        sql.append(" ORDER BY a.activity_date DESC");
        return sql.toString();
    }

    static Long parseUid(String uid) {
        if (uid == null) return null;
        String text = uid.trim();
        if (!text.matches("^\\d{1,19}$")) return null;
        try {
            return Long.valueOf(text);
        } catch (Exception e) {
            return null;
        }
    }

    static String buildBillSql(long uid, String fromMonth, String toMonth) {
        String fromDay = fromMonth + "-01";
        String toDay = toMonth + "-01";
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT substr(month, 1, 7) AS month, SUM(money) AS amount ");
        sql.append("FROM ibdw.ads_fnc.ads_fnc_bill_prod_summary_order_mi ");
        sql.append("WHERE uid = ").append(uid);
        sql.append(" AND dt >= '").append(fromDay).append("'");
        sql.append(" AND dt <= '").append(toDay).append("'");
        sql.append(" AND month >= '").append(fromDay).append("'");
        sql.append(" AND month <= '").append(toDay).append("'");
        sql.append(" AND income_type <> 'order' ");
        sql.append("GROUP BY 1 ORDER BY 1");
        return sql.toString();
    }

    static List<String> lastTwelveMonths(Calendar now) {
        Calendar calendar = (Calendar) now.clone();
        calendar.setTimeZone(TimeZone.getTimeZone(TIMEZONE));
        calendar.set(Calendar.DAY_OF_MONTH, 1);
        calendar.set(Calendar.HOUR_OF_DAY, 0);
        calendar.set(Calendar.MINUTE, 0);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);
        calendar.add(Calendar.MONTH, -11);
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM");
        format.setTimeZone(TimeZone.getTimeZone(TIMEZONE));
        List<String> months = new ArrayList<String>();
        for (int i = 0; i < 12; i++) {
            months.add(format.format(calendar.getTime()));
            calendar.add(Calendar.MONTH, 1);
        }
        return months;
    }

    static JSONArray mergeMonthlyAmounts(List<String> months, JSONArray rows) {
        Map<String, Double> amounts = new LinkedHashMap<String, Double>();
        if (rows != null) {
            for (int i = 0; i < rows.size(); i++) {
                JSONObject row = rows.getJSONObject(i);
                String month = row.optString("month");
                if (month == null || month.trim().isEmpty()) continue;
                amounts.put(month.trim(), Double.valueOf(number(row, "amount")));
            }
        }
        JSONArray items = new JSONArray();
        for (int i = 0; i < months.size(); i++) {
            String month = (String) months.get(i);
            JSONObject item = new JSONObject();
            item.put("month", month);
            Double amount = amounts.get(month);
            item.put("amount", Double.valueOf(round2(amount == null ? 0d : amount.doubleValue())));
            items.add(item);
        }
        return items;
    }

    static double number(JSONObject row, String name) {
        if (row == null || !row.containsKey(name)) return 0d;
        Object value = row.opt(name);
        if (value == null || "".equals(String.valueOf(value)) || "null".equalsIgnoreCase(String.valueOf(value))) {
            return 0d;
        }
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return 0d;
        }
    }

    static double round2(double value) {
        return Math.round(value * 100d) / 100d;
    }

    private boolean isDateOnly(String value) {
        return value != null && value.trim().matches("^\\d{4}-\\d{2}-\\d{2}$");
    }

    private Long parseUserTime(String value, boolean endExclusiveIfDate) {
        if (value == null) return null;
        String text = value.trim();
        if (text.isEmpty()) return null;
        if (text.matches("^\\d{13}$")) return Long.valueOf(text);
        if (text.matches("^\\d{10}$")) return Long.valueOf(Long.parseLong(text) * 1000L);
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
                return Long.valueOf(calendar.getTimeInMillis());
            } catch (ParseException e) {
                return null;
            }
        }
        if (text.matches("^\\d{4}-\\d{2}-\\d{2}[ T]\\d{2}:\\d{2}:\\d{2}$")) {
            try {
                SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
                format.setTimeZone(china);
                format.setLenient(false);
                return Long.valueOf(format.parse(text.replace('T', ' ')).getTime());
            } catch (ParseException e) {
                return null;
            }
        }
        try {
            return Long.valueOf(javax.xml.bind.DatatypeConverter.parseDateTime(text).getTimeInMillis());
        } catch (Exception e) {
            return null;
        }
    }

    private String iso(long value) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'");
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        return format.format(new Date(value));
    }

    private String badRequest(String message) {
        JSONObject result = new JSONObject();
        result.put("ok", false);
        result.put("error", "bad_request");
        result.put("message", message);
        return result.toString();
    }

    private String error(int status, String message) {
        JSONObject result = new JSONObject();
        result.put("ok", false);
        result.put("error", "upstream_error");
        result.put("status", status);
        result.put("message", message == null ? "upstream request failed" : message);
        return result.toString();
    }
}
