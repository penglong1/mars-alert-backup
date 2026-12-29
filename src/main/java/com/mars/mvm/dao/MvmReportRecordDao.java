package com.mars.mvm.dao;

import com.mars.mvm.entity.MvmReportConfig;
import com.mars.util.BaseDao;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Component
public class MvmReportRecordDao extends BaseDao {
    public static class RunStart {
        public final long id;
        public final MvmReportConfig config;
        public RunStart(long id, MvmReportConfig config) { this.id = id; this.config = config; }
    }

    /** The daily claim and its durable running record commit together. */
    public RunStart begin(MvmReportConfig expected, LocalDate reportDate) throws Exception {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                String sql = "update mvm_report_config set last_sent_date=? where id=? and enabled=1 and report_time=? and (last_sent_date='1970-01-01' or last_sent_date < ?)";
                try (PreparedStatement statement = conn.prepareStatement(sql)) {
                    statement.setString(1, reportDate.toString()); statement.setInt(2, expected.getId());
                    statement.setString(3, expected.getTime()); statement.setString(4, reportDate.toString());
                    if (statement.executeUpdate() == 0) { conn.rollback(); return null; }
                }
                MvmReportConfig current;
                try (PreparedStatement statement = conn.prepareStatement("select * from mvm_report_config where id=?")) {
                    statement.setInt(1, expected.getId());
                    try (ResultSet rs = statement.executeQuery()) {
                        if (!rs.next()) throw new IllegalStateException("报告配置不存在");
                        current = MvmReportConfigDao.map(rs);
                    }
                }
                sql = "insert into mvm_report_send_record(report_id,uid,report_date,scheduled_time,status,failure_reason,fetch_errors_json,webhook_results_json,started_at) values(?,?,?,?, 'running','', '[]','[]',?)";
                long id;
                try (PreparedStatement statement = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setInt(1, current.getId()); statement.setString(2, current.getUid());
                    statement.setString(3, reportDate.toString()); statement.setString(4, current.getTime());
                    statement.setString(5, now()); statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) throw new IllegalStateException("未获取到发送记录ID");
                        id = keys.getLong(1);
                    }
                }
                conn.commit();
                return new RunStart(id, current);
            } catch (Exception e) { conn.rollback(); throw e; }
        }
    }

    public void finish(long id, String status, String failureStage, String failureReason,
                       int attempts, int modelCount, JSONArray fetchErrors, JSONArray webhookResults, String logPath) throws Exception {
        String sql = "update mvm_report_send_record set status=?,failure_stage=?,failure_reason=?,fetch_attempts=?,model_count=?,fetch_errors_json=?,webhook_results_json=?,log_path=?,finished_at=? where id=? and status='running'";
        try (Connection conn = getConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, status); statement.setString(2, failureStage); statement.setString(3, failureReason);
            statement.setInt(4, attempts); statement.setInt(5, modelCount); statement.setString(6, fetchErrors.toString());
            statement.setString(7, webhookResults.toString()); statement.setString(8, logPath);
            statement.setString(9, now()); statement.setLong(10, id);
            if (statement.executeUpdate() != 1) throw new IllegalStateException("发送记录结束状态保存失败，recordId=" + id);
        }
    }

    public JSONObject list(String uid, String status, Integer reportId, int page, int pageSize) throws Exception {
        StringBuilder where = new StringBuilder(" where 1=1");
        List<Object> params = new ArrayList<Object>();
        if (uid.length() > 0) { where.append(" and uid=?"); params.add(uid); }
        if (status.length() > 0) { where.append(" and status=?"); params.add(status); }
        if (reportId != null) { where.append(" and report_id=?"); params.add(reportId); }
        try (Connection conn = getConnection()) {
            long total;
            try (PreparedStatement statement = conn.prepareStatement("select count(*) from mvm_report_send_record" + where)) {
                bind(statement, params);
                try (ResultSet rs = statement.executeQuery()) { rs.next(); total = rs.getLong(1); }
            }
            JSONArray items = new JSONArray();
            String sql = "select * from mvm_report_send_record" + where + " order by id desc limit ? offset ?";
            try (PreparedStatement statement = conn.prepareStatement(sql)) {
                bind(statement, params); statement.setInt(params.size() + 1, pageSize);
                statement.setLong(params.size() + 2, ((long) page - 1L) * pageSize);
                try (ResultSet rs = statement.executeQuery()) { while (rs.next()) items.add(map(rs)); }
            }
            JSONObject data = new JSONObject(); data.put("items", items); data.put("total", total);
            data.put("page", page); data.put("page_size", pageSize); return data;
        }
    }

    private JSONObject map(ResultSet rs) throws Exception {
        JSONObject item = new JSONObject();
        item.put("id", rs.getLong("id")); item.put("report_id", rs.getInt("report_id")); item.put("uid", rs.getString("uid"));
        item.put("report_date", rs.getString("report_date")); item.put("scheduled_time", rs.getString("scheduled_time"));
        item.put("status", rs.getString("status")); item.put("failure_stage", rs.getString("failure_stage"));
        item.put("failure_reason", rs.getString("failure_reason")); item.put("fetch_attempts", rs.getInt("fetch_attempts"));
        item.put("model_count", rs.getInt("model_count")); item.put("fetch_errors", jsonArray(rs.getString("fetch_errors_json")));
        item.put("webhook_results", jsonArray(rs.getString("webhook_results_json")));
        item.put("started_at", rs.getString("started_at")); item.put("finished_at", rs.getString("finished_at"));
        return item;
    }

    private void bind(PreparedStatement statement, List<Object> params) throws Exception {
        for (int i = 0; i < params.size(); i++) statement.setObject(i + 1, params.get(i));
    }
    private String now() { return LocalDateTime.now(ZoneId.of("Asia/Shanghai")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")); }
    private JSONArray jsonArray(String value) { return value == null || value.trim().length() == 0 ? new JSONArray() : JSONArray.fromObject(value); }
}
