package com.mars.mvm.service;

import com.mars.tools.WechatTool;
import net.sf.json.JSONObject;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.util.EntityUtils;
import org.springframework.stereotype.Service;

@Service
public class MvmReportWebhookSender {
    public void sendMarkdown(String webhook, String content) throws Exception {
        JSONObject markdown = new JSONObject(); markdown.put("content", content);
        JSONObject payload = new JSONObject(); payload.put("msgtype", "markdown"); payload.put("markdown", markdown);
        post(webhook, payload);
    }

    public void sendText(String webhook, String content) throws Exception {
        JSONObject text = new JSONObject(); text.put("content", content);
        JSONObject payload = new JSONObject(); payload.put("msgtype", "text"); payload.put("text", text);
        post(webhook, payload);
    }

    public void sendImage(String webhook, String path) throws Exception {
        String[] image = WechatTool.imageChangeBase64(path, true);
        if (image[1] == null || image[1].length() == 0) throw new IllegalStateException("图表文件为空或读取失败");
        JSONObject imageBody = new JSONObject(); imageBody.put("base64", image[1]); imageBody.put("md5", image[0]);
        JSONObject payload = new JSONObject(); payload.put("msgtype", "image"); payload.put("image", imageBody);
        post(webhook, payload);
    }

    protected void post(String webhook, JSONObject payload) throws Exception {
        RequestConfig config = RequestConfig.custom().setConnectTimeout(5000)
                .setConnectionRequestTimeout(5000).setSocketTimeout(30000).build();
        try (CloseableHttpClient client = HttpClients.custom().setDefaultRequestConfig(config).build()) {
            HttpPost post = new HttpPost(webhook);
            post.setEntity(new StringEntity(payload.toString(), "UTF-8"));
            post.setHeader("Content-Type", "application/json; charset=UTF-8");
            try (CloseableHttpResponse response = client.execute(post)) {
                int status = response.getStatusLine().getStatusCode();
                String body = response.getEntity() == null ? "" : EntityUtils.toString(response.getEntity(), "UTF-8");
                if (status < 200 || status >= 300) throw new IllegalStateException("Webhook HTTP " + status);
                JSONObject result;
                try { result = JSONObject.fromObject(body); }
                catch (Exception e) { throw new IllegalStateException("Webhook响应不是有效JSON"); }
                if (!result.containsKey("errcode")) throw new IllegalStateException("Webhook响应缺少errcode");
                if (result.getInt("errcode") != 0) throw new IllegalStateException("Webhook errcode="
                        + result.getInt("errcode") + "：" + result.optString("errmsg", "通知被拒收"));
            }
        }
    }
}
