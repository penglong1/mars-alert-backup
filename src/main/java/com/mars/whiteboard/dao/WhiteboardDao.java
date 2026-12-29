package com.mars.whiteboard.dao;

import com.mars.util.C3p0Utils;
import com.mars.whiteboard.entity.WhiteboardItem;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

@Component
public class WhiteboardDao {
    private static final Logger logger = LoggerFactory.getLogger(WhiteboardDao.class);

    private static final String COLUMNS =
            "id, uid, category, content, item_status, created_at, updated_at, created_by, demand_side, scheduled_date";

    public List<WhiteboardItem> listByUid(String uid, String category) throws Exception {
        String sql = "SELECT " + COLUMNS + " FROM customer_whiteboard_items WHERE uid = ?";
        if (category != null) {
            sql += " AND category = ?";
        }
        sql += " ORDER BY created_at DESC, id DESC";

        Connection conn = null;
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            conn = C3p0Utils.getConnection();
            pst = conn.prepareStatement(sql);
            pst.setString(1, uid);
            if (category != null) {
                pst.setString(2, category);
            }
            rs = pst.executeQuery();
            List<WhiteboardItem> items = new ArrayList<WhiteboardItem>();
            while (rs.next()) {
                items.add(mapRow(rs));
            }
            return items;
        } finally {
            closeResultSet(rs);
            C3p0Utils.close(conn, pst);
        }
    }

    public long insert(String uid, String category, String content, String createdBy,
                       String demandSide, String scheduledDate) throws Exception {
        String sql = "INSERT INTO customer_whiteboard_items " +
                "(uid, category, content, item_status, created_by, demand_side, scheduled_date) " +
                "VALUES (?, ?, ?, 'processing', ?, ?, ?)";
        Connection conn = null;
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            conn = C3p0Utils.getConnection();
            pst = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            pst.setString(1, uid);
            pst.setString(2, category);
            if (content == null || content.length() == 0) {
                pst.setNull(3, Types.VARCHAR);
            } else {
                pst.setString(3, content);
            }
            pst.setString(4, createdBy);
            setNullableString(pst, 5, demandSide);
            setNullableString(pst, 6, scheduledDate);
            pst.executeUpdate();
            rs = pst.getGeneratedKeys();
            if (!rs.next()) {
                throw new IllegalStateException("whiteboard id missing");
            }
            return rs.getLong(1);
        } finally {
            closeResultSet(rs);
            C3p0Utils.close(conn, pst);
        }
    }

    public int updateStatus(long id, String status) throws Exception {
        String sql = "UPDATE customer_whiteboard_items SET item_status = ? WHERE id = ?";
        Connection conn = null;
        PreparedStatement pst = null;
        try {
            conn = C3p0Utils.getConnection();
            pst = conn.prepareStatement(sql);
            pst.setString(1, status);
            pst.setLong(2, id);
            return pst.executeUpdate();
        } finally {
            C3p0Utils.close(conn, pst);
        }
    }

    /**
     * 更新正文。category 为 null 时不改类别。content 为空则写成 NULL。
     * updated_at 由表上的 ON UPDATE CURRENT_TIMESTAMP 维护。
     */
    public int updateContent(long id, String content, String category, String createdBy,
                             String demandSide, String scheduledDate) throws Exception {
        boolean changeCategory = category != null;
        String sql = changeCategory
                ? "UPDATE customer_whiteboard_items SET content = ?, category = ?, created_by = ?, demand_side = ?, scheduled_date = ? WHERE id = ?"
                : "UPDATE customer_whiteboard_items SET content = ?, created_by = ?, demand_side = ?, scheduled_date = ? WHERE id = ?";
        Connection conn = null;
        PreparedStatement pst = null;
        try {
            conn = C3p0Utils.getConnection();
            pst = conn.prepareStatement(sql);
            if (content == null || content.length() == 0) {
                pst.setNull(1, Types.VARCHAR);
            } else {
                pst.setString(1, content);
            }
            if (changeCategory) {
                pst.setString(2, category);
                pst.setString(3, createdBy);
                setNullableString(pst, 4, demandSide);
                setNullableString(pst, 5, scheduledDate);
                pst.setLong(6, id);
            } else {
                pst.setString(2, createdBy);
                setNullableString(pst, 3, demandSide);
                setNullableString(pst, 4, scheduledDate);
                pst.setLong(5, id);
            }
            return pst.executeUpdate();
        } finally {
            C3p0Utils.close(conn, pst);
        }
    }

    public int deleteById(long id) throws Exception {
        String sql = "DELETE FROM customer_whiteboard_items WHERE id = ?";
        Connection conn = null;
        PreparedStatement pst = null;
        try {
            conn = C3p0Utils.getConnection();
            pst = conn.prepareStatement(sql);
            pst.setLong(1, id);
            return pst.executeUpdate();
        } finally {
            C3p0Utils.close(conn, pst);
        }
    }

    public WhiteboardItem findById(long id) throws Exception {
        String sql = "SELECT " + COLUMNS + " FROM customer_whiteboard_items WHERE id = ?";
        Connection conn = null;
        PreparedStatement pst = null;
        ResultSet rs = null;
        try {
            conn = C3p0Utils.getConnection();
            pst = conn.prepareStatement(sql);
            pst.setLong(1, id);
            rs = pst.executeQuery();
            if (!rs.next()) {
                return null;
            }
            return mapRow(rs);
        } finally {
            closeResultSet(rs);
            C3p0Utils.close(conn, pst);
        }
    }

    private static WhiteboardItem mapRow(ResultSet rs) throws SQLException {
        WhiteboardItem item = new WhiteboardItem();
        item.setId(rs.getLong("id"));
        item.setUid(rs.getString("uid"));
        item.setCategory(rs.getString("category"));
        item.setContent(rs.getString("content"));
        item.setStatus(rs.getString("item_status"));
        item.setCreatedAt(rs.getString("created_at"));
        item.setUpdatedAt(rs.getString("updated_at"));
        item.setCreatedBy(rs.getString("created_by"));
        item.setDemandSide(rs.getString("demand_side"));
        item.setScheduledDate(rs.getString("scheduled_date"));
        return item;
    }

    private static void setNullableString(PreparedStatement statement, int index, String value) throws SQLException {
        if (value == null || value.length() == 0) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value);
        }
    }

    private static void closeResultSet(ResultSet rs) {
        if (rs == null) {
            return;
        }
        try {
            rs.close();
        } catch (SQLException e) {
            logger.error("close whiteboard result set failed", e);
        }
    }
}
