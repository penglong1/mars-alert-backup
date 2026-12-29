package com.mars.qq.dao;

import com.mars.qq.entity.HandoverEmployee;
import com.mars.qq.entity.HandoverGroup;
import com.mars.qq.entity.HandoverManagerRow;
import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

@Component
// 本 DAO 只访问 mars 库中的 developer_managers、qq_groups、users。
// 不放进 TicketDao，是为了避免继续扩大 TicketDao 的职责和风险面。
public class HandoverDao extends BaseDao {
    public static final String LEVEL_MAIN = "1";
    public static final String LEVEL_BACKUP = "2";

    // 这里按 username 精确匹配离职员工，避免按 fullname 模糊匹配导致误交接。
    public List<HandoverManagerRow> getManagerRowsByUsername(String username) throws Exception {
        List<HandoverManagerRow> rows = new ArrayList<HandoverManagerRow>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            conn = getMarsConnection();
            String sql = "select uid, username, level from developer_managers " +
                    "where username = ? and uid is not null and uid <> ''";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, username);
            rs = pstmt.executeQuery();

            while (rs.next()) {
                HandoverManagerRow row = new HandoverManagerRow();
                row.setUid(rs.getString("uid"));
                row.setUsername(rs.getString("username"));
                row.setLevel(rs.getString("level"));
                rows.add(row);
            }
            return rows;
        } finally {
            if (rs != null) {
                rs.close();
            }
            if (pstmt != null) {
                pstmt.close();
            }
            if (conn != null) {
                conn.close();
            }
        }
    }

    // IN 条件只拼接占位符，不拼接用户输入值，避免 SQL 注入。
    public List<HandoverManagerRow> getManagerRowsByUids(List<String> uids) throws Exception {
        List<HandoverManagerRow> rows = new ArrayList<HandoverManagerRow>();
        if (uids == null || uids.size() == 0) {
            return rows;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            conn = getMarsConnection();
            String sql = "select uid, username, level from developer_managers " +
                    "where uid in (" + buildPlaceholders(uids.size()) + ") " +
                    "order by uid, level";
            pstmt = conn.prepareStatement(sql);
            for (int i = 0; i < uids.size(); i++) {
                pstmt.setString(i + 1, uids.get(i));
            }
            rs = pstmt.executeQuery();

            while (rs.next()) {
                HandoverManagerRow row = new HandoverManagerRow();
                row.setUid(rs.getString("uid"));
                row.setUsername(rs.getString("username"));
                row.setLevel(rs.getString("level"));
                rows.add(row);
            }
            return rows;
        } finally {
            if (rs != null) {
                rs.close();
            }
            if (pstmt != null) {
                pstmt.close();
            }
            if (conn != null) {
                conn.close();
            }
        }
    }

    // callInviteUserToGroupApi 的 groupid 示例是 R:+群号，因此这里读取 qq_groups.qq 即可。
    // 字段名不要写成 group_id；请求体里必须使用接口要求的 groupid。
    public List<HandoverGroup> getGroupsByUids(List<String> uids) throws Exception {
        List<HandoverGroup> groups = new ArrayList<HandoverGroup>();
        if (uids == null || uids.size() == 0) {
            return groups;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            conn = getMarsConnection();
            // 企业微信群号通常带 R: 前缀；库里偶发没前缀，拉人时由 hook 再补。
            // 这里只排除微信 @chatroom，避免查不到群导致整批不调 addMembers。
            String sql = "select uid, qq, name from qq_groups " +
                    "where uid in (" + buildPlaceholders(uids.size()) + ") " +
                    "and qq is not null and qq <> '' " +
                    "and qq not like '%@chatroom%' " +
                    "order by uid, name";
            pstmt = conn.prepareStatement(sql);
            for (int i = 0; i < uids.size(); i++) {
                pstmt.setString(i + 1, uids.get(i));
            }
            rs = pstmt.executeQuery();

            while (rs.next()) {
                HandoverGroup group = new HandoverGroup();
                group.setUid(rs.getString("uid"));
                group.setGroupNumber(rs.getString("qq"));
                group.setGroupName(rs.getString("name"));
                groups.add(group);
            }
            return groups;
        } finally {
            if (rs != null) {
                rs.close();
            }
            if (pstmt != null) {
                pstmt.close();
            }
            if (conn != null) {
                conn.close();
            }
        }
    }

    // 按群号或群名模糊查询群组（支持 LIKE %keyword%）
    // 用于群组分配页面的搜索功能
    public List<HandoverGroup> getGroupsByKeyword(String keyword) throws Exception {
        List<HandoverGroup> groups = new ArrayList<HandoverGroup>();
        if (keyword == null || keyword.trim().length() == 0) {
            return groups;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            conn = getMarsConnection();
            String sql = "select uid, qq, name from qq_groups " +
                    "where (qq like ? or name like ?) " +
                    "and qq is not null and qq <> '' " +
                    "and qq not like '%@chatroom' " +
                    "order by uid, name";
            pstmt = conn.prepareStatement(sql);
            String pattern = "%" + keyword.trim() + "%";
            pstmt.setString(1, pattern);
            pstmt.setString(2, pattern);
            rs = pstmt.executeQuery();

            while (rs.next()) {
                HandoverGroup group = new HandoverGroup();
                group.setUid(rs.getString("uid"));
                group.setGroupNumber(rs.getString("qq"));
                group.setGroupName(rs.getString("name"));
                groups.add(group);
            }
            return groups;
        } finally {
            if (rs != null) {
                rs.close();
            }
            if (pstmt != null) {
                pstmt.close();
            }
            if (conn != null) {
                conn.close();
            }
        }
    }

    // 不复用 QqDao#getEmp：该方法没有邀请接口需要的 userids 来源字段，且当前 SQL 是字符串拼接。
    // 当前默认把 users.qqs 映射为 inviteUserid；如果生产验证不匹配，需要替换成正确字段或映射表。
    public HandoverEmployee getEmployeeByUsername(String username) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            conn = getMarsConnection();
            String sql = "select username, fullname, department, division, phone, qqs " +
                    "from users where username = ?";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, username);
            rs = pstmt.executeQuery();

            if (rs.next()) {
                HandoverEmployee employee = new HandoverEmployee();
                employee.setUsername(rs.getString("username"));
                employee.setFullname(rs.getString("fullname"));
                employee.setDepartment(rs.getString("department"));
                employee.setDivision(rs.getString("division"));
                employee.setPhone(rs.getString("phone"));
                employee.setInviteUserid(rs.getString("qqs"));
                return employee;
            }
            return null;
        } finally {
            if (rs != null) {
                rs.close();
            }
            if (pstmt != null) {
                pstmt.close();
            }
            if (conn != null) {
                conn.close();
            }
        }
    }

    // 只替换离职员工所在的那一侧主备，不覆盖未受离职员工影响的负责人。
    // 这样可以降低批量交接时误改无关主备的风险。
    public int replaceLeavingManagerRows(List<HandoverManagerRow> rows,
                                         String leavingUsername,
                                         String newMainTam,
                                         String newBackupTam) throws Exception {
        if (rows == null || rows.size() == 0) {
            return 0;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        int updatedRows = 0;

        try {
            conn = getMarsConnection();
            conn.setAutoCommit(false);

            String sql = "update developer_managers set username = ?, updated_at = NOW() " +
                    "where uid = ? and username = ? and level = ?";
            pstmt = conn.prepareStatement(sql);

            for (int i = 0; i < rows.size(); i++) {
                HandoverManagerRow row = rows.get(i);
                String targetUsername = getTargetTamByLevel(row.getLevel(), newMainTam, newBackupTam);
                if (targetUsername == null || targetUsername.trim().length() == 0) {
                    continue;
                }

                pstmt.setString(1, targetUsername);
                pstmt.setString(2, row.getUid());
                pstmt.setString(3, leavingUsername);
                pstmt.setString(4, row.getLevel());
                updatedRows += pstmt.executeUpdate();
            }

            conn.commit();
            return updatedRows;
        } catch (Exception e) {
            if (conn != null) {
                conn.rollback();
            }
            throw e;
        } finally {
            if (pstmt != null) {
                pstmt.close();
            }
            if (conn != null) {
                conn.close();
            }
        }
    }

    // 单行更新：将指定 uid 的指定 level 的负责人从 oldUsername 改为 newUsername。
    // 用于前端逐行编辑场景，不依赖"离职员工"概念，直接按 uid+level 定位。
    // 当 oldUsername 为空时，说明该 uid+level 原来没有记录，执行 INSERT；否则执行 UPDATE。
    public int updateManagerRow(String uid, String level, String oldUsername, String newUsername) throws Exception {
        if (uid == null || uid.trim().length() == 0) {
            return 0;
        }
        if (level == null || (!LEVEL_MAIN.equals(level) && !LEVEL_BACKUP.equals(level))) {
            return 0;
        }
        if (newUsername == null || newUsername.trim().length() == 0) {
            return 0;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            conn = getMarsConnection();

            boolean oldIsEmpty = (oldUsername == null || oldUsername.trim().length() == 0);

            // 防重保护：检查该 uid 下 newUsername 是否已存在（无论 level）。
            // 如果已存在，说明此人已经是该 uid 的负责人，直接跳过，避免唯一索引冲突。
            String checkSql = "select count(*) from developer_managers where uid = ? and username = ?";
            pstmt = conn.prepareStatement(checkSql);
            pstmt.setString(1, uid);
            pstmt.setString(2, newUsername.trim());
            rs = pstmt.executeQuery();
            if (rs.next() && rs.getInt(1) > 0) {
                rs.close();
                pstmt.close();
                return 1; // 已存在，视为成功
            }
            rs.close();
            pstmt.close();

            if (oldIsEmpty) {
                // 原来没有记录，INSERT 一条新的
                String sql = "insert into developer_managers (uid, username, level, created_at, updated_at) " +
                        "values (?, ?, ?, NOW(), NOW())";
                pstmt = conn.prepareStatement(sql);
                pstmt.setString(1, uid);
                pstmt.setString(2, newUsername.trim());
                pstmt.setString(3, level);
            } else {
                // 原来有记录，UPDATE
                String sql = "update developer_managers set username = ?, updated_at = NOW() " +
                        "where uid = ? and level = ? and username = ?";
                pstmt = conn.prepareStatement(sql);
                pstmt.setString(1, newUsername.trim());
                pstmt.setString(2, uid);
                pstmt.setString(3, level);
                pstmt.setString(4, oldUsername);
            }
            return pstmt.executeUpdate();
        } finally {
            if (rs != null) {
                rs.close();
            }
            if (pstmt != null) {
                pstmt.close();
            }
            if (conn != null) {
                conn.close();
            }
        }
    }

    private String getTargetTamByLevel(String level, String newMainTam, String newBackupTam) {
        if (LEVEL_MAIN.equals(level)) {
            return newMainTam;
        }
        if (LEVEL_BACKUP.equals(level)) {
            return newBackupTam;
        }
        return null;
    }

    private String buildPlaceholders(int size) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < size; i++) {
            if (i > 0) {
                builder.append(",");
            }
            builder.append("?");
        }
        return builder.toString();
    }
}