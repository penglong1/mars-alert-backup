package com.mars.crm;

import com.mars.util.MarsUtil;
import net.sf.json.JSONArray;
import net.sf.json.JSONNull;
import net.sf.json.JSONObject;
import org.apache.http.Header;
import org.apache.http.HttpResponse;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpRequestBase;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.auth.BasicScheme;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class TrinoClient {
    private static final int CONNECT_TIMEOUT_MS = 5000;
    private static final int SOCKET_TIMEOUT_MS = 60000;
    private static final int MAX_PAGES = 10000;
    private static final int MAX_RETRIES = 5;

    public JSONArray query(String sql) throws Exception {
        String host = required("params.Trino.host");
        String scheme = value("params.Trino.scheme", "https");
        String port = value("params.Trino.port", "443");
        String user = required("params.Trino.user");
        String password = required("params.Trino.password");
        String statementUrl = scheme + "://" + host + ":" + port + "/v1/statement";

        RequestConfig config = RequestConfig.custom()
                .setConnectTimeout(CONNECT_TIMEOUT_MS)
                .setConnectionRequestTimeout(CONNECT_TIMEOUT_MS)
                .setSocketTimeout(SOCKET_TIMEOUT_MS)
                .build();
        CloseableHttpClient client = HttpClients.custom().setDefaultRequestConfig(config).build();
        try {
            HttpPost post = new HttpPost(statementUrl);
            addAuth(post, user, password);
            post.setHeader("Content-Type", "text/plain; charset=UTF-8");
            post.setHeader("X-Trino-User", user);
            post.setHeader("X-Trino-Source", "mars-alert");
            post.setEntity(new StringEntity(sql, "UTF-8"));
            return collect(client, execute(client, post), user, password);
        } finally {
            client.close();
        }
    }

    public static JSONArray toObjects(JSONArray columns, List<JSONArray> pages) {
        JSONArray items = new JSONArray();
        if (columns == null || columns.isEmpty() || pages == null) return items;
        List<String> names = new ArrayList<String>();
        for (int i = 0; i < columns.size(); i++) {
            names.add(columns.getJSONObject(i).getString("name"));
        }
        for (int p = 0; p < pages.size(); p++) {
            JSONArray data = pages.get(p);
            if (data == null) continue;
            for (int r = 0; r < data.size(); r++) {
                JSONArray row = data.getJSONArray(r);
                JSONObject item = new JSONObject();
                for (int c = 0; c < names.size(); c++) {
                    Object value = c < row.size() ? row.get(c) : null;
                    item.put(names.get(c), jsonValue(value));
                }
                items.add(item);
            }
        }
        return items;
    }

    private JSONArray collect(CloseableHttpClient client, JSONObject first, String user, String password) throws Exception {
        JSONArray columns = null;
        List<JSONArray> pages = new ArrayList<JSONArray>();
        JSONObject current = first;
        for (int page = 0; page < MAX_PAGES; page++) {
            if (current.containsKey("error")) {
                throw new IllegalStateException(errorMessage(current.getJSONObject("error")));
            }
            if (current.containsKey("columns")) {
                columns = current.getJSONArray("columns");
            }
            if (current.containsKey("data")) {
                pages.add(current.getJSONArray("data"));
            }
            if (!current.containsKey("nextUri") || current.get("nextUri") == null
                    || JSONNull.getInstance().equals(current.get("nextUri"))) {
                return toObjects(columns, pages);
            }
            String nextUri = String.valueOf(current.get("nextUri"));
            if (nextUri.trim().isEmpty() || "null".equalsIgnoreCase(nextUri)) {
                return toObjects(columns, pages);
            }
            HttpGet get = new HttpGet(nextUri);
            addAuth(get, user, password);
            get.setHeader("X-Trino-User", user);
            current = execute(client, get);
        }
        throw new IllegalStateException("trino result exceeded max pages");
    }

    private JSONObject execute(CloseableHttpClient client, HttpRequestBase request) throws Exception {
        Exception last = null;
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            HttpResponse response = client.execute(request);
            int status = response.getStatusLine().getStatusCode();
            String body = EntityUtils.toString(response.getEntity(), "UTF-8");
            if (status == 429 || status == 502 || status == 503 || status == 504) {
                request.reset();
                sleep(100L * (attempt + 1));
                last = new IllegalStateException("trino http " + status);
                continue;
            }
            if (status >= 400) {
                throw new IllegalStateException("trino http " + status + ": " + truncate(body));
            }
            copySessionHeaders(response);
            return JSONObject.fromObject(body);
        }
        throw last == null ? new IllegalStateException("trino request failed") : last;
    }

    private void copySessionHeaders(HttpResponse response) {
        Header[] headers = response.getAllHeaders();
        if (headers == null) return;
        Map<String, String> next = new LinkedHashMap<String, String>();
        for (int i = 0; i < headers.length; i++) {
            String name = headers[i].getName();
            if (name == null) continue;
            if (name.equalsIgnoreCase("X-Trino-Set-Catalog")) next.put("X-Trino-Catalog", headers[i].getValue());
            else if (name.equalsIgnoreCase("X-Trino-Set-Schema")) next.put("X-Trino-Schema", headers[i].getValue());
            else if (name.equalsIgnoreCase("X-Trino-Set-Path")) next.put("X-Trino-Path", headers[i].getValue());
        }
        this.sessionHeaders = next;
    }

    private Map<String, String> sessionHeaders = new LinkedHashMap<String, String>();

    private void addAuth(HttpRequestBase request, String user, String password) throws Exception {
        request.addHeader(new BasicScheme().authenticate(new UsernamePasswordCredentials(user, password), request));
        if (sessionHeaders != null) {
            for (Map.Entry<String, String> entry : sessionHeaders.entrySet()) {
                request.setHeader(entry.getKey(), entry.getValue());
            }
        }
    }

    private String required(String key) {
        String value = MarsUtil.getPropertiesValue(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(key + " is missing");
        }
        return value.trim();
    }

    private String value(String key, String fallback) {
        String value = MarsUtil.getPropertiesValue(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private String errorMessage(JSONObject error) {
        if (error == null) return "trino query failed";
        String message = error.optString("message");
        return message == null || message.trim().isEmpty() ? error.toString() : message;
    }

    private String truncate(String body) {
        if (body == null) return "";
        return body.length() > 500 ? body.substring(0, 500) : body;
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static Object jsonValue(Object value) {
        if (value == null || JSONNull.getInstance().equals(value) || "null".equalsIgnoreCase(String.valueOf(value))) {
            return "";
        }
        return value;
    }
}
