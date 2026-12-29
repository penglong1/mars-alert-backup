package com.mars.qq.dao;

import com.mars.alarm.entity.Alarm;
import com.mars.qq.entity.ActiveLowRankGroup;
import com.mars.qq.entity.Emp;
import com.mars.qq.entity.MonthlyRankSnapshot;
import com.mars.qq.entity.QqGroupProposal;
import com.mars.ticket.controller.TicketController;
import com.mars.ticket.dao.TicketDao;
import com.mars.ticket.entity.Tam;
import com.mars.util.BaseDao;
import com.mars.util.MarsUtil;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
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
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;


@Component
public class QqDao extends BaseDao {

    @Autowired
    private TicketDao ticketDao;

    public Emp getEmp(String userid)throws Exception{
        List<Emp> emps = new ArrayList<Emp>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        Emp emp = new Emp();
        try {
            conn = getMarsConnection();
            String sql = "SELECT division,fullname,department from users where username='"+userid+"'";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                emp.setName(rs.getString("fullname"));
                emp.setDeptName(rs.getString("department"));
                emp.setDivision(rs.getString("division"));
            }
            return emp;
        } catch (Exception e) {
            throw e;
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

    public int insertProposal(QqGroupProposal proposal) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            String now = LocalDateTime.now(ZoneId.of("+8")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            String sql = "INSERT INTO qq_group_proposal (uid, company, group_name, proposer, support_category, services, remark, need_internal_group, need_internal_alarm_group, created_at) VALUES (?,?,?,?,?,?,?,?,?,?)";
            Object[] params = {
                proposal.getUid(),
                proposal.getCompany(),
                proposal.getGroupName(),
                proposal.getProposer(),
                proposal.getSupportCategory(),
                proposal.getServices(),
                proposal.getRemark(),
                proposal.getNeedInternalGroup(),
                proposal.getNeedInternalAlarmGroup(),
                now
            };
            int id = insert(sql, params, conn, pstmt, rs);
            conn.commit();
            return id;
        } catch (Exception e) {
            if (conn != null) {
                try { conn.rollback(); } catch (Exception ignored) {}
            }
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public void updateProposalSmbTaskId(int proposalId, int taskId) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "UPDATE qq_group_proposal SET smb_taskid = ? WHERE id = ?";
            pstmt = conn.prepareStatement(sql);
            pstmt.setInt(1, taskId);
            pstmt.setInt(2, proposalId);
            pstmt.executeUpdate();
        } finally {
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        }
    }
    public Map<String, Object> listProposals(int page, int limit, String proposer) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<QqGroupProposal> list = new ArrayList<>();
        int total = 0;
        try {
            conn = getConnection();
            int offset = (page - 1) * limit;

            String countSql = "SELECT COUNT(*) total FROM qq_group_proposal";
            Object[] countParams = new Object[]{};
            if (proposer != null && !proposer.isEmpty()) {
                countSql += " WHERE proposer=?";
                countParams = new Object[]{proposer};
            }
            rs = query(countSql, countParams, conn, pstmt);
            if (rs.next()) {
                total = rs.getInt("total");
            }


            String sql = "SELECT id, uid, company, group_name, proposer, support_category, services, remark, need_internal_group, need_internal_alarm_group, created_at FROM qq_group_proposal";
            Object[] params;
            if (proposer != null && !proposer.isEmpty()) {
                sql += " WHERE proposer=? ORDER BY created_at DESC LIMIT ?,?";
                params = new Object[]{proposer, offset, limit};
            } else {
                sql += " ORDER BY created_at DESC LIMIT ?,?";
                params = new Object[]{offset, limit};
            }
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                QqGroupProposal p = new QqGroupProposal();
                p.setId(rs.getInt("id"));
                p.setUid(rs.getString("uid"));
                p.setCompany(rs.getString("company"));
                p.setGroupName(rs.getString("group_name"));
                p.setProposer(rs.getString("proposer"));
                p.setSupportCategory(rs.getString("support_category"));
                p.setServices(rs.getString("services"));
                p.setRemark(rs.getString("remark"));
                p.setNeedInternalGroup(rs.getInt("need_internal_group"));
                p.setNeedInternalAlarmGroup(rs.getInt("need_internal_alarm_group"));
                p.setCreatedAt(rs.getString("created_at"));

                list.add(p);
            }

            Map<String, Object> result = new HashMap<>();
            result.put("items", list);
            result.put("total", total);
            result.put("page", page);
            result.put("limit", limit);
            return result;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public Map<String, Object> listGroupsByProposer(int page, int limit, String proposer) throws Exception {
        return listGroupsByProposer(page, limit, proposer, null);
    }

    public Map<String, Object> listGroupsByProposer(int page, int limit, String proposer, String keyword) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            conn = getMarsConnection();
            int offset = (page - 1) * limit;
            String filter = "WHERE u.username = ? AND g.qq IS NOT NULL AND g.uid IS NOT NULL AND g.uid != 0";
            List<Object> countParams = new ArrayList<Object>();
            countParams.add(proposer);
            String like = keyword == null ? "" : keyword.trim();
            if (!like.isEmpty()) {
                filter += " AND (CAST(g.uid AS CHAR) LIKE ? OR IFNULL(g.name, '') LIKE ?)";
                countParams.add("%" + like + "%");
                countParams.add("%" + like + "%");
            }
            String countSql = "SELECT COUNT(DISTINCT g.id) AS total FROM qq_groups g " +
                    "INNER JOIN developers d ON d.uid = g.uid " +
                    "INNER JOIN users u ON u.sf_sales_id = d.sf_sales_id " + filter;
            rs = query(countSql, countParams.toArray(), conn, pstmt);
            int total = 0;
            if (rs.next()) {
                total = rs.getInt("total");
            }
            if (rs != null) { rs.close(); rs = null; }

            List<Object> queryParams = new ArrayList<Object>(countParams);
            queryParams.add(offset);
            queryParams.add(limit);
            String sql = "SELECT g.uid, g.qq AS group_number, g.name AS group_name, g.created_at, " +
                    "MAX(dm1.username) AS tam1, MAX(dm2.username) AS tam2 " +
                    "FROM qq_groups g " +
                    "INNER JOIN developers d ON d.uid = g.uid " +
                    "INNER JOIN users u ON u.sf_sales_id = d.sf_sales_id " +
                    "LEFT JOIN developer_managers dm1 ON dm1.uid = g.uid AND dm1.level = 1 " +
                    "LEFT JOIN developer_managers dm2 ON dm2.uid = g.uid AND dm2.level = 2 " +
                    filter + " GROUP BY g.id, g.uid, g.qq, g.name, g.created_at " +
                    "ORDER BY g.created_at DESC, g.id DESC LIMIT ?,?";
            rs = query(sql, queryParams.toArray(), conn, pstmt);
            while (rs.next()) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("uid", rs.getString("uid"));
                item.put("group_number", rs.getString("group_number"));
                item.put("group_name", rs.getString("group_name"));
                java.sql.Timestamp createdAt = rs.getTimestamp("created_at");
                item.put("created_at", createdAt == null ? null : createdAt.toString());
                item.put("tam1", rs.getString("tam1"));
                item.put("tam2", rs.getString("tam2"));
                list.add(item);
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("items", list);
            result.put("total", total);
            result.put("current_page", page);
            result.put("limit", limit);
            return result;
        } finally {
            if (rs != null) rs.close();
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        }
    }

    public Map<String, Object> getActiveCustomerCount(long startTs, long endTs, String tamUsername) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        Map<String, Object> result = new HashMap<>();
        // uid -> list of group names
        Map<String, List<String>> customerGroups = new LinkedHashMap<>();
        try {
            conn = getMarsConnection();
            String sql;
            Object[] params;
            if (tamUsername != null && !tamUsername.isEmpty()) {
                sql = "SELECT g.uid, g.name AS group_name " +
                      "FROM qq_messages m " +
                      "INNER JOIN qq_groups g ON m.group_number = g.qq " +
                      "INNER JOIN developer_managers d ON g.uid = d.uid " +
                      "WHERE d.username = ? " +
                      "AND g.name NOT LIKE '%内%' " +
                      "AND CHAR_LENGTH(g.uid) = 10 " +
                      "AND m.send_time >= FROM_UNIXTIME(?) " +
                      "AND m.send_time <= FROM_UNIXTIME(?) " +
                      "ORDER BY g.uid";
                params = new Object[]{tamUsername, startTs, endTs};
            } else {
                sql = "SELECT g.uid, g.name AS group_name " +
                      "FROM qq_messages m " +
                      "INNER JOIN qq_groups g ON m.group_number = g.qq " +
                      "WHERE g.uid IS NOT NULL AND g.uid != '' " +
                      "AND g.name NOT LIKE '%内%' " +
                      "AND CHAR_LENGTH(g.uid) = 10 " +
                      "AND m.send_time >= FROM_UNIXTIME(?) " +
                      "AND m.send_time <= FROM_UNIXTIME(?) " +
                      "ORDER BY g.uid";
                params = new Object[]{startTs, endTs};
            }
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                String uid = rs.getString("uid");
                String groupName = rs.getString("group_name");
                if (!customerGroups.containsKey(uid)) {
                    customerGroups.put(uid, new ArrayList<String>());
                }
                // 同一 uid 的去重群名
                List<String> groups = customerGroups.get(uid);
                if (!groups.contains(groupName)) {
                    groups.add(groupName);
                }
            }

            // 组装返回结果
            List<Map<String, Object>> customerList = new ArrayList<>();
            for (Map.Entry<String, List<String>> entry : customerGroups.entrySet()) {
                Map<String, Object> item = new HashMap<>();
                item.put("uid", entry.getKey());
                item.put("group_names", entry.getValue());
                customerList.add(item);
            }
            result.put("active_customer_count", customerList.size());
            result.put("customers", customerList);
            return result;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public Map<String, Object> getActiveGroupAndMessageCount(long startTs, long endTs, String tamUsername) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        Map<String, Object> result = new HashMap<>();
        List<Map<String, Object>> groupList = new ArrayList<>();
        int totalMsgCount = 0;
        try {
            conn = getMarsConnection();
            String sql;
            Object[] params;
            if (tamUsername != null && !tamUsername.isEmpty()) {
                sql = "SELECT g.name AS group_name, g.qq AS group_number, COUNT(m.id) AS message_count " +
                      "FROM qq_messages m " +
                      "INNER JOIN qq_groups g ON m.group_number = g.qq " +
                      "INNER JOIN developer_managers d ON g.uid = d.uid " +
                      "WHERE d.username = ? " +
                      "AND g.name NOT LIKE '%内%' " +
                      "AND CHAR_LENGTH(g.uid) = 10 " +
                      "AND m.send_time >= FROM_UNIXTIME(?) " +
                      "AND m.send_time <= FROM_UNIXTIME(?) " +
                      "GROUP BY g.qq, g.name ORDER BY message_count DESC";
                params = new Object[]{tamUsername, startTs, endTs};
            } else {
                sql = "SELECT g.name AS group_name, g.qq AS group_number, COUNT(m.id) AS message_count " +
                      "FROM qq_messages m " +
                      "INNER JOIN qq_groups g ON m.group_number = g.qq " +
                      "WHERE g.uid IS NOT NULL AND g.uid != '' " +
                      "AND g.name NOT LIKE '%内%' " +
                      "AND CHAR_LENGTH(g.uid) = 10 " +
                      "AND m.send_time >= FROM_UNIXTIME(?) " +
                      "AND m.send_time <= FROM_UNIXTIME(?) " +
                      "GROUP BY g.qq, g.name ORDER BY message_count DESC";
                params = new Object[]{startTs, endTs};
            }
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                Map<String, Object> groupInfo = new HashMap<>();
                groupInfo.put("group_number", rs.getString("group_number"));
                groupInfo.put("group_name", rs.getString("group_name"));
                int msgCount = rs.getInt("message_count");
                groupInfo.put("message_count", msgCount);
                groupList.add(groupInfo);
                totalMsgCount += msgCount;
            }
            result.put("active_group_count", groupList.size());
            result.put("total_message_count", totalMsgCount);
            result.put("groups", groupList);
            return result;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public List<ActiveLowRankGroup> getActiveCustomerGroupsForInvite(long startTs,
                                                                     long endTs,
                                                                     int limit) throws Exception {
        List<ActiveLowRankGroup> groups = new ArrayList<ActiveLowRankGroup>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            String sql = "SELECT g.uid, g.qq AS group_number, g.name AS group_name, " +
                    "COUNT(m.id) AS message_count, " +
                    "COUNT(DISTINCT m.sender_number) AS active_sender_count, " +
                    "MIN(m.send_time) AS first_send_time, " +
                    "MAX(m.send_time) AS last_send_time " +
                    "FROM qq_messages m " +
                    "INNER JOIN qq_groups g ON m.group_number = g.qq " +
                    "WHERE m.send_time >= FROM_UNIXTIME(?) " +
                    "AND m.send_time <= FROM_UNIXTIME(?) " +
                    "AND g.uid IS NOT NULL AND g.uid <> '' AND g.uid <> '0' " +
                    "AND CHAR_LENGTH(g.uid) = 10 " +
                    "AND g.qq IS NOT NULL AND g.qq <> '' " +
                    "AND g.qq LIKE 'R:%' " +
                    "AND g.name IS NOT NULL AND g.name <> '' " +
                    "AND g.name NOT LIKE '%内部%' " +
                    "AND g.name NOT LIKE '%内%' " +
                    "GROUP BY g.uid, g.qq, g.name " +
                    "ORDER BY message_count DESC, last_send_time DESC " +
                    "LIMIT ?";
            pstmt = conn.prepareStatement(sql);
            pstmt.setLong(1, startTs);
            pstmt.setLong(2, endTs);
            pstmt.setInt(3, limit);
            rs = pstmt.executeQuery();
            while (rs.next()) {
                ActiveLowRankGroup group = new ActiveLowRankGroup();
                group.setUid(rs.getString("uid"));
                group.setGroupNumber(rs.getString("group_number"));
                group.setGroupName(rs.getString("group_name"));
                group.setMessageCount(rs.getLong("message_count"));
                group.setActiveSenderCount(rs.getLong("active_sender_count"));
                group.setFirstSendTime(rs.getString("first_send_time"));
                group.setLastSendTime(rs.getString("last_send_time"));
                groups.add(group);
            }
            return groups;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public List<QqGroupProposal> getProposalsWithNullAccessTime() throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<QqGroupProposal> list = new ArrayList<QqGroupProposal>();
        try {
            conn = getConnection();
            String sql = "SELECT id, uid, group_name, created_at FROM qq_group_proposal WHERE access_time IS NULL AND uid IS NOT NULL AND uid != ''";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                QqGroupProposal p = new QqGroupProposal();
                p.setId(rs.getInt("id"));
                p.setUid(rs.getString("uid"));
                p.setGroupName(rs.getString("group_name"));
                p.setCreatedAt(rs.getString("created_at"));
                list.add(p);
            }
            return list;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public int updateAccessTime(int id) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            String now = LocalDateTime.now(ZoneId.of("+8")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            String sql = "UPDATE qq_group_proposal SET access_time = ? WHERE id = ?";
            Object[] params = {now, id};
            int result = update(sql, params, conn, pstmt);
            conn.commit();
            return result;
        } catch (Exception e) {
            if (conn != null) { try { conn.rollback(); } catch (Exception ignored) {} }
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public List<Map<String, Object>> getAccessCycleRecords(long startTs, long endTs, String tamUsername) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        try {
            conn = getConnection();
            String sql = "SELECT p.id, p.uid, p.group_name, p.created_at, p.access_time, " +
                  "TIMESTAMPDIFF(SECOND, p.created_at, p.access_time) / 86400.0 AS access_cycle_days " +
                  "FROM qq_group_proposal p " +
                  "WHERE p.access_time IS NOT NULL " +
                  "AND p.created_at >= FROM_UNIXTIME(?) " +
                  "AND p.created_at <= FROM_UNIXTIME(?) " +
                  "ORDER BY p.created_at DESC";
            Object[] params = {startTs, endTs};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                item.put("uid", rs.getString("uid"));
                item.put("group_name", rs.getString("group_name"));
                item.put("created_at", rs.getString("created_at"));
                item.put("access_time", rs.getString("access_time"));
                item.put("access_cycle_days", rs.getDouble("access_cycle_days"));
                rows.add(item);
            }
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }

        if (tamUsername == null || tamUsername.isEmpty()) {
            return rows;
        }
        List<String> uids = new ArrayList<String>();
        for (Map<String, Object> item : rows) {
            uids.add((String) item.get("uid"));
        }
        Map<String, Tam> tams = ticketDao.getTamsByUids(uids);
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> item : rows) {
            Tam tam = tams.get(item.get("uid"));
            if (tam == null || tam.getTam() == null || !tam.getTam().equals(tamUsername)) {
                continue;
            }
            list.add(item);
        }
        return list;
    }

    public List<QqGroupProposal> getProposalsByTimeRange(long startTs, long endTs,String tamName) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<QqGroupProposal> rows = new ArrayList<QqGroupProposal>();
        try {
            conn = getConnection();
            String sql = "SELECT id, uid, company, group_name, proposer, support_category, services, remark, need_internal_group, need_internal_alarm_group, created_at FROM qq_group_proposal WHERE created_at >= FROM_UNIXTIME(?) AND created_at <= FROM_UNIXTIME(?) ORDER BY created_at DESC";
            Object[] params = {startTs, endTs};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                QqGroupProposal p = new QqGroupProposal();
                p.setId(rs.getInt("id"));
                p.setUid(rs.getString("uid"));
                p.setCompany(rs.getString("company"));
                p.setGroupName(rs.getString("group_name"));
                p.setProposer(rs.getString("proposer"));
                p.setSupportCategory(rs.getString("support_category"));
                p.setServices(rs.getString("services"));
                p.setRemark(rs.getString("remark"));
                p.setNeedInternalGroup(rs.getInt("need_internal_group"));
                p.setNeedInternalAlarmGroup(rs.getInt("need_internal_alarm_group"));
                p.setCreatedAt(rs.getString("created_at"));
                rows.add(p);
            }
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }

        List<String> uids = new ArrayList<String>();
        for (QqGroupProposal p : rows) {
            uids.add(p.getUid());
        }
        Map<String, Tam> tams = ticketDao.getTamsByUids(uids);
        List<QqGroupProposal> list = new ArrayList<QqGroupProposal>();
        for (QqGroupProposal p : rows) {
            p.setLevel(TicketController.getCurrentLevel(p.getUid()));
            Tam tam = tams.get(p.getUid());
            String tamUsername = tam == null ? null : tam.getTam();
            if (tamName != null && !tamName.equals("")) {
                if (tamUsername != null && !tamUsername.equals("") && tamUsername.equals(tamName)) {
                    p.setTam(tamUsername);
                    list.add(p);
                }
            } else {
                p.setTam(tamUsername);
                list.add(p);
            }
        }
        return list;
    }

    public void batchInsertRankSnapshots(List<MonthlyRankSnapshot> list) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            String now = LocalDateTime.now(ZoneId.of("+8")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
            String sql = "INSERT INTO monthly_rank_snapshot (uid, company_name, rank, `level`, snapshot_day, created_at) VALUES (?,?,?,?,?,?)";
            List<Object[]> paramsList = new ArrayList<Object[]>();
            for (MonthlyRankSnapshot s : list) {
                paramsList.add(new Object[]{s.getUid(), s.getCompanyName(), s.getRank(), s.getLevel(), s.getSnapshotDay(), now});
            }
            batchInsert(sql, paramsList, conn);
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public void replaceRankSnapshots(String snapshotDay, List<MonthlyRankSnapshot> list) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);

            String deleteSql = "DELETE FROM monthly_rank_snapshot WHERE snapshot_day = ?";
            pstmt = conn.prepareStatement(deleteSql);
            pstmt.setString(1, snapshotDay);
            pstmt.executeUpdate();
            pstmt.close();
            pstmt = null;

            if (list != null && list.size() > 0) {
                String now = LocalDateTime.now(ZoneId.of("+8")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
                String insertSql = "INSERT INTO monthly_rank_snapshot (uid, company_name, rank, `level`, snapshot_day, created_at) VALUES (?,?,?,?,?,?)";
                pstmt = conn.prepareStatement(insertSql);
                for (MonthlyRankSnapshot s : list) {
                    pstmt.setString(1, s.getUid());
                    pstmt.setString(2, s.getCompanyName());
                    pstmt.setString(3, s.getRank());
                    pstmt.setString(4, s.getLevel());
                    pstmt.setString(5, s.getSnapshotDay());
                    pstmt.setString(6, now);
                    pstmt.addBatch();
                }
                pstmt.executeBatch();
            }

            conn.commit();
        } catch (Exception e) {
            if (conn != null) { try { conn.rollback(); } catch (Exception ignored) {} }
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    /**
     * 每个 uid 最近一条快照。返回 uid -> [companyName, level]。
     * 每日任务用它把曾经入库的客户补进当天，避免掉出 L6 后从快照里消失。
     */
    public Map<String, String[]> getLatestRankSnapshotByUid() throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        Map<String, String[]> result = new LinkedHashMap<String, String[]>();
        try {
            conn = getConnection();
            String sql = "SELECT s.uid, s.company_name, s.`level` " +
                    "FROM monthly_rank_snapshot s " +
                    "INNER JOIN (" +
                    "SELECT uid, MAX(snapshot_day) AS snapshot_day FROM monthly_rank_snapshot GROUP BY uid" +
                    ") latest ON s.uid = latest.uid AND s.snapshot_day = latest.snapshot_day";
            rs = query(sql, new Object[]{}, conn, pstmt);
            while (rs.next()) {
                String uid = rs.getString("uid");
                if (uid == null || uid.length() == 0 || result.containsKey(uid)) {
                    continue;
                }
                String companyName = rs.getString("company_name");
                String level = rs.getString("level");
                result.put(uid, new String[]{
                        companyName == null ? "" : companyName,
                        level == null ? "" : level
                });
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

    public List<MonthlyRankSnapshot> getRankSnapshotsByMonth(String day) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<MonthlyRankSnapshot> list = new ArrayList<MonthlyRankSnapshot>();
        try {
            conn = getConnection();
            String sql = "SELECT id, uid, company_name, rank, `level`, snapshot_day, created_at FROM monthly_rank_snapshot WHERE snapshot_day = ? ORDER BY uid";
            Object[] params = {day};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                MonthlyRankSnapshot s = new MonthlyRankSnapshot();
                s.setId(rs.getInt("id"));
                s.setUid(rs.getString("uid"));
                s.setCompanyName(rs.getString("company_name"));
                s.setRank(rs.getString("rank"));
                s.setLevel(rs.getString("level"));
                s.setSnapshotDay(rs.getString("snapshot_day"));
                s.setCreatedAt(rs.getString("created_at"));
                list.add(s);
            }
            return list;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public List<MonthlyRankSnapshot> getAllRankSnapshots() throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<MonthlyRankSnapshot> list = new ArrayList<MonthlyRankSnapshot>();
        try {
            conn = getConnection();
            String sql = "SELECT id, uid, company_name, rank, `level`, snapshot_day, created_at FROM monthly_rank_snapshot ORDER BY snapshot_day DESC, uid";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                MonthlyRankSnapshot s = new MonthlyRankSnapshot();
                s.setId(rs.getInt("id"));
                s.setUid(rs.getString("uid"));
                s.setCompanyName(rs.getString("company_name"));
                s.setRank(rs.getString("rank"));
                s.setLevel(rs.getString("level"));
                s.setSnapshotDay(rs.getString("snapshot_day"));
                s.setCreatedAt(rs.getString("created_at"));
                list.add(s);
            }
            return list;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public List<MonthlyRankSnapshot> getRankSnapshotsByMonthWithNullLevel(String month) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<MonthlyRankSnapshot> list = new ArrayList<MonthlyRankSnapshot>();
        try {
            conn = getConnection();
            String sql = "SELECT id, uid, company_name, rank, snapshot_day FROM monthly_rank_snapshot WHERE snapshot_day = ? AND (`level` IS NULL OR `level` = '') ORDER BY uid";
            Object[] params = {month};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                MonthlyRankSnapshot s = new MonthlyRankSnapshot();
                s.setId(rs.getInt("id"));
                s.setUid(rs.getString("uid"));
                s.setCompanyName(rs.getString("company_name"));
                s.setRank(rs.getString("rank"));
                s.setSnapshotDay(rs.getString("snapshot_day"));
                list.add(s);
            }
            return list;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public void updateRankSnapshotLevel(int id, String level) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            String sql = "UPDATE monthly_rank_snapshot SET `level` = ? WHERE id = ?";
            Object[] params = {level, id};
            update(sql, params, conn, pstmt);
            conn.commit();
        } catch (Exception e) {
            if (conn != null) { try { conn.rollback(); } catch (Exception ignored) {} }
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public List<Map<String, Object>> getCustomerLevelTrend(String startDay, String endDay, String tamUsername) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        try {
            List<String> tamUids = getDeveloperManagerUids(tamUsername);
            if (tamUsername != null && !tamUsername.trim().isEmpty() && tamUids.size() == 0) {
                return list;
            }

            conn = getConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT s.snapshot_day, s.`level`, COUNT(1) AS cnt ");
            sql.append("FROM monthly_rank_snapshot s ");
            sql.append("WHERE s.snapshot_day >= ? AND s.snapshot_day <= ? ");
            sql.append("AND s.`level` IN ('L6','L7','L8','L9','L10') ");
            if (tamUids.size() > 0) {
                sql.append("AND s.uid IN (");
                for (int i = 0; i < tamUids.size(); i++) {
                    if (i > 0) {
                        sql.append(",");
                    }
                    sql.append("?");
                }
                sql.append(") ");
            }
            sql.append("GROUP BY s.snapshot_day, s.`level` ");
            sql.append("ORDER BY s.snapshot_day ASC, s.`level` ASC");

            List<Object> params = new ArrayList<Object>();
            params.add(startDay);
            params.add(endDay);
            for (String uid : tamUids) {
                params.add(uid);
            }

            rs = query(sql.toString(), params.toArray(), conn, pstmt);
            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                item.put("snapshot_day", rs.getString("snapshot_day"));
                item.put("level", rs.getString("level"));
                item.put("cnt", rs.getInt("cnt"));
                list.add(item);
            }
            return list;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public Map<String, Object> getCustomerLevelTamBars(String startDay, String endDay, String tamUsername) throws Exception {
        Map<String, Object> result = new HashMap<String, Object>();
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        result.put("snapshot_day", "");
        result.put("items", items);

        List<String> tamUids = getDeveloperManagerUids(tamUsername);
        if (tamUsername != null && !tamUsername.trim().isEmpty() && tamUids.size() == 0) {
            return result;
        }

        String snapshotDay = getLatestCustomerLevelSnapshotDay(startDay, endDay, tamUids, "L6+");
        result.put("snapshot_day", snapshotDay);
        if (snapshotDay == null || snapshotDay.length() == 0) {
            return result;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<Map<String, Object>> snapshotRows = new ArrayList<Map<String, Object>>();
        List<String> snapshotUids = new ArrayList<String>();
        try {
            conn = getConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT uid, `level` ");
            sql.append("FROM monthly_rank_snapshot ");
            sql.append("WHERE snapshot_day = ? ");
            sql.append("AND `level` IN ('L6','L7','L8','L9','L10') ");
            appendUidFilter(sql, tamUids);
            sql.append("ORDER BY uid, `level`");

            List<Object> params = new ArrayList<Object>();
            params.add(snapshotDay);
            for (String uid : tamUids) {
                params.add(uid);
            }

            rs = query(sql.toString(), params.toArray(), conn, pstmt);
            while (rs.next()) {
                Map<String, Object> row = new HashMap<String, Object>();
                String uid = rs.getString("uid");
                row.put("uid", uid);
                row.put("level", rs.getString("level"));
                snapshotRows.add(row);
                if (!snapshotUids.contains(uid)) {
                    snapshotUids.add(uid);
                }
            }
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }

        Map<String, Map<String, Object>> managersByUid = getManagersByUids(snapshotUids);
        Map<String, Map<String, Integer>> tamLevelCountMap = new LinkedHashMap<String, Map<String, Integer>>();
        for (Map<String, Object> row : snapshotRows) {
            String uid = String.valueOf(row.get("uid"));
            String level = String.valueOf(row.get("level"));
            Map<String, Object> managers = managersByUid.get(uid);
            String mainTam = managers == null ? "" : String.valueOf(managers.get("main_tam"));
            if (mainTam == null || mainTam.length() == 0 || "null".equals(mainTam)) {
                mainTam = "未配置";
            }
            if (!tamLevelCountMap.containsKey(mainTam)) {
                tamLevelCountMap.put(mainTam, new LinkedHashMap<String, Integer>());
            }
            Map<String, Integer> levelCountMap = tamLevelCountMap.get(mainTam);
            levelCountMap.put(level, levelCountMap.containsKey(level) ? levelCountMap.get(level) + 1 : 1);
        }
        for (Map.Entry<String, Map<String, Integer>> tamEntry : tamLevelCountMap.entrySet()) {
            for (Map.Entry<String, Integer> levelEntry : tamEntry.getValue().entrySet()) {
                Map<String, Object> item = new HashMap<String, Object>();
                item.put("main_tam", tamEntry.getKey());
                item.put("level", levelEntry.getKey());
                item.put("cnt", levelEntry.getValue());
                items.add(item);
            }
        }
        return result;
    }

    public Map<String, Object> getCustomerMessageTrend(String startDay, String endDay) throws Exception {
        Map<String, Object> result = new HashMap<String, Object>();
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        result.put("rows", rows);
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            String sql = "SELECT DATE(m.send_time) AS message_day, COALESCE(dm.username, '') AS main_tam, COUNT(*) AS message_count " +
                    "FROM qq_messages m " +
                    "LEFT JOIN qq_groups g ON m.group_number = g.qq " +
                    "LEFT JOIN developer_managers dm ON g.uid = dm.uid AND dm.level = 1 " +
                    "WHERE m.send_time >= ? AND m.send_time < DATE_ADD(?, INTERVAL 1 DAY) " +
                    "GROUP BY DATE(m.send_time), COALESCE(dm.username, '') " +
                    "ORDER BY message_day, main_tam";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, startDay);
            pstmt.setString(2, endDay);
            rs = pstmt.executeQuery();
            while (rs.next()) {
                Map<String, Object> row = new HashMap<String, Object>();
                row.put("message_day", rs.getString("message_day"));
                row.put("main_tam", rs.getString("main_tam"));
                row.put("message_count", rs.getInt("message_count"));
                rows.add(row);
            }
            return result;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public Map<String, Object> getCustomerMessageCustomers(String startDay,
                                                            String endDay,
                                                            String tamUsername,
                                                            int page,
                                                            int pageSize) throws Exception {
        Map<String, Object> result = new HashMap<String, Object>();
        List<Map<String, Object>> customers = new ArrayList<Map<String, Object>>();
        result.put("customers", customers);
        result.put("total", 0);

        int safePage = page <= 0 ? 1 : page;
        int safePageSize = pageSize <= 0 ? 20 : Math.min(pageSize, 100);
        int offset = (safePage - 1) * safePageSize;

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<String> uids = new ArrayList<String>();
        try {
            conn = getMarsConnection();
            boolean hasTamFilter = tamUsername != null && tamUsername.trim().length() > 0;
            String managerJoin = hasTamFilter
                    ? "INNER JOIN developer_managers dm ON g.uid = dm.uid AND dm.level = 1 AND dm.username = ? "
                    : "";
            String countSql = "SELECT COUNT(*) AS total FROM (" +
                    "SELECT g.uid " +
                    "FROM qq_messages m " +
                    "INNER JOIN qq_groups g ON m.group_number = g.qq " +
                    managerJoin +
                    "WHERE m.send_time >= ? AND m.send_time < DATE_ADD(?, INTERVAL 1 DAY) " +
                    "AND g.uid IS NOT NULL AND g.uid <> '' AND g.uid <> '1' " +
                    "GROUP BY g.uid" +
                    ") t";
            pstmt = conn.prepareStatement(countSql);
            int paramIndex = 1;
            if (hasTamFilter) {
                pstmt.setString(paramIndex++, tamUsername.trim());
            }
            pstmt.setString(paramIndex++, startDay);
            pstmt.setString(paramIndex, endDay);
            rs = pstmt.executeQuery();
            if (rs.next()) {
                result.put("total", rs.getInt("total"));
            }
            rs.close();
            pstmt.close();
            rs = null;
            pstmt = null;

            String sql = "SELECT g.uid, COUNT(*) AS message_count, COUNT(DISTINCT m.group_number) AS active_group_count " +
                    "FROM qq_messages m " +
                    "INNER JOIN qq_groups g ON m.group_number = g.qq " +
                    managerJoin +
                    "WHERE m.send_time >= ? AND m.send_time < DATE_ADD(?, INTERVAL 1 DAY) " +
                    "AND g.uid IS NOT NULL AND g.uid <> '' AND g.uid <> '1' " +
                    "GROUP BY g.uid " +
                    "ORDER BY message_count DESC, g.uid ASC " +
                    "LIMIT ? OFFSET ?";
            pstmt = conn.prepareStatement(sql);
            paramIndex = 1;
            if (hasTamFilter) {
                pstmt.setString(paramIndex++, tamUsername.trim());
            }
            pstmt.setString(paramIndex++, startDay);
            pstmt.setString(paramIndex++, endDay);
            pstmt.setInt(paramIndex++, safePageSize);
            pstmt.setInt(paramIndex, offset);
            rs = pstmt.executeQuery();
            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                String uid = rs.getString("uid");
                item.put("uid", uid);
                item.put("message_count", rs.getInt("message_count"));
                item.put("active_group_count", rs.getInt("active_group_count"));
                item.put("groups", new ArrayList<Map<String, Object>>());
                customers.add(item);
                if (!uids.contains(uid)) {
                    uids.add(uid);
                }
            }
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }

        Map<String, Map<String, Object>> latestByUid = getLatestCustomerLevels(startDay, endDay, uids);
        Map<String, List<Map<String, Object>>> groupsByUid = getGroupsByUids(uids);
        Map<String, Map<String, Object>> managersByUid = getManagersByUids(uids);
        Map<String, String> salesByUid = getSalesByUids(uids);
        Map<String, Object> issueData = getKeyCustomerGroupSummaryIssues(startDay, endDay, uids);
        Map<String, List<Map<String, Object>>> summariesByUid = (Map<String, List<Map<String, Object>>>) issueData.get("summaries_by_uid");

        for (Map<String, Object> customer : customers) {
            String uid = stringValue(customer.get("uid"));

            Map<String, Object> latest = latestByUid.get(uid);
            customer.put("company_name", latest == null ? "" : latest.get("company_name"));
            customer.put("rank", latest == null ? "" : latest.get("rank"));
            customer.put("level", latest == null ? "" : latest.get("level"));
            customer.put("snapshot_day", latest == null ? "" : latest.get("snapshot_day"));

            Map<String, Object> managers = managersByUid.get(uid);
            customer.put("main_tam", managers == null ? "" : stringValue(managers.get("main_tam")));
            customer.put("backup_tam", managers == null ? "" : stringValue(managers.get("backup_tam")));
            customer.put("sale_name", salesByUid.containsKey(uid) ? salesByUid.get(uid) : "");

            List<Map<String, Object>> groups = groupsByUid.get(uid);
            customer.put("groups", groups == null ? new ArrayList<Map<String, Object>>() : groups);
            customer.put("group_count", groups == null ? 0 : groups.size());

            List<Map<String, Object>> aiSummaryIssues = summariesByUid.get(uid);
            customer.put("ai_summary_issues", aiSummaryIssues == null ? new ArrayList<Map<String, Object>>() : aiSummaryIssues);
            customer.put("ai_summary_issue_count", countSummaryIssues(aiSummaryIssues));
        }

        return result;
    }

    private int countSummaryIssues(List<Map<String, Object>> summaries) {
        if (summaries == null || summaries.size() == 0) {
            return 0;
        }
        int count = 0;
        for (Map<String, Object> summary : summaries) {
            String issuesValue = stringValue(summary.get("issues"));
            if (issuesValue.length() == 0) {
                continue;
            }
            try {
                if (issuesValue.trim().startsWith("[")) {
                    count += JSONArray.fromObject(issuesValue).size();
                } else {
                    JSONObject issuesJson = JSONObject.fromObject(issuesValue);
                    JSONArray issues = issuesJson.optJSONArray("issues");
                    if (issues != null) {
                        count += issues.size();
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return count;
    }

    public Map<String, Object> getCustomerLevelChanges(String startDay, String endDay, String tamUsername) throws Exception {
        Map<String, Object> result = new HashMap<String, Object>();
        List<Map<String, Object>> upgrades = new ArrayList<Map<String, Object>>();
        List<Map<String, Object>> downgrades = new ArrayList<Map<String, Object>>();
        List<Map<String, Object>> lost = new ArrayList<Map<String, Object>>();
        result.put("snapshot_day", "");
        result.put("upgrades", upgrades);
        result.put("downgrades", downgrades);
        result.put("lost", lost);

        List<String> tamUids = getDeveloperManagerUids(tamUsername);
        if (tamUsername != null && !tamUsername.trim().isEmpty() && tamUids.size() == 0) {
            return result;
        }

        String snapshotDay = getLatestCustomerLevelSnapshotDay(startDay, endDay, tamUids, "L6+");
        result.put("snapshot_day", snapshotDay);
        if (snapshotDay == null || snapshotDay.length() == 0) {
            return result;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        Map<String, List<Map<String, Object>>> rowsByUid = new LinkedHashMap<String, List<Map<String, Object>>>();
        List<String> uids = new ArrayList<String>();
        try {
            conn = getConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT uid, company_name, `level`, snapshot_day ");
            sql.append("FROM monthly_rank_snapshot ");
            sql.append("WHERE snapshot_day >= ? AND snapshot_day <= ? ");
            sql.append("AND `level` IN ('L6','L7','L8','L9','L10') ");
            appendUidFilter(sql, tamUids);
            sql.append("ORDER BY uid, snapshot_day");

            List<Object> params = new ArrayList<Object>();
            params.add(startDay);
            params.add(endDay);
            for (String uid : tamUids) {
                params.add(uid);
            }

            rs = query(sql.toString(), params.toArray(), conn, pstmt);
            while (rs.next()) {
                String uid = rs.getString("uid");
                if (!rowsByUid.containsKey(uid)) {
                    rowsByUid.put(uid, new ArrayList<Map<String, Object>>());
                    uids.add(uid);
                }
                Map<String, Object> row = new HashMap<String, Object>();
                row.put("uid", uid);
                row.put("company_name", rs.getString("company_name"));
                row.put("level", rs.getString("level"));
                row.put("snapshot_day", rs.getString("snapshot_day"));
                rowsByUid.get(uid).add(row);
            }
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }

        Map<String, Map<String, Object>> managersByUid = getManagersByUids(uids);
        for (Map.Entry<String, List<Map<String, Object>>> entry : rowsByUid.entrySet()) {
            List<Map<String, Object>> rows = entry.getValue();
            if (rows.size() == 0) {
                continue;
            }
            Map<String, Object> first = rows.get(0);
            Map<String, Object> last = rows.get(rows.size() - 1);
            Map<String, Object> item = buildCustomerLevelChangeItem(entry.getKey(), first, last, managersByUid.get(entry.getKey()));

            String lastDay = String.valueOf(last.get("snapshot_day"));
            if (!snapshotDay.equals(lastDay)) {
                item.put("change_type", "lost");
                item.put("to_level", "流失");
                item.put("to_day", snapshotDay);
                lost.add(item);
                continue;
            }

            int fromLevel = parseCustomerLevelNumber(String.valueOf(first.get("level")));
            int toLevel = parseCustomerLevelNumber(String.valueOf(last.get("level")));
            if (toLevel > fromLevel) {
                item.put("change_type", "upgrade");
                upgrades.add(item);
            } else if (toLevel < fromLevel) {
                item.put("change_type", "downgrade");
                downgrades.add(item);
            }
        }

        return result;
    }

    private Map<String, Object> buildCustomerLevelChangeItem(String uid,
                                                             Map<String, Object> first,
                                                             Map<String, Object> last,
                                                             Map<String, Object> managers) {
        Map<String, Object> item = new HashMap<String, Object>();
        item.put("uid", uid);
        item.put("company_name", last.get("company_name"));
        item.put("from_level", first.get("level"));
        item.put("to_level", last.get("level"));
        item.put("from_day", first.get("snapshot_day"));
        item.put("to_day", last.get("snapshot_day"));
        String mainTam = managers == null ? "" : String.valueOf(managers.get("main_tam"));
        String backupTam = managers == null ? "" : String.valueOf(managers.get("backup_tam"));
        item.put("main_tam", mainTam == null || "null".equals(mainTam) ? "" : mainTam);
        item.put("backup_tam", backupTam == null || "null".equals(backupTam) ? "" : backupTam);
        return item;
    }

    private int parseCustomerLevelNumber(String level) {
        if (level == null) {
            return 0;
        }
        try {
            return Integer.parseInt(level.replace("L", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    public Map<String, Object> getCustomerLevelCustomers(String startDay,
                                                          String endDay,
                                                          String tamUsername,
                                                          String level) throws Exception {
        Map<String, Object> result = new HashMap<String, Object>();
        List<Map<String, Object>> customers = new ArrayList<Map<String, Object>>();
        result.put("snapshot_day", "");
        result.put("customers", customers);

        boolean unassignedTam = isUnassignedTamFilter(tamUsername);
        List<String> tamUids = getDeveloperManagerUids(tamUsername);
        if (!unassignedTam && tamUsername != null && !tamUsername.trim().isEmpty() && tamUids.size() == 0) {
            return result;
        }

        String snapshotDay = unassignedTam
                ? ""
                : getLatestCustomerLevelSnapshotDay(startDay, endDay, tamUids, level);
        result.put("snapshot_day", snapshotDay);
        if (!unassignedTam && (snapshotDay == null || snapshotDay.length() == 0)) {
            return result;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<String> uids = new ArrayList<String>();
        List<Map<String, Object>> snapshotRows = new ArrayList<Map<String, Object>>();
        try {
            conn = getConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT s.uid, s.company_name, s.rank, s.`level`, s.snapshot_day ");
            sql.append("FROM monthly_rank_snapshot s ");
            if (unassignedTam) {
                sql.append("WHERE s.snapshot_day >= ? AND s.snapshot_day <= ? ");
                appendLevelFilter(sql, level, "s");
            } else {
                sql.append("WHERE s.snapshot_day = ? ");
                appendLevelFilter(sql, level, "s");
                appendUidFilter(sql, tamUids, "s");
            }
            sql.append("ORDER BY s.snapshot_day, s.`level`, s.uid");

            List<Object> params = new ArrayList<Object>();
            if (unassignedTam) {
                params.add(startDay);
                params.add(endDay);
            } else {
                params.add(snapshotDay);
                for (String uid : tamUids) {
                    params.add(uid);
                }
            }

            rs = query(sql.toString(), params.toArray(), conn, pstmt);
            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                String uid = rs.getString("uid");
                item.put("uid", uid);
                item.put("company_name", rs.getString("company_name"));
                item.put("rank", rs.getString("rank"));
                item.put("level", rs.getString("level"));
                item.put("snapshot_day", rs.getString("snapshot_day"));
                item.put("groups", new ArrayList<Map<String, Object>>());
                snapshotRows.add(item);
                uids.add(uid);
            }
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }

        Map<String, Map<String, Object>> managersByUid = getManagersByUids(uids);
        if (unassignedTam) {
            List<Map<String, Object>> filteredCustomers = new ArrayList<Map<String, Object>>();
            List<String> filteredUids = new ArrayList<String>();
            for (Map<String, Object> row : snapshotRows) {
                String uid = stringValue(row.get("uid"));
                Map<String, Object> managers = managersByUid.get(uid);
                String mainTam = managers == null ? "" : stringValue(managers.get("main_tam"));
                if (!isBlankMainTam(mainTam)) {
                    continue;
                }
                filteredCustomers.add(row);
                filteredUids.add(uid);
                String rowDay = stringValue(row.get("snapshot_day"));
                if (rowDay.length() > 0 && (snapshotDay == null || snapshotDay.length() == 0 || rowDay.compareTo(snapshotDay) > 0)) {
                    snapshotDay = rowDay;
                }
            }
            customers.addAll(filteredCustomers);
            uids = filteredUids;
            result.put("snapshot_day", snapshotDay == null ? "" : snapshotDay);
            if (customers.size() == 0) {
                return result;
            }
        } else {
            customers.addAll(snapshotRows);
        }

        Map<String, List<Map<String, Object>>> groupsByUid = getGroupsByUids(uids);
        for (Map<String, Object> customer : customers) {
            String uid = (String) customer.get("uid");
            List<Map<String, Object>> groups = groupsByUid.get(uid);
            if (groups != null) {
                customer.put("groups", groups);
            }
            customer.put("group_count", groups == null ? 0 : groups.size());

            Map<String, Object> managers = managersByUid.get(uid);
            String mainTam = managers == null ? "" : String.valueOf(managers.get("main_tam"));
            String backupTam = managers == null ? "" : String.valueOf(managers.get("backup_tam"));
            customer.put("main_tam", mainTam == null || "null".equals(mainTam) ? "" : mainTam);
            customer.put("backup_tam", backupTam == null || "null".equals(backupTam) ? "" : backupTam);
        }

        return result;
    }

    private boolean isUnassignedTamFilter(String tamUsername) {
        if (tamUsername == null) {
            return false;
        }
        String value = tamUsername.trim();
        return "未配置".equals(value) || "未配置TAM".equals(value) || "未分配".equals(value);
    }

    private boolean isBlankMainTam(String mainTam) {
        if (mainTam == null) {
            return true;
        }
        String value = mainTam.trim();
        return value.length() == 0 || "null".equalsIgnoreCase(value) || "未配置".equals(value) || "未配置TAM".equals(value) || "未分配".equals(value);
    }

    private String getLatestCustomerLevelSnapshotDayForUnassigned(String startDay,
                                                                  String endDay,
                                                                  String level) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT MAX(s.snapshot_day) AS snapshot_day ");
            sql.append("FROM monthly_rank_snapshot s ");
            sql.append("LEFT JOIN developer_managers dm ON s.uid = dm.uid AND dm.level = 1 ");
            sql.append("WHERE s.snapshot_day >= ? AND s.snapshot_day <= ? ");
            appendLevelFilter(sql, level, "s");
            sql.append("AND dm.username IS NULL ");

            pstmt = conn.prepareStatement(sql.toString());
            pstmt.setString(1, startDay);
            pstmt.setString(2, endDay);
            rs = pstmt.executeQuery();
            if (rs.next()) {
                String day = rs.getString("snapshot_day");
                return day == null ? "" : day;
            }
            return "";
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public Map<String, List<Map<String, Object>>> getCustomerLevelHistory(String startDay,
                                                                          String endDay,
                                                                          List<String> uids) throws Exception {
        Map<String, List<Map<String, Object>>> historyByUid = new HashMap<String, List<Map<String, Object>>>();
        if (uids == null || uids.size() == 0) {
            return historyByUid;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT uid, snapshot_day, `level` ");
            sql.append("FROM monthly_rank_snapshot ");
            sql.append("WHERE snapshot_day >= ? AND snapshot_day <= ? ");
            appendUidFilter(sql, uids);
            sql.append("ORDER BY uid, snapshot_day");

            List<Object> params = new ArrayList<Object>();
            params.add(startDay);
            params.add(endDay);
            for (String uid : uids) {
                params.add(uid);
            }

            rs = query(sql.toString(), params.toArray(), conn, pstmt);
            while (rs.next()) {
                String uid = rs.getString("uid");
                if (!historyByUid.containsKey(uid)) {
                    historyByUid.put(uid, new ArrayList<Map<String, Object>>());
                }
                Map<String, Object> item = new HashMap<String, Object>();
                item.put("snapshot_day", rs.getString("snapshot_day"));
                item.put("level", rs.getString("level"));
                historyByUid.get(uid).add(item);
            }
            return historyByUid;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public void addKeyCustomer(String uid) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "INSERT INTO qq_key_customers(uid, customer_status, created_at, updated_at) VALUES (?, 'active', NOW(), NOW()) " +
                    "ON DUPLICATE KEY UPDATE customer_status = 'active', updated_at = NOW()";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, uid);
            pstmt.executeUpdate();
        } catch (Exception e) {
            throw e;
        } finally {
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public void updateKeyCustomerStatus(String uid, String customerStatus) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "UPDATE qq_key_customers SET customer_status = ?, updated_at = NOW() WHERE uid = ?";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, customerStatus);
            pstmt.setString(2, uid);
            pstmt.executeUpdate();
        } catch (Exception e) {
            throw e;
        } finally {
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public List<String> getKeyCustomerUids() throws Exception {
        List<String> uids = new ArrayList<String>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            String sql = "SELECT uid FROM qq_key_customers WHERE customer_status = 'active' ORDER BY updated_at DESC, id DESC";
            rs = query(sql, new Object[]{}, conn, pstmt);
            while (rs.next()) {
                String uid = rs.getString("uid");
                if (uid != null && uid.trim().length() > 0) {
                    uids.add(uid);
                }
            }
            return uids;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public Map<String, Map<String, Object>> getLatestCustomerLevels(String startDay,
                                                                    String endDay,
                                                                    List<String> uids) throws Exception {
        Map<String, Map<String, Object>> levelsByUid = new HashMap<String, Map<String, Object>>();
        if (uids == null || uids.size() == 0) {
            return levelsByUid;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            StringBuilder inSql = new StringBuilder();
            for (int i = 0; i < uids.size(); i++) {
                if (i > 0) {
                    inSql.append(",");
                }
                inSql.append("?");
            }

            StringBuilder sql = new StringBuilder();
            sql.append("SELECT s.uid, s.company_name, s.rank, s.`level`, s.snapshot_day ");
            sql.append("FROM monthly_rank_snapshot s ");
            sql.append("INNER JOIN (");
            sql.append("  SELECT uid, MAX(snapshot_day) AS snapshot_day ");
            sql.append("  FROM monthly_rank_snapshot ");
            sql.append("  WHERE snapshot_day >= ? AND snapshot_day <= ? AND uid IN (").append(inSql).append(") ");
            sql.append("  GROUP BY uid");
            sql.append(") latest ON s.uid = latest.uid AND s.snapshot_day = latest.snapshot_day ");
            sql.append("ORDER BY s.uid");

            List<Object> params = new ArrayList<Object>();
            params.add(startDay);
            params.add(endDay);
            for (String uid : uids) {
                params.add(uid);
            }

            rs = query(sql.toString(), params.toArray(), conn, pstmt);
            while (rs.next()) {
                Map<String, Object> item = new HashMap<String, Object>();
                String uid = rs.getString("uid");
                item.put("uid", uid);
                item.put("company_name", rs.getString("company_name"));
                item.put("rank", rs.getString("rank"));
                item.put("level", rs.getString("level"));
                item.put("snapshot_day", rs.getString("snapshot_day"));
                levelsByUid.put(uid, item);
            }
            return levelsByUid;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public Map<String, Object> getKeyCustomerGroupSummaryIssues(String startDay,
                                                                 String endDay,
                                                                 List<String> uids) throws Exception {
        Map<String, Object> result = new HashMap<String, Object>();
        Map<String, List<Map<String, Object>>> groupsByUid = new HashMap<String, List<Map<String, Object>>>();
        Map<String, List<Map<String, Object>>> summariesByUid = new HashMap<String, List<Map<String, Object>>>();
        result.put("groups_by_uid", groupsByUid);
        result.put("summaries_by_uid", summariesByUid);
        if (uids == null || uids.size() == 0) {
            return result;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            StringBuilder uidSql = new StringBuilder();
            for (int i = 0; i < uids.size(); i++) {
                if (i > 0) {
                    uidSql.append(",");
                }
                uidSql.append("?");
            }

            String groupSql = "SELECT uid, qq AS group_number, name AS group_name FROM qq_groups " +
                    "WHERE uid IN (" + uidSql + ") AND qq IS NOT NULL AND qq <> '' ORDER BY uid, name";
            pstmt = conn.prepareStatement(groupSql);
            for (int i = 0; i < uids.size(); i++) {
                pstmt.setString(i + 1, uids.get(i));
            }
            rs = pstmt.executeQuery();
            List<String> groupNumbers = new ArrayList<String>();
            Map<String, String> uidByGroupNumber = new HashMap<String, String>();
            Map<String, String> groupNameByGroupNumber = new HashMap<String, String>();
            while (rs.next()) {
                String uid = rs.getString("uid");
                String groupNumber = rs.getString("group_number");
                if (!groupsByUid.containsKey(uid)) {
                    groupsByUid.put(uid, new ArrayList<Map<String, Object>>());
                }
                Map<String, Object> group = new HashMap<String, Object>();
                group.put("group_number", groupNumber);
                group.put("group_name", rs.getString("group_name"));
                groupsByUid.get(uid).add(group);
                if (!groupNumbers.contains(groupNumber)) {
                    groupNumbers.add(groupNumber);
                }
                uidByGroupNumber.put(groupNumber, uid);
                groupNameByGroupNumber.put(groupNumber, rs.getString("group_name"));
            }
            rs.close();
            pstmt.close();
            rs = null;
            pstmt = null;

            if (groupNumbers.size() == 0) {
                return result;
            }

            StringBuilder groupSqlIn = new StringBuilder();
            for (int i = 0; i < groupNumbers.size(); i++) {
                if (i > 0) {
                    groupSqlIn.append(",");
                }
                groupSqlIn.append("?");
            }
            String summarySql = "SELECT group_number, group_name, summary_date, message_count, key_points, issues " +
                    "FROM group_summaries " +
                    "WHERE ((DATE(summary_date) >= ? AND DATE(summary_date) <= ?) " +
                    "OR (DATE(created_at) >= ? AND DATE(created_at) <= ?)) " +
                    "AND group_number IN (" + groupSqlIn + ") " +
                    "AND issues IS NOT NULL AND issues <> '' AND issues <> '[]' " +
                    "ORDER BY summary_date DESC, group_number";
            pstmt = conn.prepareStatement(summarySql);
            pstmt.setString(1, startDay);
            pstmt.setString(2, endDay);
            pstmt.setString(3, startDay);
            pstmt.setString(4, endDay);
            for (int i = 0; i < groupNumbers.size(); i++) {
                pstmt.setString(i + 5, groupNumbers.get(i));
            }
            rs = pstmt.executeQuery();
            while (rs.next()) {
                String groupNumber = rs.getString("group_number");
                String uid = uidByGroupNumber.get(groupNumber);
                if (uid == null || uid.length() == 0) {
                    continue;
                }
                if (!summariesByUid.containsKey(uid)) {
                    summariesByUid.put(uid, new ArrayList<Map<String, Object>>());
                }
                Map<String, Object> summary = new HashMap<String, Object>();
                summary.put("group_number", groupNumber);
                summary.put("group_name", rs.getString("group_name") == null ? groupNameByGroupNumber.get(groupNumber) : rs.getString("group_name"));
                summary.put("summary_date", rs.getString("summary_date"));
                summary.put("message_count", rs.getInt("message_count"));
                summary.put("key_points", rs.getString("key_points"));
                summary.put("issues", rs.getString("issues"));
                summariesByUid.get(uid).add(summary);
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

    public List<Map<String, Object>> getKeyCustomerDetails(String startDay, String endDay) throws Exception {
        List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
        List<String> uids = getKeyCustomerUids();
        if (uids.size() == 0) {
            return items;
        }

        Map<String, Map<String, Object>> latestByUid = getLatestCustomerLevels(startDay, endDay, uids);
        Map<String, List<Map<String, Object>>> groupsByUid = getGroupsByUids(uids);
        Map<String, Map<String, Object>> managersByUid = getManagersByUids(uids);
        Map<String, String> salesByUid = getSalesByUids(uids);
        Map<String, Object> issueData = getKeyCustomerGroupSummaryIssues(startDay, endDay, uids);
        Map<String, List<Map<String, Object>>> summariesByUid = (Map<String, List<Map<String, Object>>>) issueData.get("summaries_by_uid");
        Map<String, List<Map<String, Object>>> issuesByUid = getStoredKeyCustomerIssues(startDay, endDay, uids);

        for (String uid : uids) {
            Map<String, Object> item = new HashMap<String, Object>();
            item.put("uid", uid);

            Map<String, Object> latest = latestByUid.get(uid);
            item.put("company_name", latest == null ? "" : latest.get("company_name"));
            item.put("rank", latest == null ? "" : latest.get("rank"));
            item.put("level", latest == null ? "" : latest.get("level"));
            item.put("snapshot_day", latest == null ? "" : latest.get("snapshot_day"));

            Map<String, Object> manager = managersByUid.get(uid);
            item.put("main_tam", manager == null ? "" : manager.get("main_tam"));
            item.put("backup_tam", manager == null ? "" : manager.get("backup_tam"));
            item.put("sale_name", salesByUid.containsKey(uid) ? salesByUid.get(uid) : "");

            List<Map<String, Object>> groups = groupsByUid.get(uid);
            item.put("groups", groups == null ? new ArrayList<Map<String, Object>>() : groups);
            item.put("group_count", groups == null ? 0 : groups.size());

            List<Map<String, Object>> aiSummaryIssues = summariesByUid.get(uid);
            List<Map<String, Object>> groupIssues = issuesByUid.get(uid);
            item.put("ai_summary_issues", aiSummaryIssues == null ? new ArrayList<Map<String, Object>>() : aiSummaryIssues);
            item.put("group_issues", groupIssues == null ? new ArrayList<Map<String, Object>>() : groupIssues);
            item.put("ai_summary_issue_count", aiSummaryIssues == null ? 0 : aiSummaryIssues.size());
            item.put("group_issue_count", groupIssues == null ? 0 : groupIssues.size());
            item.put("issues", aiSummaryIssues == null ? new ArrayList<Map<String, Object>>() : aiSummaryIssues);
            item.put("issue_count", (aiSummaryIssues == null ? 0 : aiSummaryIssues.size()) + (groupIssues == null ? 0 : groupIssues.size()));
            items.add(item);
        }
        return items;
    }

    private void syncKeyCustomerIssues(Map<String, List<Map<String, Object>>> summariesByUid) throws Exception {
        if (summariesByUid == null || summariesByUid.size() == 0) {
            return;
        }
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            String sql = "INSERT INTO qq_key_customer_issues " +
                    "(key_customer_id, uid, company_name, group_number, group_name, summary_date, issue_title, issue_description, priority, issue_status, source_summary_json, handled_by, handled_at, remark, created_at, updated_at) " +
                    "SELECT id, ?, '', ?, ?, ?, ?, ?, ?, 'follow_up', ?, '', '1970-01-01 00:00:00', '', NOW(), NOW() " +
                    "FROM qq_key_customers WHERE uid = ? AND customer_status = 'active' " +
                    "ON DUPLICATE KEY UPDATE group_name = VALUES(group_name), issue_description = VALUES(issue_description), priority = VALUES(priority), source_summary_json = VALUES(source_summary_json), updated_at = NOW()";
            pstmt = conn.prepareStatement(sql);
            for (Map.Entry<String, List<Map<String, Object>>> entry : summariesByUid.entrySet()) {
                String uid = entry.getKey();
                List<Map<String, Object>> summaries = entry.getValue();
                if (summaries == null) {
                    continue;
                }
                for (Map<String, Object> summary : summaries) {
                    String groupNumber = stringValue(summary.get("group_number"));
                    String groupName = stringValue(summary.get("group_name"));
                    String summaryDate = dateValue(summary.get("summary_date"));
                    JSONArray issues = parseJsonArray(stringValue(summary.get("issues")));
                    for (int i = 0; i < issues.size(); i++) {
                        JSONObject issue = issues.optJSONObject(i);
                        if (issue == null) {
                            continue;
                        }
                        String title = issue.optString("title", "").trim();
                        if (title.length() == 0) {
                            continue;
                        }
                        pstmt.setString(1, uid);
                        pstmt.setString(2, groupNumber);
                        pstmt.setString(3, groupName);
                        pstmt.setString(4, summaryDate);
                        pstmt.setString(5, title);
                        pstmt.setString(6, issue.optString("description", ""));
                        pstmt.setString(7, issue.optString("priority", ""));
                        pstmt.setString(8, issue.toString());
                        pstmt.setString(9, uid);
                        pstmt.addBatch();
                    }
                }
            }
            pstmt.executeBatch();
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    private Map<String, List<Map<String, Object>>> getStoredKeyCustomerIssues(String startDay,
                                                                               String endDay,
                                                                               List<String> uids) throws Exception {
        Map<String, List<Map<String, Object>>> issuesByUid = new HashMap<String, List<Map<String, Object>>>();
        if (uids == null || uids.size() == 0) {
            return issuesByUid;
        }
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT id, key_customer_id, uid, company_name, group_number, group_name, summary_date, ");
            sql.append("issue_title, issue_description, priority, issue_status, source_summary_json, handled_by, handled_at, remark ");
            sql.append("FROM qq_key_customer_issues WHERE DATE(summary_date) >= ? AND DATE(summary_date) <= ? ");
            appendUidFilter(sql, uids);
            sql.append("ORDER BY summary_date DESC, id DESC");

            List<Object> params = new ArrayList<Object>();
            params.add(startDay);
            params.add(endDay);
            for (String uid : uids) {
                params.add(uid);
            }
            rs = query(sql.toString(), params.toArray(), conn, pstmt);
            while (rs.next()) {
                String uid = rs.getString("uid");
                if (!issuesByUid.containsKey(uid)) {
                    issuesByUid.put(uid, new ArrayList<Map<String, Object>>());
                }
                Map<String, Object> issue = new HashMap<String, Object>();
                issue.put("id", rs.getLong("id"));
                issue.put("key_customer_id", rs.getLong("key_customer_id"));
                issue.put("uid", uid);
                issue.put("company_name", rs.getString("company_name"));
                issue.put("group_number", rs.getString("group_number"));
                issue.put("group_name", rs.getString("group_name"));
                issue.put("summary_date", rs.getString("summary_date"));
                issue.put("title", rs.getString("issue_title"));
                issue.put("description", rs.getString("issue_description"));
                issue.put("priority", rs.getString("priority"));
                issue.put("issue_status", rs.getString("issue_status"));
                issue.put("source_summary_json", rs.getString("source_summary_json"));
                issue.put("handled_by", rs.getString("handled_by"));
                issue.put("handled_at", rs.getString("handled_at"));
                issue.put("remark", rs.getString("remark"));
                issuesByUid.get(uid).add(issue);
            }
            return issuesByUid;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public void updateKeyCustomerIssueStatus(long issueId, String issueStatus, String handledBy, String remark) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "UPDATE qq_key_customer_issues SET issue_status = ?, handled_by = ?, handled_at = ?, remark = ?, updated_at = NOW() WHERE id = ?";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, issueStatus);
            pstmt.setString(2, handledBy == null ? "" : handledBy);
            pstmt.setString(3, "resolved".equals(issueStatus) ? LocalDateTime.now(ZoneId.of("+8")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : "1970-01-01 00:00:00");
            pstmt.setString(4, remark == null ? "" : remark);
            pstmt.setLong(5, issueId);
            pstmt.executeUpdate();
        } catch (Exception e) {
            throw e;
        } finally {
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public void updateKeyCustomerIssue(long issueId,
                                       String summaryDate,
                                       String title,
                                       String description,
                                       String priority,
                                       String issueStatus,
                                       String sourceSummaryJson,
                                       String handledBy,
                                       String handledAt,
                                       String remark) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "UPDATE qq_key_customer_issues SET summary_date = ?, issue_title = ?, issue_description = ?, priority = ?, issue_status = ?, source_summary_json = ?, handled_by = ?, handled_at = ?, remark = ?, updated_at = NOW() WHERE id = ?";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, summaryDate == null || summaryDate.trim().length() == 0 ? LocalDate.now(ZoneId.of("+8")).toString() : summaryDate.trim());
            pstmt.setString(2, title == null ? "" : title.trim());
            pstmt.setString(3, description == null ? "" : description.trim());
            pstmt.setString(4, priority == null || priority.trim().length() == 0 ? "medium" : priority.trim());
            String normalizedStatus = issueStatus == null || issueStatus.trim().length() == 0 ? "follow_up" : issueStatus.trim();
            String handledAtValue = "resolved".equals(normalizedStatus)
                    ? (handledAt == null || handledAt.trim().length() == 0 ? LocalDateTime.now(ZoneId.of("+8")).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) : handledAt.trim())
                    : "1970-01-01 00:00:00";
            pstmt.setString(5, normalizedStatus);
            pstmt.setString(6, sourceSummaryJson == null || sourceSummaryJson.trim().length() == 0 ? "{}" : sourceSummaryJson.trim());
            pstmt.setString(7, handledBy == null ? "" : handledBy.trim());
            pstmt.setString(8, handledAtValue);
            pstmt.setString(9, remark == null ? "" : remark.trim());
            pstmt.setLong(10, issueId);
            pstmt.executeUpdate();
        } catch (Exception e) {
            throw e;
        } finally {
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public void deleteKeyCustomerIssue(long issueId) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "DELETE FROM qq_key_customer_issues WHERE id = ?";
            pstmt = conn.prepareStatement(sql);
            pstmt.setLong(1, issueId);
            pstmt.executeUpdate();
        } catch (Exception e) {
            throw e;
        } finally {
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public long addKeyCustomerIssue(String uid,
                                    String groupNumber,
                                    String groupName,
                                    String summaryDate,
                                    String title,
                                    String description,
                                    String priority,
                                    String sourceSummaryJson) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            String customerSql = "SELECT id FROM qq_key_customers WHERE uid = ? AND customer_status = 'active' ORDER BY id DESC LIMIT 1";
            pstmt = conn.prepareStatement(customerSql);
            pstmt.setString(1, uid);
            rs = pstmt.executeQuery();
            if (!rs.next()) {
                throw new IllegalArgumentException("active key customer not found");
            }
            long keyCustomerId = rs.getLong("id");
            rs.close();
            pstmt.close();
            rs = null;
            pstmt = null;

            String sql = "INSERT INTO qq_key_customer_issues " +
                    "(key_customer_id, uid, company_name, group_number, group_name, summary_date, issue_title, issue_description, priority, issue_status, source_summary_json, handled_by, handled_at, remark, created_at, updated_at) " +
                    "VALUES (?, ?, '', ?, ?, ?, ?, ?, ?, 'follow_up', ?, '', '1970-01-01 00:00:00', '', NOW(), NOW())";
            pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            pstmt.setLong(1, keyCustomerId);
            pstmt.setString(2, uid);
            pstmt.setString(3, groupNumber == null ? "" : groupNumber);
            pstmt.setString(4, groupName == null ? "" : groupName);
            pstmt.setString(5, summaryDate == null || summaryDate.length() == 0 ? LocalDate.now(ZoneId.of("+8")).toString() : summaryDate);
            pstmt.setString(6, title == null ? "" : title);
            pstmt.setString(7, description == null ? "" : description);
            pstmt.setString(8, priority == null || priority.length() == 0 ? "medium" : priority);
            String sourceJson = sourceSummaryJson == null || sourceSummaryJson.trim().length() == 0 ? "{}" : sourceSummaryJson;
            pstmt.setString(9, sourceJson);
            pstmt.executeUpdate();
            rs = pstmt.getGeneratedKeys();
            return rs.next() ? rs.getLong(1) : 0L;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public List<Map<String, Object>> getKeyCustomerChatRecords(String groupNumber, String day) throws Exception {
        List<Map<String, Object>> records = new ArrayList<Map<String, Object>>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            String sql = "SELECT A.id, A.group_number, A.sender_number, A.display_name, A.nick_name, A.content, " +
                    "A.created_at, A.send_time, B.name AS group_name, CASE WHEN U.fullname IS NOT NULL THEN 1 ELSE 0 END AS is_inner " +
                    "FROM qq_messages A " +
                    "LEFT JOIN qq_groups B ON A.group_number = B.qq " +
                    "LEFT JOIN users U ON A.nick_name = U.fullname " +
                    "WHERE A.group_number = ? AND DATE(A.send_time) = ? " +
                    "ORDER BY A.send_time ASC, A.id ASC";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, groupNumber);
            pstmt.setString(2, day);
            rs = pstmt.executeQuery();
            while (rs.next()) {
                Map<String, Object> record = new HashMap<String, Object>();
                record.put("id", rs.getString("id"));
                record.put("group_number", rs.getString("group_number"));
                record.put("group_name", rs.getString("group_name"));
                record.put("sender_number", rs.getString("sender_number"));
                record.put("display_name", rs.getString("display_name"));
                record.put("nick_name", rs.getString("nick_name"));
                record.put("content", rs.getString("content"));
                record.put("created_at", rs.getString("created_at"));
                record.put("send_time", rs.getString("send_time"));
                record.put("is_inner", rs.getInt("is_inner"));
                records.add(record);
            }
            return records;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public List<Map<String, Object>> getChatRecordsByUidAndDateRange(String uid, String startDay, String endDay) throws Exception {
        return getChatRecordsByTimeRange(uid, startDay, endDay);
    }

    /**
     * 按起止时间拉取聊天记录。uid 为空时查全部群；startAt/endExclusive 为 yyyy-MM-dd HH:mm:ss，左闭右开。
     */
    public List<Map<String, Object>> getChatRecordsByTimeRange(String uid, String startAt, String endExclusive) throws Exception {
        List<Map<String, Object>> records = new ArrayList<Map<String, Object>>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            boolean filterUid = uid != null && uid.trim().length() > 0;
            String join = filterUid
                    ? "INNER JOIN qq_groups B ON A.group_number = B.qq "
                    : "LEFT JOIN qq_groups B ON A.group_number = B.qq ";
            String sql = "SELECT A.id, A.group_number, A.sender_number, A.display_name, A.nick_name, A.content, "
                    + "A.created_at, A.send_time, B.name AS group_name, B.uid AS uid, "
                    + "CASE WHEN U.fullname IS NOT NULL THEN 1 ELSE 0 END AS is_inner "
                    + "FROM qq_messages A "
                    + join
                    + "LEFT JOIN users U ON A.nick_name = U.fullname "
                    + "WHERE A.send_time >= ? AND A.send_time < ? ";
            if (filterUid) {
                sql += "AND B.uid = ? ";
            }
            sql += "ORDER BY IFNULL(B.name, A.group_number) ASC, A.send_time ASC, A.id ASC";
            pstmt = conn.prepareStatement(sql);
            pstmt.setString(1, startAt);
            pstmt.setString(2, endExclusive);
            if (filterUid) {
                pstmt.setString(3, uid.trim());
            }
            rs = pstmt.executeQuery();
            while (rs.next()) {
                Map<String, Object> record = new LinkedHashMap<String, Object>();
                record.put("id", rs.getString("id"));
                record.put("uid", rs.getString("uid") == null ? "" : rs.getString("uid"));
                record.put("group_number", rs.getString("group_number"));
                record.put("group_name", rs.getString("group_name") == null ? "" : rs.getString("group_name"));
                record.put("sender_number", rs.getString("sender_number"));
                record.put("display_name", rs.getString("display_name"));
                record.put("nick_name", rs.getString("nick_name"));
                record.put("content", rs.getString("content"));
                record.put("created_at", rs.getString("created_at"));
                record.put("send_time", rs.getString("send_time"));
                record.put("is_inner", rs.getInt("is_inner"));
                records.add(record);
            }
            return records;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    private JSONArray parseJsonArray(String value) {
        if (value == null || value.trim().length() == 0) {
            return new JSONArray();
        }
        try {
            return JSONArray.fromObject(value);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private String stringValue(Object value) {
        if (value == null) {
            return "";
        }
        String s = String.valueOf(value);
        return "null".equals(s) ? "" : s;
    }

    private String dateValue(Object value) {
        String s = stringValue(value);
        return s.length() >= 10 ? s.substring(0, 10) : "1970-01-01";
    }

    private Map<String, String> getSalesByUids(List<String> uids) throws Exception {
        Map<String, String> salesByUid = new HashMap<String, String>();
        if (uids == null || uids.size() == 0) {
            return salesByUid;
        }
        for (String uid : uids) {
            if (uid == null || uid.trim().length() == 0) {
                continue;
            }
            String sale = "";
            try {
                sale = TicketController.getSalesByUid(uid);
            } catch (Exception ignored) {
                sale = "";
            }
            salesByUid.put(uid, sale == null ? "" : sale);
        }
        return salesByUid;
    }

    private String getLatestCustomerLevelSnapshotDay(String startDay,
                                                     String endDay,
                                                     List<String> tamUids,
                                                     String level) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT MAX(snapshot_day) AS snapshot_day ");
            sql.append("FROM monthly_rank_snapshot ");
            sql.append("WHERE snapshot_day >= ? AND snapshot_day <= ? ");
            appendLevelFilter(sql, level);
            appendUidFilter(sql, tamUids);

            List<Object> params = new ArrayList<Object>();
            params.add(startDay);
            params.add(endDay);
            for (String uid : tamUids) {
                params.add(uid);
            }

            rs = query(sql.toString(), params.toArray(), conn, pstmt);
            if (rs.next()) {
                String day = rs.getString("snapshot_day");
                return day == null ? "" : day;
            }
            return "";
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    private Map<String, List<Map<String, Object>>> getGroupsByUids(List<String> uids) throws Exception {
        Map<String, List<Map<String, Object>>> groupsByUid = new HashMap<String, List<Map<String, Object>>>();
        if (uids == null || uids.size() == 0) {
            return groupsByUid;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT uid, qq AS group_number, name AS group_name ");
            sql.append("FROM qq_groups ");
            sql.append("WHERE qq IS NOT NULL AND qq <> '' AND uid IN (");
            for (int i = 0; i < uids.size(); i++) {
                if (i > 0) {
                    sql.append(",");
                }
                sql.append("?");
            }
            sql.append(") ORDER BY uid, name");

            pstmt = conn.prepareStatement(sql.toString());
            for (int i = 0; i < uids.size(); i++) {
                pstmt.setString(i + 1, uids.get(i));
            }
            rs = pstmt.executeQuery();
            while (rs.next()) {
                String uid = rs.getString("uid");
                if (!groupsByUid.containsKey(uid)) {
                    groupsByUid.put(uid, new ArrayList<Map<String, Object>>());
                }
                Map<String, Object> group = new HashMap<String, Object>();
                group.put("group_number", rs.getString("group_number"));
                group.put("group_name", rs.getString("group_name"));
                groupsByUid.get(uid).add(group);
            }
            return groupsByUid;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    private Map<String, Map<String, Object>> getManagersByUids(List<String> uids) throws Exception {
        Map<String, Map<String, Object>> managersByUid = new HashMap<String, Map<String, Object>>();
        if (uids == null || uids.size() == 0) {
            return managersByUid;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("SELECT uid, username, level FROM developer_managers WHERE uid IN (");
            for (int i = 0; i < uids.size(); i++) {
                if (i > 0) {
                    sql.append(",");
                }
                sql.append("?");
            }
            sql.append(") ORDER BY uid, level");

            pstmt = conn.prepareStatement(sql.toString());
            for (int i = 0; i < uids.size(); i++) {
                pstmt.setString(i + 1, uids.get(i));
            }
            rs = pstmt.executeQuery();
            while (rs.next()) {
                String uid = rs.getString("uid");
                String managerLevel = rs.getString("level");
                if (!managersByUid.containsKey(uid)) {
                    Map<String, Object> manager = new HashMap<String, Object>();
                    manager.put("main_tam", "");
                    manager.put("backup_tam", "");
                    managersByUid.put(uid, manager);
                }
                if ("1".equals(managerLevel)) {
                    managersByUid.get(uid).put("main_tam", rs.getString("username"));
                } else if ("2".equals(managerLevel)) {
                    managersByUid.get(uid).put("backup_tam", rs.getString("username"));
                }
            }
            return managersByUid;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }

    public void updateCustomerManagers(String uid, String mainTam, String backupTam) throws Exception {
        Connection conn = null;
        try {
            conn = getMarsConnection();
            conn.setAutoCommit(false);
            replaceCustomerManagers(conn, uid, mainTam, backupTam);
            conn.commit();
        } catch (Exception e) {
            if (conn != null) { try { conn.rollback(); } catch (Exception ignored) {} }
            throw e;
        } finally {
            if (conn != null) { conn.close(); }
        }
    }

    private void replaceCustomerManagers(Connection conn, String uid, String mainTam, String backupTam) throws Exception {
        String mainValue = mainTam == null ? "" : mainTam.trim();
        String backupValue = backupTam == null ? "" : backupTam.trim();

        deleteCustomerManagerRows(conn, uid, mainValue, backupValue);
        insertCustomerManager(conn, uid, "1", mainValue);
        insertCustomerManager(conn, uid, "2", backupValue);
    }

    private void deleteCustomerManagerRows(Connection conn, String uid, String mainTam, String backupTam) throws Exception {
        PreparedStatement pstmt = null;
        try {
            if (mainTam.length() > 0 && backupTam.length() > 0) {
                String deleteSql = "DELETE FROM developer_managers WHERE uid = ? AND (level IN (1, 2) OR username IN (?, ?))";
                pstmt = conn.prepareStatement(deleteSql);
                pstmt.setString(1, uid);
                pstmt.setString(2, mainTam);
                pstmt.setString(3, backupTam);
            } else if (mainTam.length() > 0 || backupTam.length() > 0) {
                String deleteSql = "DELETE FROM developer_managers WHERE uid = ? AND (level IN (1, 2) OR username = ?)";
                pstmt = conn.prepareStatement(deleteSql);
                pstmt.setString(1, uid);
                pstmt.setString(2, mainTam.length() > 0 ? mainTam : backupTam);
            } else {
                String deleteSql = "DELETE FROM developer_managers WHERE uid = ? AND level IN (1, 2)";
                pstmt = conn.prepareStatement(deleteSql);
                pstmt.setString(1, uid);
            }
            pstmt.executeUpdate();
        } finally {
            if (pstmt != null) { pstmt.close(); }
        }
    }

    private void insertCustomerManager(Connection conn, String uid, String level, String username) throws Exception {
        if (username.length() == 0) {
            return;
        }
        PreparedStatement pstmt = null;
        try {
            String insertSql = "INSERT INTO developer_managers(uid, username, level, created_at, updated_at) VALUES (?, ?, ?, NOW(), NOW())";
            pstmt = conn.prepareStatement(insertSql);
            pstmt.setString(1, uid);
            pstmt.setString(2, username);
            pstmt.setString(3, level);
            pstmt.executeUpdate();
        } finally {
            if (pstmt != null) { pstmt.close(); }
        }
    }

    private void appendLevelFilter(StringBuilder sql, String level) {
        appendLevelFilter(sql, level, "");
    }

    private boolean isAllCustomerLevel(String level) {
        return level != null && "all".equalsIgnoreCase(level.trim());
    }

    private void appendLevelFilter(StringBuilder sql, String level, String alias) {
        String prefix = alias == null || alias.length() == 0 ? "" : alias + ".";
        if (isAllCustomerLevel(level)) {
            return;
        }
        if ("L6+".equalsIgnoreCase(level)) {
            sql.append("AND ").append(prefix).append("`level` IN ('L6','L7','L8','L9','L10') ");
        } else if ("L6".equals(level) || "L7".equals(level) || "L8".equals(level) ||
                "L9".equals(level) || "L10".equals(level)) {
            sql.append("AND ").append(prefix).append("`level` = '").append(level).append("' ");
        } else {
            sql.append("AND 1 = 0 ");
        }
    }

    private void appendUidFilter(StringBuilder sql, List<String> uids) {
        appendUidFilter(sql, uids, "");
    }

    private void appendUidFilter(StringBuilder sql, List<String> uids, String alias) {
        if (uids == null || uids.size() == 0) {
            return;
        }
        String prefix = alias == null || alias.length() == 0 ? "" : alias + ".";
        sql.append("AND ").append(prefix).append("uid IN (");
        for (int i = 0; i < uids.size(); i++) {
            if (i > 0) {
                sql.append(",");
            }
            sql.append("?");
        }
        sql.append(") ");
    }

    private List<String> getDeveloperManagerUids(String tamUsername) throws Exception {
        List<String> uids = new ArrayList<String>();
        if (tamUsername == null || tamUsername.trim().isEmpty()) {
            return uids;
        }

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            String sql = "SELECT DISTINCT uid FROM developer_managers WHERE username = ? AND level = 1";
            Object[] params = {tamUsername.trim()};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                String uid = rs.getString("uid");
                if (uid != null && !uid.trim().isEmpty()) {
                    uids.add(uid);
                }
            }
            return uids;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }
}
