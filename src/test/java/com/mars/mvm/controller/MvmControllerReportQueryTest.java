package com.mars.mvm.controller;

import junit.framework.TestCase;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;

public class MvmControllerReportQueryTest extends TestCase {
    private Object invoke(String name, Object... args) throws Exception {
        for (Method method : MvmController.class.getDeclaredMethods()) {
            if (method.getName().equals(name) && method.getParameterTypes().length == args.length) {
                method.setAccessible(true);
                return method.invoke(new MvmController(), args);
            }
        }
        throw new NoSuchMethodException(name);
    }

    public void testTopModelQueryOrdersByPromptTokenConsumptionWithoutMinuteBuckets() throws Exception {
        JSONObject query = (JSONObject) invoke("topModelsQuery", "1383561532", 0L, 86400000L, 10);
        JSONObject models = query.getJSONObject("aggregations").getJSONObject("models");
        assertEquals(10, models.getJSONObject("terms").getInt("size"));
        assertEquals("desc", models.getJSONObject("terms").getJSONObject("order").getString("token_total"));
        assertTrue(models.getJSONObject("aggs").getJSONObject("token_total").containsKey("sum"));
        assertTrue(models.getJSONObject("aggs").getJSONObject("token_total").getJSONObject("sum").containsKey("script"));
        assertFalse(query.toString().contains("date_histogram"));
    }

    public void testReportMetricsQueryHasOnlyFilteredModelsAndSixHourWindow() throws Exception {
        List<String> models = Arrays.asList("model-a", "model-b");
        JSONObject query = (JSONObject) invoke("reportMetricsQuery", "1383561532", models,
                "2026-12-16T00:00:00+08:00", "2026-12-16T06:00:00+08:00");
        assertTrue(query.toString().contains("model-a"));
        JSONObject minutes = query.getJSONObject("aggregations").getJSONObject("models")
                .getJSONObject("aggs").getJSONObject("minutes").getJSONObject("date_histogram");
        assertEquals("1m", minutes.getString("fixed_interval"));
        assertTrue(query.toString().contains("otps_avg"));
        JSONArray filters = query.getJSONObject("query").getJSONObject("bool").getJSONArray("filter");
        assertTrue(filters.toString().contains("model-a"));
    }

    public void testReportHitQueryDoesNotBuildSupplierOrOverallTrees() throws Exception {
        JSONObject query = (JSONObject) invoke("reportHitRateQuery", "1383561532", Arrays.asList("model-a"),
                "2026-12-16T00:00:00+08:00", "2026-12-16T06:00:00+08:00");
        JSONObject aggregations = query.getJSONObject("aggregations");
        assertTrue(aggregations.containsKey("models"));
        assertFalse(aggregations.containsKey("suppliers"));
        assertFalse(aggregations.containsKey("overall"));
        assertTrue(query.toString().contains("cache_tokens"));
        assertTrue(query.toString().contains("prompt_tokens"));
    }
}
