package com.mars.mvm.dao;

import com.mars.mvm.entity.MvmReportConfig;
import com.mars.util.BaseDao;
import com.mars.util.MarsUtil;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

@Component
public class MvmReportConfigDao extends BaseDao {
    private static final String COLUMNS = "id,uid,webhooks_json,tags_json,extend_enabled,report_time,topn,enabled,last_sent_date";
    private static final String EMPTY_DATE = "1970-01-01";

    public List<MvmReportConfig> list() throws Exception {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("select " + COLUMNS + " from mvm_report_config order by id desc");
             ResultSet rs = statement.executeQuery()) {
            return readRows(rs);
        }
    }

    public MvmReportConfig get(int id) throws Exception {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("select " + COLUMNS + " from mvm_report_config where id=?")) {
            statement.setInt(1, id);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? map(rs) : null;
            }
        }
    }

    /** Omitted id creates a new report. An existing id updates only that report. */
    public int save(MvmReportConfig config) throws Exception {
        boolean updating = config.getId() > 0;
        String sql = updating
                ? "update mvm_report_config set uid=?,webhooks_json=?,tags_json=?,extend_enabled=?,report_time=?,topn=?,enabled=? where id=?"
                : "insert into mvm_report_config(uid,webhooks_json,tags_json,extend_enabled,report_time,topn,enabled) values(?,?,?,?,?,?,?)";
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, config.getUid());
            statement.setString(2, MarsUtil.listToJson(config.getWebhooks()));
            statement.setString(3, MarsUtil.listToJson(config.getTags()));
            statement.setInt(4, config.isExtend() ? 1 : 0);
            statement.setString(5, config.getTime());
            statement.setInt(6, config.getTopn());
            statement.setInt(7, config.isEnabled() ? 1 : 0);
            if (updating) statement.setInt(8, config.getId());
            int affected = statement.executeUpdate();
            if (updating) return affected > 0 ? config.getId() : 0;
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new IllegalStateException("未获取到新报告ID");
                return keys.getInt(1);
            }
        }
    }

    public int delete(int id) throws Exception {
        try (Connection conn = getConnection();
             PreparedStatement statement = conn.prepareStatement("delete from mvm_report_config where id=?")) {
            statement.setInt(1, id);
            return statement.executeUpdate();
        }
    }

    public List<MvmReportConfig> listDue(String time) throws Exception {
        String sql = "select " + COLUMNS + " from mvm_report_config where enabled=1 and report_time=? order by id";
        try (Connection conn = getConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, time);
            try (ResultSet rs = statement.executeQuery()) {
                return readRows(rs);
            }
        }
    }

    public boolean claimForDate(int id, String time, String date) throws Exception {
        String sql = "update mvm_report_config set last_sent_date=? where id=? and enabled=1 and report_time=? and (last_sent_date='1970-01-01' or last_sent_date < ?)";
        try (Connection conn = getConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, date);
            statement.setInt(2, id);
            statement.setString(3, time);
            statement.setString(4, date);
            return statement.executeUpdate() > 0;
        }
    }

    public void releaseForDate(int id, String date) throws Exception {
        String sql = "update mvm_report_config set last_sent_date='1970-01-01' where id=? and last_sent_date=?";
        try (Connection conn = getConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setInt(1, id);
            statement.setString(2, date);
            statement.executeUpdate();
        }
    }

    private List<MvmReportConfig> readRows(ResultSet rs) throws Exception {
        List<MvmReportConfig> result = new ArrayList<MvmReportConfig>();
        while (rs.next()) result.add(map(rs));
        return result;
    }

    static MvmReportConfig map(ResultSet rs) throws Exception {
        MvmReportConfig config = new MvmReportConfig();
        config.setId(rs.getInt("id"));
        config.setUid(rs.getString("uid"));
        config.setWebhooks(MarsUtil.jsonToList(rs.getString("webhooks_json")));
        List<String> tags = new ArrayList<String>();
        for (String rawTag : MarsUtil.jsonToList(rs.getString("tags_json"))) {
            String tag = "code".equals(rawTag) ? "err_code" : rawTag;
            if (MvmReportConfig.SUPPORTED_TAGS.contains(tag) && !tags.contains(tag)) tags.add(tag);
        }
        config.setTags(tags);
        config.setExtend(rs.getInt("extend_enabled") == 1);
        config.setTime(rs.getString("report_time"));
        int topn = rs.getInt("topn");
        config.setTopn(topn < 1 ? 5 : Math.min(topn, 100));
        config.setEnabled(rs.getInt("enabled") == 1);
        String lastSentDate = rs.getString("last_sent_date");
        config.setLastSentDate(EMPTY_DATE.equals(lastSentDate) ? null : lastSentDate);
        return config;
    }
}
