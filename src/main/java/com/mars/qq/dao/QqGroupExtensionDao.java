package com.mars.qq.dao;

import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class QqGroupExtensionDao extends BaseDao {
    public Map<String, String> findSalesGroup(String groupNumber, String proposer) throws Exception {
        String sql = "SELECT g.uid, g.qq, g.name FROM qq_groups g " +
                "INNER JOIN developers d ON d.uid = g.uid " +
                "INNER JOIN users u ON u.sf_sales_id = d.sf_sales_id " +
                "WHERE g.qq = ? AND u.username = ? LIMIT 1";
        try (Connection conn = getMarsConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, groupNumber);
            statement.setString(2, proposer);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return null;
                Map<String, String> group = new LinkedHashMap<String, String>();
                group.put("uid", rows.getString("uid"));
                group.put("group_number", rows.getString("qq"));
                group.put("group_name", rows.getString("name"));
                return group;
            }
        }
    }

    public long create(String groupNumber, String uid, String groupName, String proposer, String tokenHash) throws Exception {
        String expireSql = "UPDATE qq_group_extension SET approval_status = 'expired', pending_group = CONCAT('#', id), " +
                "decided_at = NOW() WHERE pending_group = ? AND expires_at <= NOW()";
        String insertSql = "INSERT INTO qq_group_extension " +
                "(group_number, uid, old_group_name, proposer, approval_status, pending_group, token_hash, expires_at) " +
                "VALUES (?, ?, ?, ?, 'pending', ?, ?, DATE_ADD(NOW(), INTERVAL 7 DAY))";
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement statement = conn.prepareStatement(expireSql)) {
                    statement.setString(1, groupNumber);
                    statement.executeUpdate();
                }
                long id;
                try (PreparedStatement statement = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    statement.setString(1, groupNumber);
                    statement.setString(2, uid);
                    statement.setString(3, groupName);
                    statement.setString(4, proposer);
                    statement.setString(5, groupNumber);
                    statement.setString(6, tokenHash);
                    statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) throw new IllegalStateException("extension id missing");
                        id = keys.getLong(1);
                    }
                }
                conn.commit();
                return id;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public void finishPendingNotification(long id, String note) throws Exception {
        String sql = "UPDATE qq_group_extension SET approval_status = 'failed', decision_note = ?, " +
                "pending_group = CONCAT('#', id), decided_at = NOW() WHERE id = ? AND approval_status = 'pending'";
        try (Connection conn = getConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, note);
            statement.setLong(2, id);
            statement.executeUpdate();
        }
    }

    public List<Map<String, Object>> listHistoryByGroup(String groupNumber, long excludeId) throws Exception {
        String sql = "SELECT id, old_group_name, new_group_name, proposer, approval_status, decision_note, " +
                "created_at, decided_at FROM qq_group_extension WHERE group_number = ? AND id <> ? " +
                "ORDER BY created_at DESC, id DESC LIMIT 20";
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        try (Connection conn = getConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, groupNumber);
            statement.setLong(2, excludeId);
            try (ResultSet rows = statement.executeQuery()) {
                while (rows.next()) items.add(historyRow(rows));
            }
        }
        return items;
    }

    public Map<String, Object> findByToken(String tokenHash) throws Exception {
        String sql = "SELECT id, group_number, uid, old_group_name, new_group_name, proposer, approval_status, " +
                "decision_note, expires_at, created_at, decided_at FROM qq_group_extension WHERE token_hash = ?";
        try (Connection conn = getConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, tokenHash);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) return null;
                Map<String, Object> item = new LinkedHashMap<String, Object>();
                item.put("id", rows.getLong("id"));
                item.put("group_number", rows.getString("group_number"));
                item.put("uid", rows.getString("uid"));
                item.put("group_name", rows.getString("old_group_name"));
                item.put("new_group_name", rows.getString("new_group_name"));
                item.put("proposer", rows.getString("proposer"));
                item.put("status", rows.getString("approval_status"));
                item.put("decision_note", rows.getString("decision_note"));
                Timestamp expiresAt = rows.getTimestamp("expires_at");
                Timestamp createdAt = rows.getTimestamp("created_at");
                Timestamp decidedAt = rows.getTimestamp("decided_at");
                item.put("expires_at", expiresAt == null ? null : expiresAt.toString());
                item.put("created_at", createdAt == null ? null : createdAt.toString());
                item.put("decided_at", decidedAt == null ? null : decidedAt.toString());
                item.put("expired", expiresAt != null && expiresAt.before(new Timestamp(System.currentTimeMillis())));
                return item;
            }
        }
    }

    private static Map<String, Object> historyRow(ResultSet rows) throws Exception {
        Map<String, Object> item = new LinkedHashMap<String, Object>();
        item.put("id", rows.getLong("id"));
        item.put("group_name", rows.getString("old_group_name"));
        item.put("new_group_name", rows.getString("new_group_name"));
        item.put("proposer", rows.getString("proposer"));
        item.put("status", rows.getString("approval_status"));
        item.put("decision_note", rows.getString("decision_note"));
        Timestamp createdAt = rows.getTimestamp("created_at");
        Timestamp decidedAt = rows.getTimestamp("decided_at");
        item.put("created_at", createdAt == null ? null : createdAt.toString());
        item.put("decided_at", decidedAt == null ? null : decidedAt.toString());
        return item;
    }

    public boolean claim(String tokenHash) throws Exception {
        String sql = "UPDATE qq_group_extension SET approval_status = 'processing', decided_at = NOW() " +
                "WHERE token_hash = ? AND approval_status = 'pending' AND expires_at > NOW()";
        try (Connection conn = getConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, tokenHash);
            return statement.executeUpdate() == 1;
        }
    }

    public void finish(long id, String status, String groupName, String note) throws Exception {
        String sql = "UPDATE qq_group_extension SET approval_status = ?, new_group_name = ?, decision_note = ?, " +
                "pending_group = CONCAT('#', id), decided_at = NOW() WHERE id = ? AND approval_status = 'processing'";
        try (Connection conn = getConnection(); PreparedStatement statement = conn.prepareStatement(sql)) {
            statement.setString(1, status);
            statement.setString(2, groupName == null ? "" : groupName);
            statement.setString(3, note);
            statement.setLong(4, id);
            if (statement.executeUpdate() != 1) throw new IllegalStateException("extension state changed");
        }
    }
}
