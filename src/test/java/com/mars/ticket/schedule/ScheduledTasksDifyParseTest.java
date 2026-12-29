package com.mars.ticket.schedule;

import junit.framework.TestCase;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

public class ScheduledTasksDifyParseTest extends TestCase {
    public void testParseNestedStringResultFromOutputs() {
        ScheduledTasks tasks = new ScheduledTasks();
        JSONObject outputs = new JSONObject();
        outputs.put("result", "{\"result\":\"1\"}");
        JSONObject data = new JSONObject();
        data.put("outputs", outputs);
        JSONObject body = new JSONObject();
        body.put("data", data);
        assertEquals(Integer.valueOf(1), tasks.parseGroupQuestionCloseResult(body.toString()));
    }

    public void testParseZeroSkipsAlarm() {
        ScheduledTasks tasks = new ScheduledTasks();
        JSONObject outputs = new JSONObject();
        outputs.put("result", "{\"result\":\"0\"}");
        JSONObject data = new JSONObject();
        data.put("outputs", outputs);
        JSONObject body = new JSONObject();
        body.put("data", data);
        assertEquals(Integer.valueOf(0), tasks.parseGroupQuestionCloseResult(body.toString()));
    }

    public void testParseDirectIntegerResult() {
        ScheduledTasks tasks = new ScheduledTasks();
        JSONObject outputs = new JSONObject();
        outputs.put("result", 1);
        JSONObject data = new JSONObject();
        data.put("outputs", outputs);
        JSONObject body = new JSONObject();
        body.put("data", data);
        assertEquals(Integer.valueOf(1), tasks.parseGroupQuestionCloseResult(body.toString()));
    }

    public void testEmptyResponseDoesNotBlock() {
        ScheduledTasks tasks = new ScheduledTasks();
        assertNull(tasks.parseGroupQuestionCloseResult(null));
        assertNull(tasks.parseGroupQuestionCloseResult(""));
        assertNull(tasks.parseGroupQuestionCloseResult("{not-json"));
    }

    public void testParseAiContentZeroAndOne() {
        ScheduledTasks tasks = new ScheduledTasks();
        assertEquals(Integer.valueOf(0), tasks.parseGroupQuestionCloseAiContent("0"));
        assertEquals(Integer.valueOf(1), tasks.parseGroupQuestionCloseAiContent("1"));
        assertNull(tasks.parseGroupQuestionCloseAiContent(null));
        assertNull(tasks.parseGroupQuestionCloseAiContent(""));
        assertNull(tasks.parseGroupQuestionCloseAiContent("not-a-flag"));
    }

    public void testParseAiChatCompletionsContent() {
        ScheduledTasks tasks = new ScheduledTasks();
        JSONObject zeroMessage = new JSONObject();
        zeroMessage.put("content", "0");
        JSONObject zeroChoice = new JSONObject();
        zeroChoice.put("message", zeroMessage);
        JSONArray zeroChoices = new JSONArray();
        zeroChoices.add(zeroChoice);
        JSONObject zeroBody = new JSONObject();
        zeroBody.put("choices", zeroChoices);
        assertEquals(Integer.valueOf(0), tasks.parseGroupQuestionCloseAiResult(zeroBody.toString()));

        JSONObject oneMessage = new JSONObject();
        oneMessage.put("content", "1");
        JSONObject oneChoice = new JSONObject();
        oneChoice.put("message", oneMessage);
        JSONArray oneChoices = new JSONArray();
        oneChoices.add(oneChoice);
        JSONObject oneBody = new JSONObject();
        oneBody.put("choices", oneChoices);
        assertEquals(Integer.valueOf(1), tasks.parseGroupQuestionCloseAiResult(oneBody.toString()));

        assertNull(tasks.parseGroupQuestionCloseAiResult(null));
        assertNull(tasks.parseGroupQuestionCloseAiResult(""));
    }
}
