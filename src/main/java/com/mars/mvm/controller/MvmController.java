package com.mars.mvm.controller;

import com.mars.util.MarsUtil;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.HttpResponse;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.auth.BasicScheme;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

@RestController
public class MvmController {
    private static final String INDEX_PATTERN = "aitoken-accesslog-*";
    private static final String DEFAULT_KIBANA_URL = "https://kibana.mvm.qiniu.io";
    private static final String DEFAULT_KIBANA_USERNAME = "elastic";
    private static final String DEFAULT_KIBANA_PASSWORD = "mX3]fJ0{zH8";
    private static final String DEFAULT_PROVIDER_API_URL = "https://api-deepseek.qiniu.io/inapi/v4/provider";
    private static final String TIMEZONE = "Asia/Shanghai";
    private static final int PROVIDER_API_TIMEOUT_MS = 3000;
    private static final int PROVIDER_API_MAX_CONCURRENCY = 8;
    private static final ConcurrentMap<String, String> PROVIDER_ID_CACHE = new ConcurrentHashMap<String, String>();

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/metrics", produces = "application/json;charset=UTF-8")
    public String metrics(@RequestParam(required = false) String uid,
                          @RequestParam(required = false) String model,
                          @RequestParam(defaultValue = "2h") String range,
                          @RequestParam(defaultValue = "5m") String interval,
                          @RequestParam(required = false) String from,
                          @RequestParam(required = false) String to) {
        return search(buildMetricsQuery(uid, model, range, interval, from, to));
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/supplier-metrics", produces = "application/json;charset=UTF-8")
    public String supplierMetrics(@RequestParam(required = false) String uid,
                                 @RequestParam String model,
                                 @RequestParam(defaultValue = "2h") String range,
                                 @RequestParam(defaultValue = "1m") String interval,
                                 @RequestParam(required = false) String from,
                                 @RequestParam(required = false) String to) {
        return attachProviderIds(search(buildSupplierMetricsQuery(uid, model, range, interval, from, to)));
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/channel-timings", produces = "application/json;charset=UTF-8")
    public String channelTimings(@RequestParam(required = false) String uid,
                                 @RequestParam String model,
                                 @RequestParam(defaultValue = "2h") String range,
                                 @RequestParam(defaultValue = "1m") String interval,
                                 @RequestParam(required = false) String from,
                                 @RequestParam(required = false) String to) {
        return search(buildChannelTimingQuery(uid, model, range, interval, from, to));
    }
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/hit-rates", produces = "application/json;charset=UTF-8")
    public String hitRates(@RequestParam(required = false) String uid,
                           @RequestParam(required = false) String model,
                           @RequestParam(defaultValue = "2h") String range,
                           @RequestParam(defaultValue = "5m") String interval,
                           @RequestParam(required = false) String from,
                           @RequestParam(required = false) String to) {
        return search(buildHitRateQuery(uid, model, range, interval, from, to));
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/error-rates", produces = "application/json;charset=UTF-8")
    public String errorRates(@RequestParam(required = false) String uid,
                             @RequestParam(required = false) String model,
                             @RequestParam(defaultValue = "2h") String range,
                             @RequestParam(defaultValue = "5m") String interval,
                             @RequestParam(required = false) String from,
                             @RequestParam(required = false) String to) {
        return search(buildErrorRateQuery(uid, model, range, interval, from, to));
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/models", produces = "application/json;charset=UTF-8")
    public String models(@RequestParam String uid,
                         @RequestParam String from,
                         @RequestParam String to) {
        String invalid = requireUidAndRange(uid, from, to);
        if (invalid != null) return invalid;
        TimeRange range = parseRange(from, to, true);
        if (range.error != null) return range.error;
        JSONObject query = usageQuery(uid, null, range.startMs, range.endMs);
        JSONObject modelTerms = new JSONObject();
        modelTerms.put("field", "model.keyword");
        modelTerms.put("size", 200);
        modelTerms.put("order", orderCount());
        JSONObject models = new JSONObject();
        models.put("terms", modelTerms);
        JSONObject aggregations = new JSONObject();
        aggregations.put("models", models);
        query.put("aggregations", aggregations);
        JSONObject response = searchJson(query);
        if (response.containsKey("error")) return response.toString();
        JSONArray modelsJson = new JSONArray();
        JSONArray buckets = buckets(response, "models");
        for (int i = 0; i < buckets.size(); i++) {
            String model = buckets.getJSONObject(i).optString("key");
            if (model == null || model.trim().isEmpty() || model.startsWith("__unknown_")) continue;
            modelsJson.add(model);
        }
        JSONObject result = ok(uid, range);
        result.put("models", modelsJson);
        return result.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/hourly-tpm", produces = "application/json;charset=UTF-8")
    public String hourlyTpm(@RequestParam String uid,
                            @RequestParam String from,
                            @RequestParam String to) {
        return hourlyTpmResponse(uid, from, to, null);
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/hourly-tpm-by-model", produces = "application/json;charset=UTF-8")
    public String hourlyTpmByModel(@RequestParam String uid,
                                   @RequestParam String from,
                                   @RequestParam String to,
                                   @RequestParam String model) {
        if (model == null || model.trim().isEmpty()) {
            return badRequest("model is required");
        }
        return hourlyTpmResponse(uid, from, to, model.trim());
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/daily-tokens", produces = "application/json;charset=UTF-8")
    public String dailyTokens(@RequestParam String uid,
                              @RequestParam String from,
                              @RequestParam String to) {
        String invalid = requireUidAndRange(uid, from, to);
        if (invalid != null) return invalid;
        TimeRange range = parseRange(from, to, true);
        if (range.error != null) return range.error;
        JSONObject response = searchJson(tokenHistogramQuery(uid, null, range.startMs, range.endMs, "1d"));
        if (response.containsKey("error")) return response.toString();
        JSONObject result = ok(uid, range);
        result.put("points", tokenPoints(buckets(response, "points"), false));
        return result.toString();
    }

    /**
     * 查询定时报告使用的原始分钟聚合。报告服务与页面共用同一套 ES 查询口径，
     * 这样保存到 logs 的数据可以直接和 MVM 页面上的趋势核对。
     */
    public JSONObject queryReport(String uid, long startMs, long endMs, int topn) {
        JSONObject result = new JSONObject();
        JSONObject topModelsResponse = searchJson(topModelsQuery(uid, startMs, endMs, topn));
        if (topModelsResponse.containsKey("error")) {
            result.put("metrics", topModelsResponse); result.put("hits", topModelsResponse); return result;
        }
        List<String> topModels = topModelNames(topModelsResponse);
        JSONObject metrics = emptyModelResponse();
        JSONObject hits = emptyModelResponse();
        if (!topModels.isEmpty()) {
            final long sixHours = 6L * 60L * 60L * 1000L;
            for (long chunkStart = startMs; chunkStart < endMs; chunkStart += sixHours) {
                long chunkEnd = Math.min(endMs, chunkStart + sixHours);
                String from = iso(chunkStart), to = iso(chunkEnd);
                JSONObject metricChunk = searchJson(reportMetricsQuery(uid, topModels, from, to));
                if (metricChunk.containsKey("error")) { result.put("metrics", metricChunk); result.put("hits", metricChunk); return result; }
                JSONObject hitChunk = searchJson(reportHitRateQuery(uid, topModels, from, to));
                if (hitChunk.containsKey("error")) { result.put("metrics", hitChunk); result.put("hits", hitChunk); return result; }
                mergeModelBuckets(metrics, metricChunk);
                mergeModelBuckets(hits, hitChunk);
            }
        }
        result.put("metrics", metrics); result.put("hits", hits); return result;
    }

    private String search(JSONObject query) {
        String kibanaUrl = value("params.Mvm.kibanaUrl", DEFAULT_KIBANA_URL);
        String username = value("params.Mvm.username", DEFAULT_KIBANA_USERNAME);
        String password = value("params.Mvm.password", DEFAULT_KIBANA_PASSWORD);
        try {
            String path = URLEncoder.encode(INDEX_PATTERN + "/_search", "UTF-8");
            String endpoint = kibanaUrl.replaceAll("/+$", "") + "/api/console/proxy?path=" + path + "&method=POST";
            HttpPost post = new HttpPost(endpoint);
            post.setHeader("Content-Type", "application/json");
            post.setHeader("kbn-xsrf", "true");
            post.addHeader(new BasicScheme().authenticate(new UsernamePasswordCredentials(username, password), post));
            post.setEntity(new StringEntity(query.toString(), "UTF-8"));
            RequestConfig requestConfig = RequestConfig.custom()
                    .setConnectTimeout(5000).setConnectionRequestTimeout(5000).setSocketTimeout(60000).build();
            CloseableHttpClient client = HttpClients.custom().setDefaultRequestConfig(requestConfig).build();
            try {
                HttpResponse response = client.execute(post);
                String body = EntityUtils.toString(response.getEntity(), "UTF-8");
                if (response.getStatusLine().getStatusCode() >= 400) {
                    return error(response.getStatusLine().getStatusCode(), body);
                }
                return body;
            } finally {
                client.close();
            }
        } catch (Exception e) {
            return error(502, e.getMessage());
        }
    }

    private String attachProviderIds(String body) {
        try {
            JSONObject response = JSONObject.fromObject(body);
            if (!response.containsKey("aggregations")) return body;
            JSONObject aggregations = response.getJSONObject("aggregations");
            if (!aggregations.containsKey("suppliers")) return body;
            JSONObject suppliers = aggregations.getJSONObject("suppliers");
            if (!suppliers.containsKey("buckets")) return body;

            JSONArray buckets = suppliers.getJSONArray("buckets");
            response.put("provider_ids", providerIds(buckets));
            return response.toString();
        } catch (Exception ignored) {
            return body;
        }
    }

    private JSONObject providerIds(JSONArray buckets) throws Exception {
        JSONObject providerIds = new JSONObject();
        Set<String> missingNames = new LinkedHashSet<String>();
        for (int i = 0; i < buckets.size(); i++) {
            String supplierName = buckets.getJSONObject(i).getString("key");
            if (supplierName == null || supplierName.trim().isEmpty() || supplierName.startsWith("__unknown_")) continue;
            String providerId = PROVIDER_ID_CACHE.get(supplierName);
            if (providerId == null) missingNames.add(supplierName);
            else providerIds.put(supplierName, providerId);
        }
        if (missingNames.isEmpty()) return providerIds;

        final CloseableHttpClient client = providerApiClient();
        ExecutorService executor = Executors.newFixedThreadPool(Math.min(PROVIDER_API_MAX_CONCURRENCY, missingNames.size()));
        List<String> names = new ArrayList<String>(missingNames);
        List<Callable<String>> tasks = new ArrayList<Callable<String>>();
        for (final String supplierName : names) {
            tasks.add(new Callable<String>() {
                public String call() {
                    return fetchProviderId(client, supplierName);
                }
            });
        }
        try {
            List<Future<String>> results = executor.invokeAll(tasks, PROVIDER_API_TIMEOUT_MS + 500L, TimeUnit.MILLISECONDS);
            for (int i = 0; i < results.size(); i++) {
                Future<String> result = results.get(i);
                if (result.isCancelled()) continue;
                try {
                    String providerId = result.get();
                    if (providerId == null) continue;
                    String supplierName = names.get(i);
                    PROVIDER_ID_CACHE.putIfAbsent(supplierName, providerId);
                    providerIds.put(supplierName, providerId);
                } catch (Exception ignored) {
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            executor.shutdownNow();
            client.close();
        }
        return providerIds;
    }

    private CloseableHttpClient providerApiClient() {
        RequestConfig config = RequestConfig.custom()
                .setConnectTimeout(PROVIDER_API_TIMEOUT_MS)
                .setConnectionRequestTimeout(PROVIDER_API_TIMEOUT_MS)
                .setSocketTimeout(PROVIDER_API_TIMEOUT_MS)
                .build();
        return HttpClients.custom()
                .setDefaultRequestConfig(config)
                .setMaxConnTotal(PROVIDER_API_MAX_CONCURRENCY)
                .setMaxConnPerRoute(PROVIDER_API_MAX_CONCURRENCY)
                .build();
    }

    private String fetchProviderId(CloseableHttpClient client, String supplierName) {
        try {
            String baseUrl = value("params.Mvm.providerApiUrl", DEFAULT_PROVIDER_API_URL).replaceAll("/+$", "");
            HttpGet get = new HttpGet(baseUrl + "?name=" + URLEncoder.encode(supplierName, "UTF-8"));
            HttpResponse response = client.execute(get);
            String body = EntityUtils.toString(response.getEntity(), "UTF-8");
            if (response.getStatusLine().getStatusCode() >= 400) return null;
            JSONObject result = JSONObject.fromObject(body);
            if (result.containsKey("status") && !result.getBoolean("status")) return null;
            if (!result.containsKey("data")) return null;
            JSONObject data = result.getJSONObject("data");
            if (!data.containsKey("provider_id")) return null;
            Object providerId = data.get("provider_id");
            if (providerId == null || "null".equalsIgnoreCase(String.valueOf(providerId))) return null;
            return String.valueOf(providerId);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String value(String key, String fallback) {
        String value = MarsUtil.getPropertiesValue(key);
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private JSONObject baseQuery(String uid, String model, String range, String interval, String from, String to) {
        JSONObject query = new JSONObject();
        query.put("size", 0);
        query.put("track_total_hits", false);
        JSONObject bool = new JSONObject();
        JSONArray filters = new JSONArray();
        if (uid != null && !uid.trim().isEmpty()) filters.add(termQuery("uid.keyword", uid.trim()));
        if (model != null && !model.trim().isEmpty()) filters.add(termQuery("model.keyword", model.trim()));
        TimeWindow window = window(range, interval, from, to);
        JSONObject time = new JSONObject();
        time.put("gte", window.from);
        time.put("lt", window.to);
        JSONObject timestamp = new JSONObject();
        timestamp.put("@timestamp", time);
        JSONObject rangeObject = new JSONObject();
        rangeObject.put("range", timestamp);
        filters.add(rangeObject);
        bool.put("filter", filters);
        JSONObject queryObject = new JSONObject();
        queryObject.put("bool", bool);
        query.put("query", queryObject);
        return query;
    }

    private void addStandardChannelScope(JSONObject query) {
        JSONObject bool = query.getJSONObject("query").getJSONObject("bool");
        JSONArray filters = bool.getJSONArray("filter");
        filters.add(termQuery("channel.keyword", "qiniu"));
    }

    private void addNonStandardChannelScope(JSONObject query) {
        JSONObject bool = query.getJSONObject("query").getJSONObject("bool");
        JSONArray mustNot = new JSONArray();
        mustNot.add(termQuery("channel.keyword", "qiniu"));
        bool.put("must_not", mustNot);
    }
    private void addCacheScope(JSONObject query) {
        JSONObject bool = query.getJSONObject("query").getJSONObject("bool");
        JSONArray filters = bool.getJSONArray("filter");
        filters.add(termQuery("state.keyword", "success"));
        filters.add(termQuery("needCache", true));
    }

    private void addModelScope(JSONObject query, List<String> models) {
        if (models == null || models.isEmpty()) return;
        JSONObject bool = query.getJSONObject("query").getJSONObject("bool");
        bool.getJSONArray("filter").add(termsQuery("model.keyword", models));
    }

    private JSONObject topModelsQuery(String uid, long startMs, long endMs, int topn) {
        JSONObject query = baseQuery(uid, null, "1d", "1m", iso(startMs), iso(endMs));
        addStandardChannelScope(query);
        JSONObject terms = new JSONObject(); terms.put("field", "model.keyword"); terms.put("size", Math.max(1, Math.min(topn, 100)));
        terms.put("order", orderByAggregation("token_total", "desc")); terms.put("missing", "__unknown_model__");
        JSONObject modelAgg = new JSONObject(); modelAgg.put("terms", terms);
        JSONObject tokenScript = new JSONObject();
        tokenScript.put("source", "double prompt = doc.containsKey('prompt_token') && !doc['prompt_token'].empty ? doc['prompt_token'].value : 0; double completion = doc.containsKey('completion_token') && !doc['completion_token'].empty ? doc['completion_token'].value : 0; return prompt + completion;");
        JSONObject sumSpec = new JSONObject(); sumSpec.put("script", tokenScript);
        JSONObject sum = new JSONObject(); sum.put("sum", sumSpec);
        JSONObject aggs = new JSONObject(); aggs.put("token_total", sum); modelAgg.put("aggs", aggs);
        JSONObject aggregations = new JSONObject(); aggregations.put("models", modelAgg); query.put("aggregations", aggregations);
        return query;
    }

    private JSONObject reportMetricsQuery(String uid, List<String> models, String from, String to) {
        JSONObject query = buildMetricsQuery(uid, null, "6h", "1m", from, to);
        addModelScope(query, models); return query;
    }

    private JSONObject reportHitRateQuery(String uid, List<String> models, String from, String to) {
        JSONObject query = baseQuery(uid, null, "6h", "1m", from, to);
        addCacheScope(query); addModelScope(query, models);
        TimeWindow window = window("6h", "1m", from, to);
        JSONObject minute = histogram(window, "1m");
        JSONObject metrics = new JSONObject();
        JSONObject cacheTokens = new JSONObject(); cacheTokens.put("sum", field("cacheToken")); metrics.put("cache_tokens", cacheTokens);
        JSONObject promptTokens = new JSONObject(); promptTokens.put("sum", field("prompt_token")); metrics.put("prompt_tokens", promptTokens);
        minute.put("aggs", metrics);
        JSONObject terms = new JSONObject(); terms.put("field", "model.keyword"); terms.put("size", Math.max(1, Math.min(models.size(), 100))); terms.put("order", orderCount()); terms.put("missing", "__unknown_model__");
        JSONObject modelAgg = new JSONObject(); modelAgg.put("terms", terms); JSONObject nested = new JSONObject(); nested.put("minutes", minute); modelAgg.put("aggs", nested);
        JSONObject aggregations = new JSONObject(); aggregations.put("models", modelAgg); query.put("aggregations", aggregations); return query;
    }

    private List<String> topModelNames(JSONObject response) {
        List<String> names = new ArrayList<String>();
        for (Object value : buckets(response, "models")) {
            String name = ((JSONObject) value).optString("key", "");
            if (name.length() > 0 && !name.startsWith("__unknown_")) names.add(name);
        }
        return names;
    }

    private JSONObject emptyModelResponse() {
        JSONObject models = new JSONObject(); models.put("buckets", new JSONArray());
        JSONObject aggregations = new JSONObject(); aggregations.put("models", models);
        JSONObject response = new JSONObject(); response.put("aggregations", aggregations); return response;
    }

    private void mergeModelBuckets(JSONObject target, JSONObject source) {
        JSONArray destination = buckets(target, "models");
        for (Object value : buckets(source, "models")) {
            JSONObject sourceModel = (JSONObject) value;
            JSONObject destinationModel = null;
            for (Object existing : destination) {
                if (((JSONObject) existing).optString("key").equals(sourceModel.optString("key"))) { destinationModel = (JSONObject) existing; break; }
            }
            if (destinationModel == null) { destination.add(sourceModel); continue; }
            destinationModel.put("doc_count", destinationModel.optInt("doc_count", 0) + sourceModel.optInt("doc_count", 0));
            JSONArray targetMinutes = nestedBuckets(destinationModel, "minutes");
            for (Object minute : nestedBuckets(sourceModel, "minutes")) targetMinutes.add(minute);
        }
    }

    private JSONObject buildMetricsQuery(String uid, String model, String range, String interval, String from, String to) {
        JSONObject query = baseQuery(uid, model, range, interval, from, to);
        addStandardChannelScope(query);
        TimeWindow window = window(range, interval, from, to);
        JSONObject minute = histogram(window, interval);
        JSONObject metrics = new JSONObject();
        JSONObject prompt = new JSONObject(); prompt.put("sum", field("prompt_token")); metrics.put("prompt_tokens", prompt);
        JSONObject completion = new JSONObject(); completion.put("sum", field("completion_token")); metrics.put("completion_tokens", completion);
        metrics.put("status_200", filterStatus(200));
        addTimingMetrics(metrics);
        JSONObject statusTerms = new JSONObject(); statusTerms.put("field", "status_code"); statusTerms.put("size", 20); statusTerms.put("order", orderKeyAsc());
        JSONObject codes = new JSONObject(); codes.put("terms", statusTerms); metrics.put("codes", codes);
        minute.put("aggs", metrics);
        JSONObject modelTerms = new JSONObject();
        modelTerms.put("field", "model.keyword"); modelTerms.put("size", 100); modelTerms.put("order", orderCount()); modelTerms.put("missing", "__unknown_model__");
        JSONObject models = new JSONObject(); models.put("terms", modelTerms);
        JSONObject nested = new JSONObject(); nested.put("minutes", minute); models.put("aggs", nested);
        JSONObject aggregations = new JSONObject(); aggregations.put("models", models);
        query.put("aggregations", aggregations);
        return query;
    }

    private JSONObject buildSupplierMetricsQuery(String uid, String model, String range, String interval, String from, String to) {
        JSONObject query = baseQuery(uid, model, range, interval, from, to);
        addNonStandardChannelScope(query);
        TimeWindow window = window(range, interval, from, to);
        JSONObject minute = histogram(window, interval);
        JSONObject metrics = new JSONObject();
        JSONObject prompt = new JSONObject(); prompt.put("sum", field("prompt_token")); metrics.put("prompt_tokens", prompt);
        JSONObject completion = new JSONObject(); completion.put("sum", field("completion_token")); metrics.put("completion_tokens", completion);
        metrics.put("cache_hit", filterMetric("hasCached", true));
        metrics.put("status_200", filterStatus(200));
        addTimingMetrics(metrics);
        JSONObject statusTerms = new JSONObject(); statusTerms.put("field", "status_code"); statusTerms.put("size", 20); statusTerms.put("order", orderKeyAsc());
        JSONObject codes = new JSONObject(); codes.put("terms", statusTerms); metrics.put("codes", codes);
        minute.put("aggs", metrics);
        JSONObject channelTerms = new JSONObject(); channelTerms.put("field", "provider_name.keyword"); channelTerms.put("size", 100); channelTerms.put("order", orderCount()); channelTerms.put("missing", "__unknown_supplier__");
        JSONObject channels = new JSONObject(); channels.put("terms", channelTerms);
        JSONObject nested = new JSONObject(); nested.put("minutes", minute); channels.put("aggs", nested);
        JSONObject aggregations = new JSONObject(); aggregations.put("suppliers", channels);
        query.put("aggregations", aggregations);
        return query;
    }

    private JSONObject buildChannelTimingQuery(String uid, String model, String range, String interval, String from, String to) {
        JSONObject query = baseQuery(uid, model, range, interval, from, to);
        addNonStandardChannelScope(query);
        TimeWindow window = window(range, interval, from, to);
        JSONObject minute = histogram(window, interval);
        JSONObject metrics = new JSONObject();
        metrics.put("latency_avg", avgOf("latency"));
        metrics.put("ttft_avg", avgOf("ttft"));
        minute.put("aggs", metrics);
        JSONObject channelTerms = new JSONObject();
        channelTerms.put("field", "channel.keyword");
        channelTerms.put("size", 100);
        channelTerms.put("order", orderCount());
        channelTerms.put("missing", "__unknown_channel__");
        JSONObject channels = new JSONObject();
        channels.put("terms", channelTerms);
        JSONObject nested = new JSONObject();
        nested.put("minutes", minute);
        channels.put("aggs", nested);
        JSONObject aggregations = new JSONObject();
        aggregations.put("channels", channels);
        query.put("aggregations", aggregations);
        return query;
    }
    private JSONObject buildHitRateQuery(String uid, String model, String range, String interval, String from, String to) {
        JSONObject query = baseQuery(uid, model, range, interval, from, to);
        addCacheScope(query);
        TimeWindow window = window(range, interval, from, to);
        JSONObject minute = histogram(window, interval);
        JSONObject metrics = new JSONObject();
        metrics.put("route_hit", filterMetric("routeHit", true));
        metrics.put("cache_hit", filterMetric("hasCached", true));
        JSONObject cacheTokens = new JSONObject(); cacheTokens.put("sum", field("cacheToken")); metrics.put("cache_tokens", cacheTokens);
        JSONObject promptTokens = new JSONObject(); promptTokens.put("sum", field("prompt_token")); metrics.put("prompt_tokens", promptTokens);
        minute.put("aggs", metrics);
        JSONObject aggregations = new JSONObject();
        aggregations.put("overall", minute);
        JSONObject overallModelTerms = new JSONObject(); overallModelTerms.put("field", "model.keyword"); overallModelTerms.put("size", 100); overallModelTerms.put("order", orderCount()); overallModelTerms.put("missing", "__unknown_model__");
        JSONObject overallModels = new JSONObject(); overallModels.put("terms", overallModelTerms);
        JSONObject overallModelAggs = new JSONObject(); overallModelAggs.put("minutes", minute); overallModels.put("aggs", overallModelAggs);
        aggregations.put("models", overallModels);
        JSONObject supplierTerms = new JSONObject(); supplierTerms.put("field", "provider_name.keyword"); supplierTerms.put("size", 100); supplierTerms.put("order", orderKeyDesc()); supplierTerms.put("missing", "__unknown_supplier__");
        JSONObject suppliers = new JSONObject(); suppliers.put("terms", supplierTerms);
        JSONObject modelTerms = new JSONObject(); modelTerms.put("field", "model.keyword"); modelTerms.put("size", 100); modelTerms.put("order", orderCount()); modelTerms.put("missing", "__unknown_model__");
        JSONObject models = new JSONObject(); models.put("terms", modelTerms);
        JSONObject modelAggs = new JSONObject(); modelAggs.put("minutes", minute); models.put("aggs", modelAggs);
        JSONObject supplierAggs = new JSONObject(); supplierAggs.put("models", models); suppliers.put("aggs", supplierAggs);
        aggregations.put("suppliers", suppliers);
        query.put("aggregations", aggregations);
        return query;
    }

    private JSONObject buildErrorRateQuery(String uid, String model, String range, String interval, String from, String to) {
        JSONObject query = baseQuery(uid, model, range, interval, from, to);
        TimeWindow window = window(range, interval, from, to);
        JSONObject overallMinute = histogram(window, interval);
        JSONObject supplierMinute = histogram(window, interval);
        JSONObject overallMetrics = new JSONObject(); overallMetrics.put("success", filterStatus(200)); overallMetrics.put("errors", errorFilter()); overallMinute.put("aggs", overallMetrics);
        JSONObject supplierMetrics = new JSONObject(); supplierMetrics.put("success", filterStatus(200)); supplierMetrics.put("errors", errorFilter()); supplierMinute.put("aggs", supplierMetrics);
        JSONObject supplierTerms = new JSONObject(); supplierTerms.put("field", "provider_name.keyword"); supplierTerms.put("size", 100); supplierTerms.put("order", orderKeyAsc()); supplierTerms.put("missing", "__unknown_supplier__");
        JSONObject suppliers = new JSONObject(); suppliers.put("terms", supplierTerms); JSONObject supplierAggs = new JSONObject(); supplierAggs.put("minutes", supplierMinute); suppliers.put("aggs", supplierAggs);
        JSONObject aggregations = new JSONObject(); aggregations.put("overall", overallMinute); aggregations.put("suppliers", suppliers);
        query.put("aggregations", aggregations);
        return query;
    }

    private JSONObject errorFilter() { JSONObject filter = new JSONObject(); JSONObject bool = new JSONObject(); JSONArray mustNot = new JSONArray(); mustNot.add(termQuery("status_code", 200)); bool.put("must_not", mustNot); filter.put("bool", bool); return filter; }
    private JSONObject orderKeyAsc() { JSONObject order = new JSONObject(); order.put("_key", "asc"); return order; }
    private JSONObject orderKeyDesc() { JSONObject order = new JSONObject(); order.put("_key", "desc"); return order; }

    private JSONObject histogram(TimeWindow window, String interval) {
        JSONObject histogram = new JSONObject(); histogram.put("field", "@timestamp"); histogram.put("fixed_interval", interval); histogram.put("time_zone", TIMEZONE); histogram.put("min_doc_count", 0);
        JSONObject bounds = new JSONObject(); bounds.put("min", window.from); bounds.put("max", window.lastBucket); histogram.put("extended_bounds", bounds); histogram.put("hard_bounds", bounds);
        JSONObject dateHistogram = new JSONObject(); dateHistogram.put("date_histogram", histogram); return dateHistogram;
    }

    private JSONObject filterMetric(String field, Object value) { JSONObject filter = new JSONObject(); filter.put("term", term(field, value)); JSONObject result = new JSONObject(); result.put("filter", filter); return result; }
    private JSONObject filterStatus(int status) { return filterMetric("status_code", status); }
    private void addTimingMetrics(JSONObject metrics) {
        metrics.put("latency_avg", avgOf("latency"));
        metrics.put("otps_avg", scriptedAverage("doc.containsKey('completion_token') && !doc['completion_token'].empty && doc.containsKey('latency') && !doc['latency'].empty && doc['latency'].value > 0 ? doc['completion_token'].value * 1000.0 / doc['latency'].value : 0"));
        metrics.put("latency_p95", percentileOf("latency", 95));
        metrics.put("latency_p99", percentileOf("latency", 99));
        metrics.put("ttft_avg", avgOf("ttft"));
        metrics.put("ttft_p95", percentileOf("ttft", 95));
        metrics.put("ttft_p99", percentileOf("ttft", 99));
    }

    private JSONObject avgOf(String name) {
        JSONObject metric = new JSONObject();
        metric.put("avg", field(name));
        return metric;
    }

    private JSONObject scriptedAverage(String source) {
        JSONObject script = new JSONObject(); script.put("source", source);
        JSONObject avg = new JSONObject(); avg.put("script", script);
        JSONObject metric = new JSONObject(); metric.put("avg", avg); return metric;
    }

    private JSONObject percentileOf(String name, int percent) {
        JSONObject spec = field(name);
        JSONArray percents = new JSONArray();
        percents.add(percent);
        spec.put("percents", percents);
        JSONObject metric = new JSONObject();
        metric.put("percentiles", spec);
        return metric;
    }

    private JSONObject field(String field) { JSONObject value = new JSONObject(); value.put("field", field); return value; }
    private JSONObject term(String field, Object value) { JSONObject term = new JSONObject(); term.put(field, value); return term; }
    private JSONObject termQuery(String field, Object value) { JSONObject query = new JSONObject(); query.put("term", term(field, value)); return query; }
    private JSONObject termsQuery(String field, List<String> values) { JSONObject terms = new JSONObject(); terms.put(field, JSONArray.fromObject(values)); JSONObject query = new JSONObject(); query.put("terms", terms); return query; }
    private JSONObject orderCount() { JSONObject order = new JSONObject(); order.put("_count", "desc"); return order; }
    private JSONObject orderByAggregation(String name, String direction) { JSONObject order = new JSONObject(); order.put(name, direction); return order; }

    private TimeWindow window(String range, String interval, String from, String to) {
        int intervalMinutes = intervalMinutes(interval);
        long end = System.currentTimeMillis();
        long start;
        if (from != null && to != null) {
            start = parseTime(from); end = parseTime(to);
        } else {
            int rangeMinutes = rangeMinutes(range);
            end = floorMinute(end); start = end - rangeMinutes * 60000L;
        }
        end = floorInterval(end, intervalMinutes);
        long minutes = ((end - start) / 60000L / intervalMinutes) * intervalMinutes;
        start = end - minutes * 60000L;
        TimeWindow result = new TimeWindow(); result.from = iso(start); result.to = iso(end); result.lastBucket = iso(end - intervalMinutes * 60000L); return result;
    }

    private int intervalMinutes(String interval) { if ("1m".equals(interval)) return 1; if ("5m".equals(interval)) return 5; if ("10m".equals(interval)) return 10; if ("30m".equals(interval)) return 30; if ("1h".equals(interval)) return 60; return 5; }
    private int rangeMinutes(String range) {
        if (range == null) return 120;
        if (range.matches("^[1-9][0-9]*m$")) return Integer.parseInt(range.substring(0, range.length() - 1));
        if (range.matches("^[1-9][0-9]*h$")) return Integer.parseInt(range.substring(0, range.length() - 1)) * 60;
        if (range.matches("^[1-9][0-9]*d$")) return Integer.parseInt(range.substring(0, range.length() - 1)) * 24 * 60;
        return 120;
    }

    private long floorMinute(long value) { return value / 60000L * 60000L; }
    private long floorInterval(long value, int minutes) { return value / (minutes * 60000L) * (minutes * 60000L); }
    private long parseTime(String value) { try { return javax.xml.bind.DatatypeConverter.parseDateTime(value).getTimeInMillis(); } catch (Exception e) { return System.currentTimeMillis(); } }
    private String iso(long value) { SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'"); format.setTimeZone(TimeZone.getTimeZone("UTC")); return format.format(new Date(value)); }

    private String error(int status, String message) { JSONObject result = new JSONObject(); result.put("error", "upstream_error"); result.put("status", status); result.put("message", message == null ? "upstream request failed" : message); return result.toString(); }

    private String hourlyTpmResponse(String uid, String from, String to, String model) {
        String invalid = requireUidAndRange(uid, from, to);
        if (invalid != null) return invalid;
        TimeRange range = parseRange(from, to, false);
        if (range.error != null) return range.error;
        JSONObject response = searchJson(tokenHistogramQuery(uid, model, range.startMs, range.endMs, "1h"));
        if (response.containsKey("error")) return response.toString();
        JSONObject result = ok(uid, range);
        if (model != null) result.put("model", model);
        result.put("points", tokenPoints(buckets(response, "points"), true));
        return result.toString();
    }

    private JSONObject tokenHistogramQuery(String uid, String model, long startMs, long endMs, String interval) {
        JSONObject query = usageQuery(uid, model, startMs, endMs);
        JSONObject histogram = new JSONObject();
        histogram.put("field", "@timestamp");
        if ("1d".equals(interval)) histogram.put("calendar_interval", interval);
        else histogram.put("fixed_interval", interval);
        histogram.put("time_zone", TIMEZONE);
        histogram.put("min_doc_count", 0);
        JSONObject bounds = new JSONObject();
        bounds.put("min", iso(startMs));
        bounds.put("max", iso(Math.max(startMs, endMs - 1)));
        histogram.put("extended_bounds", bounds);
        histogram.put("hard_bounds", bounds);
        JSONObject dateHistogram = new JSONObject();
        dateHistogram.put("date_histogram", histogram);
        JSONObject metrics = new JSONObject();
        JSONObject prompt = new JSONObject(); prompt.put("sum", field("prompt_token")); metrics.put("prompt_tokens", prompt);
        JSONObject completion = new JSONObject(); completion.put("sum", field("completion_token")); metrics.put("completion_tokens", completion);
        dateHistogram.put("aggs", metrics);
        JSONObject aggregations = new JSONObject();
        aggregations.put("points", dateHistogram);
        query.put("aggregations", aggregations);
        return query;
    }

    private JSONObject usageQuery(String uid, String model, long startMs, long endMs) {
        JSONObject query = new JSONObject();
        query.put("size", 0);
        query.put("track_total_hits", false);
        JSONObject bool = new JSONObject();
        JSONArray filters = new JSONArray();
        filters.add(termQuery("uid.keyword", uid.trim()));
        if (model != null && !model.trim().isEmpty()) filters.add(termQuery("model.keyword", model.trim()));
        JSONObject time = new JSONObject();
        time.put("gte", iso(startMs));
        time.put("lt", iso(endMs));
        JSONObject timestamp = new JSONObject();
        timestamp.put("@timestamp", time);
        JSONObject rangeObject = new JSONObject();
        rangeObject.put("range", timestamp);
        filters.add(rangeObject);
        bool.put("filter", filters);
        JSONObject queryObject = new JSONObject();
        queryObject.put("bool", bool);
        query.put("query", queryObject);
        addStandardChannelScope(query);
        return query;
    }

    private JSONObject searchJson(JSONObject query) {
        String body = search(query);
        try {
            JSONObject response = JSONObject.fromObject(body);
            if (response.containsKey("body") && response.get("body") instanceof JSONObject) {
                response = response.getJSONObject("body");
            }
            if (!response.containsKey("aggregations") && shardFailed(response)) {
                JSONObject result = new JSONObject();
                result.put("error", "upstream_error");
                result.put("status", 502);
                result.put("message", shardFailureMessage(response));
                return result;
            }
            return response;
        } catch (Exception e) {
            JSONObject result = new JSONObject();
            result.put("error", "upstream_error");
            result.put("status", 502);
            result.put("message", body);
            return result;
        }
    }

    private boolean shardFailed(JSONObject response) {
        if (!response.containsKey("_shards")) return false;
        JSONObject shards = response.getJSONObject("_shards");
        return shards.containsKey("failed") && shards.getInt("failed") > 0;
    }

    private String shardFailureMessage(JSONObject response) {
        try {
            JSONArray failures = response.getJSONObject("_shards").getJSONArray("failures");
            if (failures != null && failures.size() > 0) {
                JSONObject failure = failures.getJSONObject(0);
                if (failure.containsKey("reason") && failure.get("reason") instanceof JSONObject) {
                    JSONObject reason = failure.getJSONObject("reason");
                    String message = reason.optString("reason");
                    if (message != null && !message.trim().isEmpty()) return message;
                    return reason.toString();
                }
            }
        } catch (Exception ignored) {
        }
        return "elasticsearch shard failure";
    }

    private JSONArray buckets(JSONObject response, String name) {
        if (!response.containsKey("aggregations")) return new JSONArray();
        JSONObject aggregations = response.getJSONObject("aggregations");
        if (!aggregations.containsKey(name)) return new JSONArray();
        JSONObject agg = aggregations.getJSONObject(name);
        if (!agg.containsKey("buckets")) return new JSONArray();
        return agg.getJSONArray("buckets");
    }

    private JSONArray nestedBuckets(JSONObject value, String name) {
        if (value == null || !value.containsKey(name)) return new JSONArray();
        JSONObject aggregation = value.optJSONObject(name);
        return aggregation == null || !aggregation.containsKey("buckets") ? new JSONArray() : aggregation.getJSONArray("buckets");
    }

    private JSONArray tokenPoints(JSONArray buckets, boolean hourly) {
        JSONArray points = new JSONArray();
        for (int i = 0; i < buckets.size(); i++) {
            JSONObject bucket = buckets.getJSONObject(i);
            double prompt = metricValue(bucket, "prompt_tokens");
            double completion = metricValue(bucket, "completion_tokens");
            double tokens = prompt + completion;
            JSONObject point = new JSONObject();
            long bucketTime = bucketTimeMs(bucket);
            if (hourly) {
                point.put("time", formatChina(bucketTime, "yyyy-MM-dd HH:mm:ss"));
                point.put("tpm", round4(tokens / 60.0d));
            } else {
                point.put("date", formatChina(bucketTime, "yyyy-MM-dd"));
            }
            point.put("prompt_tokens", round4(prompt));
            point.put("completion_tokens", round4(completion));
            point.put("tokens", round4(tokens));
            points.add(point);
        }
        return points;
    }

    private long bucketTimeMs(JSONObject bucket) {
        Object key = bucket.opt("key");
        if (key instanceof Number) return ((Number) key).longValue();
        try {
            return Long.parseLong(String.valueOf(key));
        } catch (Exception ignored) {
            return parseTime(bucket.optString("key_as_string"));
        }
    }

    private String formatChina(long value, String pattern) {
        SimpleDateFormat format = new SimpleDateFormat(pattern);
        format.setTimeZone(TimeZone.getTimeZone(TIMEZONE));
        return format.format(new Date(value));
    }

    private double metricValue(JSONObject bucket, String name) {
        if (!bucket.containsKey(name)) return 0d;
        Object value = bucket.getJSONObject(name).opt("value");
        if (value == null || "null".equalsIgnoreCase(String.valueOf(value))) return 0d;
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (Exception e) {
            return 0d;
        }
    }

    private double round4(double value) {
        return Math.round(value * 10000d) / 10000d;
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

    private static class TimeWindow { String from; String to; String lastBucket; }
    private static class TimeRange { long startMs; long endMs; String error; }
}



