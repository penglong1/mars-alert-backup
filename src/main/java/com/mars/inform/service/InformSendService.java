package com.mars.inform.service;

import com.mars.inform.dao.InformTaskDao;
import com.mars.inform.entity.InformTask;
import net.sf.json.JSONObject;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Service
public class InformSendService {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    private static final String SEND_URL = "http://47.117.170.121:9000/sendTextMessageToGroup";
    private static final long INTERVAL_MS = 3000L;

    @Autowired
    private InformTaskDao informTaskDao;

    @Async
    public void startSend(int informId, String content) {
        logger.info("[InformSend] start send for informId={}", informId);
        try {
            List<InformTask> tasks = informTaskDao.getTasksByInformId(informId);
            for (InformTask task : tasks) {
                if (task.getStatus() == 1) {
                    continue; // 跳过已通知的
                }
                try {
                    sendToGroup(task.getGroupId(), content);
                    informTaskDao.updateStatus(task.getId(), 1);
                    logger.info("[InformSend] sent to group={}, taskId={}", task.getGroupId(), task.getId());
                } catch (Exception e) {
                    logger.error("[InformSend] failed to send to group={}, taskId={}", task.getGroupId(), task.getId(), e);
                }
                // 间隔3s
                Thread.sleep(INTERVAL_MS);
            }
            logger.info("[InformSend] complete for informId={}", informId);
        } catch (Exception e) {
            logger.error("[InformSend] error for informId=" + informId, e);
        }
    }

    private void sendToGroup(String chatRoomId, String msg) throws Exception {
        JSONObject body = new JSONObject();
        body.put("chat_room_id", chatRoomId);
        body.put("user_list", new String[]{});
        body.put("msg", msg);

        HttpURLConnection conn = null;
        OutputStreamWriter writer = null;
        BufferedReader reader = null;
        try {
            URL url = new URL(SEND_URL);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setRequestProperty("Content-Type", "application/json;charset=UTF-8");
            conn.setDoOutput(true);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(10000);

            writer = new OutputStreamWriter(conn.getOutputStream(), StandardCharsets.UTF_8);
            writer.write(body.toString());
            writer.flush();

            int responseCode = conn.getResponseCode();
            if (responseCode == 200) {
                reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            } else {
                reader = new BufferedReader(new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8));
            }

            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
            logger.info("[InformSend] sendToGroup response: code={}, body={}", responseCode, sb.toString());
        } finally {
            if (reader != null) reader.close();
            if (writer != null) writer.close();
            if (conn != null) conn.disconnect();
        }
    }
}