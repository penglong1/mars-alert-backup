package com.mars.duty.dao;

import com.mars.util.BaseDao;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.text.SimpleDateFormat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.List;

@Repository
public class DutyDao extends BaseDao {
    private static final Logger logger = LoggerFactory.getLogger(DutyDao.class);
    public JSONArray queryJson(String sql, Object[] params) throws Exception {
        long start = System.currentTimeMillis();
        logger.info("duty dao query start, sql={}, paramCount={}", sql, params == null ? 0 : params.length);
        JSONArray result = new JSONArray();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            rs = query(sql, params, conn, pstmt);
            ResultSetMetaData meta = rs.getMetaData();
            while (rs.next()) {
                JSONObject row = new JSONObject();
                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    row.put(meta.getColumnLabel(i), jsonValue(rs, meta, i));
                }
                result.add(row);
            }
            logger.info("duty dao query success, rows={}, costMs={}", result.size(), System.currentTimeMillis() - start);
            return result;
        } finally {
            close(rs, pstmt, conn);
        }
    }

    public int execute(String sql, Object[] params) throws Exception {
        logger.info("duty dao execute, sql={}, paramCount={}", sql, params == null ? 0 : params.length);
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            pstmt = conn.prepareStatement(sql);
            bind(pstmt, params);
            int affectedRows = pstmt.executeUpdate();
            logger.info("duty dao execute success, affectedRows={}", affectedRows);
            return affectedRows;
        } finally {
            close(null, pstmt, conn);
        }
    }

    public long insert(String sql, Object[] params) throws Exception {
        logger.info("duty dao insert, sql={}, paramCount={}", sql, params == null ? 0 : params.length);
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet keys = null;
        try {
            conn = getConnection();
            pstmt = conn.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS);
            bind(pstmt, params);
            pstmt.executeUpdate();
            keys = pstmt.getGeneratedKeys();
            long id = keys.next() ? keys.getLong(1) : 0;
            logger.info("duty dao insert success, generatedId={}", id);
            return id;
        } finally {
            close(keys, pstmt, conn);
        }
    }

    private Object jsonValue(ResultSet rs, ResultSetMetaData meta, int index) throws Exception {
        int type = meta.getColumnType(index);
        if (type == java.sql.Types.DATE) {
            String value = rs.getString(index);
            return value == null ? "" : value;
        }
        Object value = rs.getObject(index);
        if (value == null) return "";
        if (value instanceof java.sql.Timestamp) {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
            format.setTimeZone(java.util.TimeZone.getTimeZone("Asia/Shanghai"));
            return format.format(value);
        }
        if (value instanceof java.sql.Time) return new SimpleDateFormat("HH:mm:ss").format(value);
        return value;
    }

    private void bind(PreparedStatement pstmt, Object[] params) throws Exception {
        if (params == null) return;
        for (int i = 0; i < params.length; i++) pstmt.setObject(i + 1, params[i]);
    }

    private void close(ResultSet rs, PreparedStatement pstmt, Connection conn) throws Exception {
        if (rs != null) rs.close();
        if (pstmt != null) pstmt.close();
        if (conn != null) conn.close();
    }
}
