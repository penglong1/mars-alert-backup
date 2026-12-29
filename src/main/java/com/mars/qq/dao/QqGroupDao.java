package com.mars.qq.dao;

import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class QqGroupDao extends BaseDao {

    /**
     * 查询指定天数前创建的建群申请（已开通的），返回 uid 列表及 proposals 信息
     */
    public List<Map<String, Object>> getActivatedProposalsFromDaysAgo(int days) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();

        try {
            // 计算目标日期（当天00:00:00 ~ 23:59:59）
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.DAY_OF_YEAR, -days);
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd");
            String dateStr = sdf.format(cal.getTime());
            String startTime = dateStr + " 00:00:00";
            String endTime   = dateStr + " 23:59:59";

            conn = getConnection();
            String sql = "SELECT id, uid, company, group_name, proposer, created_at " +
                         "FROM qq_group_proposal " +
                         "WHERE created_at >= ? AND created_at <= ? " +
                         "AND uid IS NOT NULL AND uid != '' " +
                         "ORDER BY created_at DESC";
            Object[] params = {startTime, endTime};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                item.put("proposal_id", rs.getInt("id"));
                item.put("uid", rs.getString("uid"));
                item.put("company", rs.getString("company"));
                item.put("proposal_group_name", rs.getString("group_name"));
                item.put("proposer", rs.getString("proposer"));
                item.put("created_at", rs.getString("created_at"));
                result.add(item);
            }
            return result;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    /**
     * 根据 uid 列表查询 qq_groups 中的群信息
     */
    public List<Map<String, Object>> getGroupsByUids(List<String> uids) throws Exception {
        List<Map<String, Object>> groups = new ArrayList<Map<String, Object>>();
        if (uids == null || uids.isEmpty()) {
            return groups;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            conn = getMarsConnection();
            // 构建 IN 子句占位符
            StringBuilder sqlBuilder = new StringBuilder(
                "SELECT uid, qq AS group_number, name AS group_name FROM qq_groups " +
                "WHERE uid IN (");
            for (int i = 0; i < uids.size(); i++) {
                sqlBuilder.append(i == 0 ? "?" : ",?");
            }
            sqlBuilder.append(") AND qq IS NOT NULL AND qq <> '' ORDER BY uid, name");

            pstmt = conn.prepareStatement(sqlBuilder.toString());
            for (int i = 0; i < uids.size(); i++) {
                pstmt.setString(i + 1, uids.get(i));
            }
            rs = pstmt.executeQuery();

            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                item.put("uid", rs.getString("uid"));
                item.put("group_number", rs.getString("group_number"));
                item.put("group_name", rs.getString("group_name"));
                groups.add(item);
            }
            return groups;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    /**
     * 按 uid 查询非内部群：群名不含「内」，排除微信 @chatroom。
     */
    public List<Map<String, Object>> getExternalGroupsByUid(String uid) throws Exception {
        List<Map<String, Object>> groups = new ArrayList<Map<String, Object>>();
        if (uid == null || uid.trim().isEmpty()) {
            return groups;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            String sql = "SELECT uid, qq AS group_number, name AS group_name FROM qq_groups "
                    + "WHERE uid = ? AND qq IS NOT NULL AND TRIM(qq) <> '' "
                    + "AND qq NOT LIKE '%@chatroom%' "
                    + "AND IFNULL(name, '') NOT LIKE '%内%' "
                    + "ORDER BY name";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, uid.trim());
            rs = pstmt.executeQuery();
            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                item.put("uid", rs.getString("uid"));
                item.put("group_number", rs.getString("group_number"));
                item.put("group_name", rs.getString("group_name"));
                groups.add(item);
            }
            return groups;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    /**
     * 获取所有群列表（用于通知选择器）
     */
    public List<Map<String, Object>> getAllGroups() throws Exception {
        List<Map<String, Object>> groups = new ArrayList<Map<String, Object>>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            String sql = "SELECT DISTINCT qq, name FROM qq_groups WHERE qq IS NOT NULL AND qq != '' AND TRIM(qq) != '' ORDER BY name";
            pstmt = conn.prepareStatement(sql);
            rs = pstmt.executeQuery();
            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                item.put("qq", rs.getString("qq"));
                item.put("name", rs.getString("name"));
                groups.add(item);
            }
            return groups;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    /**
     * 根据 QQ 号列表批量查询群名
     */
    public Map<String, String> getGroupNamesByQqs(List<String> qqs) throws Exception {
        Map<String, String> nameMap = new HashMap<String, String>();
        if (qqs == null || qqs.isEmpty()) {
            return nameMap;
        }
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            StringBuilder sqlBuilder = new StringBuilder(
                "SELECT DISTINCT qq, name FROM qq_groups WHERE qq IN (");
            for (int i = 0; i < qqs.size(); i++) {
                sqlBuilder.append(i == 0 ? "?" : ",?");
            }
            sqlBuilder.append(") AND qq IS NOT NULL AND qq <> ''");
            pstmt = conn.prepareStatement(sqlBuilder.toString());
            for (int i = 0; i < qqs.size(); i++) {
                pstmt.setString(i + 1, qqs.get(i));
            }
            rs = pstmt.executeQuery();
            while (rs.next()) {
                nameMap.put(rs.getString("qq"), rs.getString("name"));
            }
            return nameMap;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    /**
     * 按关键词搜索群（qq号或群名模糊匹配）
     */
    public List<Map<String, Object>> searchGroups(String keyword) throws Exception {
        List<Map<String, Object>> groups = new ArrayList<Map<String, Object>>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            String sql = "SELECT DISTINCT qq, name FROM qq_groups WHERE qq IS NOT NULL AND qq != '' AND TRIM(qq) != '' AND (qq LIKE ? OR name LIKE ?) ORDER BY name LIMIT 20";
            String like = "%" + keyword + "%";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, like);
            pstmt.setString(2, like);
            rs = pstmt.executeQuery();
            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                item.put("qq", rs.getString("qq"));
                item.put("name", rs.getString("name"));
                groups.add(item);
            }
            return groups;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    /**
     * 按群名关键词搜索全部相关群（无条数上限），同时兼容群号模糊匹配。
     */
    public List<Map<String, Object>> searchGroupsByName(String keyword) throws Exception {
        List<Map<String, Object>> groups = new ArrayList<Map<String, Object>>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            String sql = "SELECT qq, MAX(name) AS name, MAX(uid) AS uid, MAX(created_at) AS created_at "
                    + "FROM qq_groups "
                    + "WHERE qq IS NOT NULL AND qq != '' AND TRIM(qq) != '' "
                    + "AND (IFNULL(name, '') LIKE ? OR qq LIKE ?) "
                    + "GROUP BY qq ORDER BY name";
            String like = "%" + keyword + "%";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, like);
            pstmt.setString(2, like);
            rs = pstmt.executeQuery();
            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                String qq = rs.getString("qq");
                String name = rs.getString("name");
                java.sql.Timestamp createdAt = rs.getTimestamp("created_at");
                item.put("qq", qq);
                item.put("name", name == null ? "" : name);
                item.put("uid", rs.getString("uid") == null ? "" : rs.getString("uid"));
                item.put("group_number", qq);
                item.put("group_name", name == null ? "" : name);
                item.put("created_at", createdAt == null ? "" : createdAt.toString());
                groups.add(item);
            }
            return groups;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }
}