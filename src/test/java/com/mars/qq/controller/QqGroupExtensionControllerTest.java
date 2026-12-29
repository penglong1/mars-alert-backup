package com.mars.qq.controller;

import junit.framework.TestCase;
import com.mars.qq.client.QqGroupHookClient;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.TimeZone;

public class QqGroupExtensionControllerTest extends TestCase {
    private String format(Calendar date) {
        SimpleDateFormat formatter = new SimpleDateFormat("yyMMdd");
        formatter.setTimeZone(TimeZone.getTimeZone("Asia/Shanghai"));
        return formatter.format(date.getTime());
    }

    private boolean expired(String name) throws Exception {
        Method method = QqGroupExtensionController.class.getDeclaredMethod("isExpired", String.class);
        method.setAccessible(true);
        return (Boolean) method.invoke(null, name);
    }

    public void testMissingAndLegacyMarkersAreExpired() throws Exception {
        assertTrue(expired("供应商对接群"));
        assertTrue(expired("供应商对接群<176>"));
    }

    public void testOnlyPastUnqualifiedDeadlineIsExpired() throws Exception {
        Calendar day = Calendar.getInstance(TimeZone.getTimeZone("Asia/Shanghai"));
        day.add(Calendar.DAY_OF_MONTH, -1);
        String yesterday = format(day);
        assertTrue(expired("群<0-" + yesterday + "-0-1>"));
        day.add(Calendar.DAY_OF_MONTH, 2);
        String tomorrow = new SimpleDateFormat("yyMMdd").format(day.getTime());
        assertFalse(expired("群<0-" + tomorrow + "-0-1>"));
        assertFalse(expired("群<1-000000-0-0>"));
    }

    public void testRenewalReplacesOldTag() throws Exception {
        Method method = QqGroupExtensionController.class.getDeclaredMethod("renewedName", String.class);
        method.setAccessible(true);
        String name = (String) method.invoke(null, "供应商对接群<176>");
        Calendar nextMonth = Calendar.getInstance();
        nextMonth.add(Calendar.MONTH, 1);
        assertEquals("供应商对接群<0-" + format(nextMonth) + "-0-1>", name);
    }
    public void testInviteHookAcceptsErrnoSuccess() throws Exception {
        Method method = QqGroupHookClient.class.getDeclaredMethod("parseInviteStatus", String.class);
        method.setAccessible(true);
        QqGroupHookClient client = new QqGroupHookClient();
        assertEquals("success", method.invoke(client, "{\"errno\":0,\"errmsg\":\"ok\"}"));
        assertEquals("failed", method.invoke(client, "{\"errno\":1,\"errmsg\":\"error\"}"));
    }

    public void testUpdateGroupNameSuccessUsesErrno() {
        QqGroupExtensionController.ensureUpdateGroupNameOk(net.sf.json.JSONObject.fromObject("{\"errno\":0,\"errmsg\":\"ok\",\"group_id\":\"R:xxx\",\"group_name\":\"新群名\"}"));
    }

    public void testUpdateGroupNameFailureUsesErrmsg() {
        try {
            QqGroupExtensionController.ensureUpdateGroupNameOk(net.sf.json.JSONObject.fromObject("{\"errno\":1,\"errmsg\":\"更新失败\",\"group_id\":\"R:xxx\",\"group_name\":\"新群名\"}"));
            fail("expected failure");
        } catch (IllegalStateException e) {
            assertEquals("修改群标记失败：更新失败", e.getMessage());
        }
    }

    public void testUpdateGroupNameExceptionUsesErrmsg() {
        try {
            QqGroupExtensionController.ensureUpdateGroupNameOk(net.sf.json.JSONObject.fromObject("{\"errno\":-1,\"errmsg\":\"异常信息\"}"));
            fail("expected failure");
        } catch (IllegalStateException e) {
            assertEquals("修改群标记失败：异常信息", e.getMessage());
        }
    }
}
