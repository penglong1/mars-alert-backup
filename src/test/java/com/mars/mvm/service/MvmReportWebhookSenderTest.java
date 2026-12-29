package com.mars.mvm.service;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import junit.framework.TestCase;
import net.sf.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.Path;

public class MvmReportWebhookSenderTest extends TestCase {
    private HttpServer server;
    private String url, contentType;
    private String responseBody = "{\"errcode\":0}";
    private int status = 200;
    private JSONObject received;

    protected void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/hook", new HttpHandler() {
            public void handle(HttpExchange exchange) {
                try {
                    contentType = exchange.getRequestHeaders().getFirst("Content-Type");
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    InputStream input = exchange.getRequestBody(); byte[] buffer = new byte[4096]; int size;
                    while ((size = input.read(buffer)) > 0) bytes.write(buffer, 0, size);
                    received = JSONObject.fromObject(new String(bytes.toByteArray(), "UTF-8"));
                    byte[] body = responseBody.getBytes("UTF-8"); exchange.sendResponseHeaders(status, body.length);
                    exchange.getResponseBody().write(body);
                } catch (Exception e) { throw new RuntimeException(e);
                } finally { exchange.close(); }
            }
        });
        server.start(); url = "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";
    }
    protected void tearDown() { server.stop(0); }

    public void testSuccessUsesJsonAndNoUnexpectedMentions() throws Exception {
        new MvmReportWebhookSender().sendMarkdown(url, "中文报告");
        assertTrue(contentType.startsWith("application/json"));
        assertEquals("中文报告", received.getJSONObject("markdown").getString("content"));
        assertFalse(received.containsKey("mentioned_list"));
    }

    public void testHttpAndBusinessErrorsAreRejected() throws Exception {
        MvmReportWebhookSender sender = new MvmReportWebhookSender();
        status = 500; assertFailure(sender, "HTTP 500");
        status = 200; responseBody = "{\"errcode\":40058,\"errmsg\":\"invalid webhook\"}";
        assertFailure(sender, "40058");
        responseBody = "<html>Bad Gateway</html>"; assertFailure(sender, "有效JSON");
        responseBody = "{}"; assertFailure(sender, "缺少errcode");
    }

    public void testImageUsesBase64AndMd5AndChecksErrcode() throws Exception {
        Path file = Files.createTempFile("mvm-report-image", ".png");
        try {
            Files.write(file, new byte[]{1, 2, 3});
            new MvmReportWebhookSender().sendImage(url, file.toString());
            assertEquals("image", received.getString("msgtype"));
            assertTrue(received.getJSONObject("image").getString("base64").length() > 0);
            assertEquals(32, received.getJSONObject("image").getString("md5").length());
            responseBody = "{\"errcode\":45009,\"errmsg\":\"rate limit\"}";
            try { new MvmReportWebhookSender().sendImage(url, file.toString()); fail("expected image rejection"); }
            catch (IllegalStateException e) { assertTrue(e.getMessage().contains("45009")); }
        } finally { Files.deleteIfExists(file); }
    }

    private void assertFailure(MvmReportWebhookSender sender, String message) throws Exception {
        try { sender.sendMarkdown(url, "test"); fail("expected failure"); }
        catch (IllegalStateException e) { assertTrue(e.getMessage(), e.getMessage().contains(message)); }
    }
}
