package com.mars.qq.schedule;

import com.mars.qq.dao.QqDao;
import com.mars.qq.entity.MonthlyRankSnapshot;
import com.mars.ticket.controller.TicketController;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@Component
public class MonthlyRankSnapshotSchedule {

    private Logger logger = LoggerFactory.getLogger(MonthlyRankSnapshotSchedule.class);

    private static final String TOKEN_URL = "https://acc.qbox.me/oauth2/token";
    private static final String UID_BY_LEVEL_URL = "http://gaea-admin.bo.internal.qiniu.io/api/developer/uids/by-level";
    private static final String OAUTH_USERNAME = "qcos-qboxacc@qiniu.com";
    private static final String OAUTH_PASSWORD = "BgVfeD3uqp2QS78Tnqku4r67P3c6849MHE5CHNCJ";
    private static final int PAGE_LIMIT = 1000;
    private static final String[] LEVELS = {"L6", "L7", "L8", "L9", "L10"};

    @Autowired
    private QqDao qqDao;

    @Async
    @Scheduled(cron = "0 10 10 * * ?")
    //@Scheduled(cron = "0/60 * * * * *")
    public void snapshotQualifiedCustomers() {
        logger.info("[snapshotQualifiedCustomers] in");
        try {
            SnapshotResult result = resetTodaySnapshot();
            logger.info("[snapshotQualifiedCustomers] done, snapshot_day=" + result.getSnapshotDay() + ", saved=" + result.getSavedCount());
        } catch (Exception e) {
            logger.error("[snapshotQualifiedCustomers] err", e);
        }
        logger.info("[snapshotQualifiedCustomers] out");
    }

    public SnapshotResult resetTodaySnapshot() throws Exception {
        String snapshotDay = new SimpleDateFormat("yyyy-MM-dd").format(new Date());
        String accessToken = fetchAccessToken();
        Map<String, Set<String>> levelGteUids = new LinkedHashMap<String, Set<String>>();

        for (int i = 0; i < LEVELS.length; i++) {
            String level = LEVELS[i];
            logger.info("[resetTodaySnapshot] fetching level_gte=" + level);
            Set<String> uids = fetchUidsByLevel(level, accessToken);
            levelGteUids.put(level, uids);
            logger.info("[resetTodaySnapshot] level_gte=" + level + ", uid_count=" + uids.size());
        }

        List<MonthlyRankSnapshot> allItems = buildExactLevelSnapshots(levelGteUids, snapshotDay);
        int qualifiedCount = allItems.size();
        int retainedCount = appendHistoricalSnapshots(allItems, snapshotDay);
        logger.info("[resetTodaySnapshot] L6+=" + qualifiedCount + ", historical_retained=" + retainedCount + ", total=" + allItems.size());

        qqDao.replaceRankSnapshots(snapshotDay, allItems);
        logger.info("[resetTodaySnapshot] done, snapshot_day=" + snapshotDay + ", saved=" + allItems.size());
        return new SnapshotResult(snapshotDay, allItems.size());
    }

    public static class SnapshotResult {
        private String snapshotDay;
        private int savedCount;

        public SnapshotResult(String snapshotDay, int savedCount) {
            this.snapshotDay = snapshotDay;
            this.savedCount = savedCount;
        }

        public String getSnapshotDay() {
            return snapshotDay;
        }

        public int getSavedCount() {
            return savedCount;
        }
    }

    private String fetchAccessToken() throws Exception {
        String formBody = "grant_type=password" +
                "&username=" + URLEncoder.encode(OAUTH_USERNAME, "UTF-8") +
                "&password=" + URLEncoder.encode(OAUTH_PASSWORD, "UTF-8");
        String response = postForm(TOKEN_URL, formBody);
        JSONObject json = JSONObject.fromObject(response);
        String accessToken = json.optString("access_token", "");
        if (accessToken.length() == 0) {
            throw new IllegalStateException("fetch access_token failed: " + response);
        }
        return accessToken;
    }

    private Set<String> fetchUidsByLevel(String level, String accessToken) throws Exception {
        Set<String> uids = new TreeSet<String>();
        long marker = 0L;
        boolean hasMore = true;

        while (hasMore) {
            JSONObject page = fetchUidPage(level, marker, accessToken);
            int code = page.optInt("code", 0);
            if (code != 200) {
                throw new IllegalStateException("fetch uid page failed, level=" + level +
                        ", marker=" + marker + ", response=" + page.toString());
            }

            JSONObject data = page.getJSONObject("data");
            JSONArray uidArray = data.getJSONArray("uids");
            for (int i = 0; i < uidArray.size(); i++) {
                uids.add(String.valueOf(uidArray.getLong(i)));
            }

            hasMore = data.optBoolean("has_more", false);
            if (hasMore) {
                if (!data.containsKey("next_marker")) {
                    throw new IllegalStateException("next_marker missing, level=" + level + ", marker=" + marker);
                }
                long nextMarker = data.getLong("next_marker");
                if (nextMarker <= marker) {
                    throw new IllegalStateException("next_marker not advanced, level=" + level +
                            ", marker=" + marker + ", next_marker=" + nextMarker);
                }
                marker = nextMarker;
            }
        }
        return uids;
    }

    private JSONObject fetchUidPage(String level, long marker, String accessToken) throws Exception {
        StringBuilder urlBuilder = new StringBuilder(UID_BY_LEVEL_URL);
        urlBuilder.append("?level_gte=").append(URLEncoder.encode(level, "UTF-8"));
        urlBuilder.append("&limit=").append(PAGE_LIMIT);
        if (marker > 0) {
            urlBuilder.append("&marker=").append(marker);
        }
        return JSONObject.fromObject(getJson(urlBuilder.toString(), accessToken));
    }

    private List<MonthlyRankSnapshot> buildExactLevelSnapshots(Map<String, Set<String>> levelGteUids,
                                                               String snapshotDay) {
        Map<String, String> uidLevelMap = new HashMap<String, String>();
        for (int i = LEVELS.length - 1; i >= 0; i--) {
            String level = LEVELS[i];
            Set<String> uids = levelGteUids.get(level);
            if (uids == null) {
                continue;
            }
            for (String uid : uids) {
                if (!uidLevelMap.containsKey(uid)) {
                    uidLevelMap.put(uid, level);
                }
            }
        }

        List<MonthlyRankSnapshot> snapshots = new ArrayList<MonthlyRankSnapshot>();
        Set<String> sortedUids = new TreeSet<String>(uidLevelMap.keySet());
        for (String uid : sortedUids) {
            String level = uidLevelMap.get(uid);
            MonthlyRankSnapshot snapshot = new MonthlyRankSnapshot();
            snapshot.setUid(uid);
            snapshot.setCompanyName("");
            snapshot.setRank(level);
            snapshot.setLevel(level);
            snapshot.setSnapshotDay(snapshotDay);
            snapshots.add(snapshot);
        }
        return snapshots;
    }

    /**
     * 把曾经写入过快照、但今天不在 L6–L10 里的 uid 补回来。
     * 等级取当前真实等级；查不到时沿用该 uid 最近一次快照等级，保证当天人数不会比历史更少。
     */
    private int appendHistoricalSnapshots(List<MonthlyRankSnapshot> snapshots, String snapshotDay) throws Exception {
        Map<String, String[]> historical = qqDao.getLatestRankSnapshotByUid();
        Set<String> included = new HashSet<String>();
        for (MonthlyRankSnapshot snapshot : snapshots) {
            included.add(snapshot.getUid());
        }

        int retained = 0;
        int levelFetchFailed = 0;
        Set<String> historicalUids = new TreeSet<String>(historical.keySet());
        for (String uid : historicalUids) {
            if (included.contains(uid)) {
                continue;
            }
            String[] meta = historical.get(uid);
            String companyName = meta == null || meta.length == 0 || meta[0] == null ? "" : meta[0];
            String fallbackLevel = meta == null || meta.length < 2 || meta[1] == null ? "" : meta[1];
            String level = fallbackLevel;
            try {
                String currentLevel = TicketController.getCurrentLevel(uid);
                if (currentLevel != null && currentLevel.length() > 0) {
                    level = currentLevel;
                }
            } catch (Exception e) {
                levelFetchFailed++;
                logger.warn("[resetTodaySnapshot] current level failed, uid=" + uid + ", fallback=" + fallbackLevel + ", err=" + e.getMessage());
            }
            if (level == null || level.length() == 0) {
                level = "L0";
            }

            MonthlyRankSnapshot snapshot = new MonthlyRankSnapshot();
            snapshot.setUid(uid);
            snapshot.setCompanyName(companyName);
            snapshot.setRank(level);
            snapshot.setLevel(level);
            snapshot.setSnapshotDay(snapshotDay);
            snapshots.add(snapshot);
            included.add(uid);
            retained++;
        }
        if (levelFetchFailed > 0) {
            logger.warn("[resetTodaySnapshot] historical level fallback count=" + levelFetchFailed);
        }
        return retained;
    }

    private String getJson(String urlStr, String accessToken) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("Authorization", "Bearer " + accessToken);
        conn.setRequestProperty("Accept", "application/json;charset=UTF-8");
        return readResponse(conn);
    }

    private String postForm(String urlStr, String formBody) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(30000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8");
        conn.setRequestProperty("Accept", "application/json;charset=UTF-8");

        OutputStreamWriter writer = new OutputStreamWriter(conn.getOutputStream(), StandardCharsets.UTF_8);
        try {
            writer.write(formBody);
            writer.flush();
        } finally {
            writer.close();
        }
        return readResponse(conn);
    }

    private String readResponse(HttpURLConnection conn) throws Exception {
        int responseCode = conn.getResponseCode();
        BufferedReader reader;
        if (responseCode >= 200 && responseCode < 300) {
            reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
        } else {
            reader = new BufferedReader(new InputStreamReader(conn.getErrorStream(), StandardCharsets.UTF_8));
        }

        StringBuilder sb = new StringBuilder();
        String line;
        try {
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        } finally {
            reader.close();
            conn.disconnect();
        }
        return sb.toString();
    }

    public void fillJuneLevels() {
        logger.info("[fillJuneLevels] start filling missing level for 2026-06...");
        long startTime = System.currentTimeMillis();
        int successCount = 0;
        int failCount = 0;
        try {
            List<MonthlyRankSnapshot> list = qqDao.getRankSnapshotsByMonthWithNullLevel("2026-06");
            logger.info("[fillJuneLevels] pending count: {}", list.size());

            for (MonthlyRankSnapshot s : list) {
                try {
                    String level = TicketController.getCurrentLevel(s.getUid());
                    qqDao.updateRankSnapshotLevel(s.getId(), level);
                    successCount++;
                    logger.info("[fillJuneLevels] success: id={}, uid={}, level={}", s.getId(), s.getUid(), level);
                } catch (Exception e) {
                    failCount++;
                    logger.error("[fillJuneLevels] failed: id={}, uid={}, errMsg={}", s.getId(), s.getUid(), e.getMessage());
                }
            }
        } catch (Exception e) {
            logger.error("[fillJuneLevels] query pending list error", e);
        }

        long elapsed = System.currentTimeMillis() - startTime;
        logger.info("[fillJuneLevels] done. success={}, failed={}, elapsed={}ms", successCount, failCount, elapsed);
    }
}
