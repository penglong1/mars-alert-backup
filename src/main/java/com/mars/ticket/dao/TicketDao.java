package com.mars.ticket.dao;

import com.mars.duty.service.DutyService;
import com.mars.ticket.entity.*;
import com.mars.util.BaseDao;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class TicketDao extends BaseDao {

    @Autowired
    private DutyService dutyService;

    public List<Ticket> getAllTickets() throws Exception {
        List<Ticket> tickets = new ArrayList<Ticket>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "select avgRespTime,ticket_id,type,groupname,description,principal,recorder,status,onduty_status,reason_label, from_unixtime(last_notice_ts) as last_notice ,period,from_unixtime(createdate_ts) as createdate,from_unixtime(finishdate_ts) as finishdate,uid ,requirements_classification,product from ticket where  activefl = 0  ";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                Ticket ticket = new Ticket();
                ticket.setTicket_id(rs.getString("ticket_id"));
                ticket.setType(rs.getString("type"));
                ticket.setGroupname(rs.getString("groupname"));
                ticket.setDescription(rs.getString("description"));
                ticket.setPrincipal(rs.getString("principal"));
                ticket.setRecorder(rs.getString("recorder"));
                ticket.setStatus(rs.getString("status"));
                ticket.setOnduty_status(rs.getString("onduty_status"));
                //ticket.setLast_notice_date(rs.getString("last_notice"));
                ticket.setPeriod(rs.getString("period"));
                ticket.setCreatedate(rs.getString("createdate"));
                ticket.setFinishdate(rs.getString("finishdate"));
                ticket.setUid(rs.getString("uid"));
                ticket.setReason_label(rs.getString("reason_label"));
                ticket.setProduct(rs.getString("product"));
                ticket.setAvgRespTime(rs.getString("avgRespTime"));
                ticket.setRequirements_classification(rs.getString("requirements_classification"));
                tickets.add(ticket);
            }
            return tickets;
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

    public List<Ticket> getAllOpenTickets() throws Exception {
        List<Ticket> tickets = new ArrayList<Ticket>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "select avgRespTime,ticket_id,type,groupname,description,principal,recorder,status,onduty_status,reason_label, from_unixtime(last_notice_ts) as last_notice ,period,from_unixtime(createdate_ts) as createdate,from_unixtime(finishdate_ts) as finishdate,uid ,requirements_classification,product from ticket where  activefl = 0 and status='0'";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                Ticket ticket = new Ticket();
                ticket.setTicket_id(rs.getString("ticket_id"));
                ticket.setType(rs.getString("type"));
                ticket.setGroupname(rs.getString("groupname"));
                ticket.setDescription(rs.getString("description"));
                ticket.setPrincipal(rs.getString("principal"));
                ticket.setRecorder(rs.getString("recorder"));
                ticket.setStatus(rs.getString("status"));
                ticket.setOnduty_status(rs.getString("onduty_status"));
                //ticket.setLast_notice_date(rs.getString("last_notice"));
                ticket.setPeriod(rs.getString("period"));
                ticket.setCreatedate(rs.getString("createdate"));
                ticket.setFinishdate(rs.getString("finishdate"));
                ticket.setUid(rs.getString("uid"));
                ticket.setReason_label(rs.getString("reason_label"));
                ticket.setProduct(rs.getString("product"));
                ticket.setAvgRespTime(rs.getString("avgRespTime"));
                ticket.setRequirements_classification(rs.getString("requirements_classification"));
                tickets.add(ticket);
            }
            return tickets;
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


    public List<String> getRecentMessageInfos()throws Exception{
        List<String> infos = new ArrayList<String>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getMarsConnection();
            Object[] params = {};
            String sql = "select DISTINCT A.group_number,B.uid  from qq_messages A,qq_groups B where A.group_number = B.qq and send_time >= DATE_SUB(NOW(), INTERVAL 5 MINUTE) and CHAR_LENGTH(B.uid) = 10";

            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                String group_number = rs.getString("group_number");
                String uid = rs.getString("uid");

                infos.add(group_number+"@"+uid);
            }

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
        return infos;
    }

    public List<QiniuMessage> getTodayMessageByGroupNumber(String groupnumber)throws Exception{
        List<QiniuMessage> messages = new ArrayList<QiniuMessage>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getMarsConnection();
            Object[] params = {groupnumber};
            String sql = "SELECT A.*, B.name AS groupname, CASE WHEN U.fullname IS NOT NULL THEN 1 ELSE 0 END AS isinner FROM qq_messages A INNER JOIN qq_groups B ON A.group_number = B.qq LEFT JOIN users U ON A.nick_name = U.fullname WHERE A.group_number = ? AND A.send_time >= CURDATE() AND A.send_time < DATE_ADD(CURDATE(), INTERVAL 1 DAY) ORDER BY A.send_time ASC;";

            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                QiniuMessage message = new QiniuMessage();
                message.setGroup_number(rs.getString("group_number"));
                message.setGroupname(rs.getString("groupname"));
                message.setId(rs.getString("id"));
                message.setContent(rs.getString("content"));
                message.setCreated_at(rs.getString("created_at"));
                message.setSend_time(rs.getString("send_time"));
                message.setSender_number(rs.getString("sender_number"));
                message.setDisplay_name(rs.getString("display_name"));
                message.setNick_name(rs.getString("nick_name"));
                message.setIsinner(rs.getString("isinner"));
                messages.add(message);
            }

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
        return messages;
    }


    public List<QiniuMessage> getMessageByGroupNameFromXDay(String groupname,String day)throws Exception{
        List<QiniuMessage> messages = new ArrayList<QiniuMessage>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getMarsConnection();
            Object[] params = {groupname,day};
            String sql = "SELECT A.*, B.name AS groupname, CASE WHEN U.fullname IS NOT NULL THEN 1 ELSE 0 END AS isinner FROM qq_messages A INNER JOIN qq_groups B ON A.group_number = B.qq LEFT JOIN users U ON A.nick_name = U.fullname WHERE B.name LIKE CONCAT('%', ?, '%') AND A.send_time >= ? ORDER BY A.send_time ASC;";

            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                QiniuMessage message = new QiniuMessage();
                message.setGroup_number(rs.getString("group_number"));
                message.setGroupname(rs.getString("groupname"));
                message.setId(rs.getString("id"));
                message.setContent(rs.getString("content"));
                message.setCreated_at(rs.getString("created_at"));
                message.setSend_time(rs.getString("send_time"));
                message.setSender_number(rs.getString("sender_number"));
                message.setDisplay_name(rs.getString("display_name"));
                message.setNick_name(rs.getString("nick_name"));
                message.setIsinner(rs.getString("isinner"));
                messages.add(message);
            }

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
        return messages;
    }


    public List<Ticket> getTickets(int page, String labelName, String ticket_id, String type, String description, String startdate, String enddate,
                                   String principal, String uid, String status, String onduty_status, String orderby) throws Exception {

        List<Ticket> tickets = new ArrayList<Ticket>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT avgRespTime,ticket_id,type,groupname,description,principal,recorder,status,onduty_status,reason_label, from_unixtime(last_notice_ts) as last_notice ,period,from_unixtime(createdate_ts) as createdate,from_unixtime(finishdate_ts) as finishdate,uid,product,requirements_classification from ticket ";
            sql += "where ticket_id like CONCAT('%',?,'%') and description like CONCAT('%',?,'%') ";

            if (labelName != null && !labelName.isEmpty()) {
                sql += "and reason_label = ?";
            }

            if (!"".equals(startdate) && !"".equals(enddate)) {
                sql += " and createdate_ts >= unix_timestamp(str_to_date(?, '%Y-%m-%d %H:%i:%S')) and createdate_ts <= unix_timestamp(str_to_date(?, '%Y-%m-%d %H:%i:%S'))";
            }
            sql += " and principal like CONCAT('%',?,'%') and uid like CONCAT('%',?,'%') and status like CONCAT('%',?,'%') and onduty_status like CONCAT('%',?,'%') and type like CONCAT('%',?,'%') and activefl = 0 order by " + orderby;
            if (page >= 0) {
                sql += " limit ?,15";
                if (!"".equals(startdate) && !"".equals(enddate)) {
                    Object[] params = {ticket_id, description, startdate, enddate, principal, uid, status, onduty_status, type, page};

                    if (labelName != null && !labelName.isEmpty()) {
                        params = insertLabelNameParam(params, labelName);
                    }

                    rs = query(sql, params, conn, pstmt);
                } else {
                    Object[] params = {ticket_id, description, principal, uid, status, onduty_status, type, page};

                    if (labelName != null && !labelName.isEmpty()) {
                        params = insertLabelNameParam(params, labelName);
                    }

                    rs = query(sql, params, conn, pstmt);
                }


            } else {
                if (!"".equals(startdate) && !"".equals(enddate)) {
                    Object[] params = {ticket_id, description, startdate, enddate, principal, uid, status, onduty_status, type};

                    if (labelName != null && !labelName.isEmpty()) {
                        params = insertLabelNameParam(params, labelName);
                    }

                    rs = query(sql, params, conn, pstmt);
                } else {
                    Object[] params = {ticket_id, description, principal, uid, status, onduty_status, type};

                    if (labelName != null && !labelName.isEmpty()) {
                        params = insertLabelNameParam(params, labelName);
                    }

                    rs = query(sql, params, conn, pstmt);
                }

            }

            while (rs.next()) {
                Ticket ticket = new Ticket();
                ticket.setTicket_id(rs.getString("ticket_id"));
                ticket.setType(rs.getString("type"));
                ticket.setGroupname(rs.getString("groupname"));
                ticket.setDescription(rs.getString("description"));
                ticket.setPrincipal(rs.getString("principal"));
                ticket.setRecorder(rs.getString("recorder"));
                ticket.setStatus(rs.getString("status"));
                ticket.setOnduty_status(rs.getString("onduty_status"));
                ticket.setLast_notice_date(rs.getString("last_notice"));
                ticket.setPeriod(rs.getString("period"));
                ticket.setCreatedate(rs.getString("createdate"));
                ticket.setFinishdate(rs.getString("finishdate"));
                ticket.setUid(rs.getString("uid"));
                ticket.setReason_label(rs.getString("reason_label"));
                ticket.setProduct(rs.getString("product"));
                ticket.setAvgRespTime(rs.getString("avgRespTime"));
                ticket.setRequirements_classification(rs.getString("requirements_classification"));
                tickets.add(ticket);
            }
            return tickets;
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

    public Object[] insertLabelNameParam(Object[] params, String labelName) {
        // 创建新数组，长度增加1
        Object[] newParams = new Object[params.length + 1];

        // 复制插入点前的元素
        System.arraycopy(params, 0, newParams, 0, 2);

        // 插入 labelName
        newParams[2] = labelName;

        // 复制插入点后的元素
        System.arraycopy(params, 2, newParams, 3, params.length - 2);

        // 使用新数组替换原数组
        return newParams;
    }


    public Map<String, Integer> getTicketsCountForDays(String starttime_ts, String endtime_ts) throws Exception {
        Map<String, Integer> result = new HashMap<String, Integer>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "select CONCAT(status,'-',FROM_UNIXTIME(createdate_ts,'%Y-%m-%d')) as judgement,count(1) as ct from ticket where createdate_ts>= unix_timestamp(str_to_date('" + starttime_ts + " 00:00:00' , '%Y-%m-%d %H:%i:%S')) and createdate_ts <= unix_timestamp(str_to_date('" + endtime_ts + " 00:00:00' , '%Y-%m-%d %H:%i:%S')) and activefl = '0' group by judgement";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                result.put(rs.getString("judgement"), rs.getInt("ct"));
            }

            return result;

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

    public Map<String, Integer> getUnfinishedTickets() throws Exception {
        Map<String, Integer> result = new HashMap<String, Integer>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "select principal,count(1) as ct from ticket where status = '0' and activefl = '0' GROUP BY principal";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                result.put(rs.getString("principal"), rs.getInt("ct"));
            }

            return result;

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


    public double getNDaysUnfininshedTicketsRateByTimeRange(String date, int days, String principal) throws Exception {
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        double result = 0.0;
        try {
            conn = getConnection();
            String sql = "  SELECT '" + date + "' as date,SUM(CASE WHEN (status = 1 AND (finishdate_ts - createdate_ts) > " + days * 86400 + " AND activefl = '0') OR (status = 0 AND (UNIX_TIMESTAMP() - createdate_ts) > " + days * 86400 + " AND activefl = '0') THEN 1 ELSE 0 END) / COUNT(*) AS rate FROM  ticket  where  principal like '%" + principal + "%' and createdate_ts < unix_timestamp(str_to_date('" + date + " 23:59:59', '%Y-%m-%d %H:%i:%S'));\n";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                result = rs.getDouble("rate");
            }

            return result;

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

    public List<EntityForTicketsCountByDateAndPrincipal> getTicketsCountByDateAndPrincipal(String starttime_ts, String endtime_ts) throws Exception {
        List<EntityForTicketsCountByDateAndPrincipal> result = new ArrayList<EntityForTicketsCountByDateAndPrincipal>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "select FROM_UNIXTIME(createdate_ts,'%Y-%m-%d') as date,principal,count(1) as ct from ticket where  activefl = '0' and createdate_ts>= unix_timestamp(str_to_date('" + starttime_ts + " 00:00:00' , '%Y-%m-%d %H:%i:%S')) and createdate_ts <= unix_timestamp(str_to_date('" + endtime_ts + " 00:00:00' , '%Y-%m-%d %H:%i:%S')) and activefl = '0' group by date ,principal";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                EntityForTicketsCountByDateAndPrincipal entity = new EntityForTicketsCountByDateAndPrincipal();
                entity.setCt(rs.getInt("ct"));
                entity.setDate(rs.getString("date"));
                entity.setPrincipal(rs.getString("principal"));
                result.add(entity);
            }

            return result;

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


    public List<Ticket> getOutPeriodTickets() throws Exception {

        List<Ticket> tickets = new ArrayList<Ticket>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT avgRespTime,ticket_id,type,groupname,description,principal,recorder,status,onduty_status,from_unixtime(last_notice_ts) as last_notice ,period,from_unixtime(createdate_ts) as createdate,from_unixtime(finishdate_ts) as finishdate,uid from ticket where (last_notice_ts + (period*60)) <= unix_timestamp(now()) and period <> 0 and activefl = 0 and status = 0";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                Ticket ticket = new Ticket();
                ticket.setTicket_id(rs.getString("ticket_id"));
                ticket.setType(rs.getString("type"));
                ticket.setGroupname(rs.getString("groupname"));
                ticket.setDescription(rs.getString("description"));
                ticket.setPrincipal(rs.getString("principal"));
                ticket.setRecorder(rs.getString("recorder"));
                ticket.setStatus(rs.getString("status"));
                ticket.setOnduty_status(rs.getString("onduty_status"));
                ticket.setLast_notice_date(rs.getString("last_notice"));
                ticket.setPeriod(rs.getString("period"));
                ticket.setCreatedate(rs.getString("createdate"));
                ticket.setFinishdate(rs.getString("finishdate"));
                ticket.setAvgRespTime(rs.getString("avgRespTime"));
                ticket.setUid(rs.getString("uid"));
                tickets.add(ticket);
            }
            return tickets;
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

    public Tam getTam(String uid) throws Exception {
        Tam tam = new Tam();
        if (uid == null || uid.trim().length() == 0) {
            return tam;
        }
        Map<String, Tam> tams = getTamsByUids(Collections.singletonList(uid.trim()));
        Tam found = tams.get(uid.trim());
        return found == null ? tam : found;
    }

    public Map<String, Tam> getTamsByUids(List<String> uids) throws Exception {
        Map<String, Tam> tams = new HashMap<String, Tam>();
        if (uids == null || uids.isEmpty()) {
            return tams;
        }
        List<String> uniqueUids = new ArrayList<String>();
        Set<String> seen = new HashSet<String>();
        for (String uid : uids) {
            if (uid == null) {
                continue;
            }
            String trimmed = uid.trim();
            if (trimmed.length() == 0 || !seen.add(trimmed)) {
                continue;
            }
            uniqueUids.add(trimmed);
        }
        if (uniqueUids.isEmpty()) {
            return tams;
        }

        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getMarsConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("select uid, username, level from developer_managers where uid in (");
            Object[] params = new Object[uniqueUids.size()];
            for (int i = 0; i < uniqueUids.size(); i++) {
                if (i > 0) {
                    sql.append(",");
                }
                sql.append("?");
                params[i] = uniqueUids.get(i);
            }
            sql.append(") and level in (1, 2)");
            rs = query(sql.toString(), params, conn, pstmt);
            while (rs.next()) {
                String uid = rs.getString("uid");
                Tam tam = tams.get(uid);
                if (tam == null) {
                    tam = new Tam();
                    tams.put(uid, tam);
                }
                String level = rs.getString("level");
                if ("1".equals(level)) {
                    tam.setTam(rs.getString("username"));
                } else if ("2".equals(level)) {
                    tam.setTamB(rs.getString("username"));
                }
            }
            return tams;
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

    public Tam getAllTams(String uid) throws Exception {
        Object[] params = {uid};
        Tam tam = new Tam();

        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getMarsConnection();
            String sql = "select username from developer_managers where uid = ?";
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                if ("".equals(tam.getTam())) {
                    tam.setTam(rs.getString("username"));
                } else {
                    tam.setTamB(rs.getString("username"));
                }
            }
            return tam;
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


    public List<String> getTicketsLabelsData(String filter) throws Exception {
        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;
        List<String> reason_labels = null;

        try {
            reason_labels = new ArrayList<String>();
            conn = getMarsConnection();
            String sql = "SELECT name from reason_labels where name like  CONCAT('%',?,'%')";
            Object[] params = {filter};
            rs = query(
                    sql, params, conn, pstmt);

            while (rs.next()) {
                reason_labels.add(rs.getString("name"));
            }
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
        return reason_labels;
    }

    public int getTicketsCount(String ticket_id, String labelName, String type, String description, String startdate, String enddate,
                               String principal, String uid, String status, String onduty_status) throws Exception {
        int total = 0;

        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;

        try {
            conn = getConnection();
            String sql = "SELECT count(1) as countit from ticket ";
            sql += "where ticket_id like CONCAT('%',?,'%') and description like CONCAT('%',?,'%')  ";

            if (labelName != null && !labelName.isEmpty()) {
                sql += "and reason_label = ?";
            }

            if (!"".equals(startdate) && !"".equals(enddate)) {
                sql += " and createdate_ts >= unix_timestamp(str_to_date(?, '%Y-%m-%d %H:%i:%S')) and createdate_ts <= unix_timestamp(str_to_date(?, '%Y-%m-%d %H:%i:%S'))";
            }
            sql += "and principal like CONCAT('%',?,'%') and uid like CONCAT('%',?,'%') and status like CONCAT('%',?,'%') and onduty_status like CONCAT('%',?,'%') and type like CONCAT('%',?,'%') and activefl = 0";


            if (!"".equals(startdate) && !"".equals(enddate)) {
                Object[] params = {ticket_id, description, startdate, enddate, principal, uid, status, onduty_status, type};

                if (labelName != null && !labelName.isEmpty()) {
                    params = insertLabelNameParam(params, labelName);
                }

                rs = query(
                        sql, params, conn, pstmt);
            } else {
                Object[] params = {ticket_id, description, principal, uid, status, onduty_status, type};

                if (labelName != null && !labelName.isEmpty()) {
                    params = insertLabelNameParam(params, labelName);
                }

                rs = query(
                        sql, params, conn, pstmt);
            }

            while (rs.next()) {
                total = rs.getInt("countit");
            }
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

        return total;
    }

    public int insertOrUpdateTam(String iou,String uid,String userid,String level,String oldUserid,String oldLevel) throws SQLException {

        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection();
            conn.setAutoCommit(false);
            String sql = "";
            if(iou.equalsIgnoreCase("insert")){
                String[] params = {uid, userid, level};
                sql = "insert into developer_managers(uid,username,level,created_at,updated_at) values (?,?,?,NOW(),NOW())";
                result = insert(
                        sql,
                        params, conn, pstmt, rs);
            }else{
                String[] params = {userid, level, uid, oldUserid, oldLevel};
                sql = "update developer_managers set username = ?,level = ? where uid = ? and username=? and level=?";
                result = insert(
                        sql,
                        params, conn, pstmt, rs);
            }

            conn.commit();
        } catch (Exception e) {
            result = -1;
            conn.rollback();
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
            return result;
        }
    }


    public int createTicket(String ticket_id, String reason_label, String type, String groupname, String description, String principal, String recorder,
                            String period, String uid,String product,String requirements_classification,String avgRespTime) throws Exception {
        String[] params = {ticket_id, reason_label, type, groupname, description, principal, recorder, uid, period,product,requirements_classification,avgRespTime};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "insert into ticket(ticket_id,reason_label,type,groupname,description,principal,recorder,uid,status,onduty_status,last_notice_ts,period,createdate_ts,finishdate_ts,activefl,product,requirements_classification,avgRespTime) " +
                            "          values(?,?,?,?,?,?,?,?,0,0, unix_timestamp(now()),?, unix_timestamp(now()), unix_timestamp(now()),0,?,?,?)",
                    params, conn, pstmt, rs);
            conn.commit();
        } catch (Exception e) {
            result = -1;
            conn.rollback();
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
            return result;
        }

    }

    public Group getSixMonthsRanks(Group group) throws Exception {

        String uid = "";

        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;

        try {
            conn = getMarsConnection();
            String sql = "select GROUP_CONCAT(rank SEPARATOR ',') as ranks  from (select rank from developer_ranks where uid = ? order by month desc limit 6) A";

            Object[] params = {group.getUid()};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                group.setSix_months_ranks(rs.getString("ranks"));
            }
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

        return group;
    }

    public Group getMessageInfo(String groupnumber) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        Group message = new Group();
        try {
            Object[] params = {groupnumber};
            conn = getConnection();
            String sql = "select * from message where groupnumber = ?";
            rs = query(
                    sql, params, conn, pstmt);
            while (rs.next()) {
                fillMessageFields(message, rs);
            }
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

        if (message.getGroupnumber() == null || message.getGroupnumber().length() == 0) {
            return message;
        }
        Group group = getGroupInfoByGroupNumber(message.getGroupnumber());
        applyMessageFields(group, message);
        return group;
    }

    public List<Group> getNeedAlertGroups(int minutes, boolean isVip) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        List<Group> messages = new ArrayList<Group>();
        List<Group> groups = new ArrayList<Group>();

        try {
            Object[] params = {};
            conn = getConnection();
            String sql = "select * from message where  isInner='0' and unix_timestamp(now())-timestamp>" + minutes * 60 + " and unix_timestamp(now())-timestamp<2400";
            rs = query(
                    sql, params, conn, pstmt);
            while (rs.next()) {
                Group message = new Group();
                fillMessageFields(message, rs);
                messages.add(message);
            }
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

        if (messages.isEmpty()) {
            return groups;
        }

        String[] ondutys = dutyService.getTodayOnDuty();
        logger.info("值班A：" + ondutys[0]);
        logger.info("值班B：" + ondutys[1]);
        Set<String> phoneUsers = new HashSet<String>();
        addIfPresent(phoneUsers, ondutys[0]);
        addIfPresent(phoneUsers, ondutys[1]);

        for (Group message : messages) {
            logger.info("getNeedAlertGroups1");
            Group group = getGroupInfoByGroupNumber(message.getGroupnumber());
            applyMessageFields(group, message);

            logger.info("getNeedAlertGroups2");
            if (ondutys[0] != null && !"".equalsIgnoreCase(ondutys[0])) {
                group.setOndutyA(ondutys[0]);
            }
            if (ondutys[1] != null && !"".equalsIgnoreCase(ondutys[1])) {
                group.setOndutyB(ondutys[1]);
            }
            addIfPresent(phoneUsers, group.getMainTam());
            addIfPresent(phoneUsers, group.getBackupTam());

            if (group.getGroupname() != null && group.getGroupname().indexOf("【s】") >= 0 && isVip) {
                group.setVip(true);
                groups.add(group);
            } else if ((group.getGroupname() == null || group.getGroupname().indexOf("【s】") < 0) && !isVip) {
                group.setVip(false);
                groups.add(group);
            }
        }

        Map<String, String> phones = getPhoneNumbers(new ArrayList<String>(phoneUsers));
        for (Group group : groups) {
            if (group.getOndutyA() != null && !"".equalsIgnoreCase(group.getOndutyA())) {
                group.setOndutyANumber(phoneOrEmpty(phones, group.getOndutyA()));
            }
            if (group.getOndutyB() != null && !"".equalsIgnoreCase(group.getOndutyB())) {
                group.setOndutyBNumber(phoneOrEmpty(phones, group.getOndutyB()));
            }
            if (group.getMainTam() != null && !"".equalsIgnoreCase(group.getMainTam().trim())) {
                group.setMainTamPhone(phoneOrEmpty(phones, group.getMainTam()));
            }
            if (group.getBackupTam() != null && !"".equalsIgnoreCase(group.getBackupTam().trim())) {
                group.setBackupTamPhone(phoneOrEmpty(phones, group.getBackupTam()));
            }
        }
        return groups;
    }

    private void fillMessageFields(Group group, ResultSet rs) throws Exception {
        group.setGroupnumber(rs.getString("groupnumber"));
        group.setSenderNumber(rs.getString("sendernumber"));
        group.setIsInner(rs.getString("isInner"));
        group.setTimestamp(rs.getString("timestamp"));
        group.setMessage(rs.getString("message"));
        group.setLastAlertTimestamp(rs.getString("lastalerttimestamp"));
        group.setCreatedticket(rs.getString("createdticket"));
        group.setOutalerttimestamp(rs.getString("outalerttimestamp"));
    }

    private void applyMessageFields(Group group, Group message) {
        if (group == null || message == null) {
            return;
        }
        group.setSenderNumber(message.getSenderNumber());
        group.setIsInner(message.getIsInner());
        group.setTimestamp(message.getTimestamp());
        group.setMessage(message.getMessage());
        group.setLastAlertTimestamp(message.getLastAlertTimestamp());
        group.setCreatedticket(message.getCreatedticket());
        group.setOutalerttimestamp(message.getOutalerttimestamp());
    }


    public int insertOrUpdateMessage(String groupnumber, String sendernumber, String isInner, String
            timestamp, String message, String createdticket, String lastAlertTimestamp, String outalerttimestamp) throws Exception {
        String[] params = {groupnumber, sendernumber, isInner, timestamp, message, outalerttimestamp, sendernumber, isInner, timestamp, message, createdticket, lastAlertTimestamp, outalerttimestamp};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "insert into message(groupnumber,sendernumber,isInner,timestamp,message,createdticket,lastAlertTimestamp,outalerttimestamp) values(?,?,?,?,?,0,0,?) ON DUPLICATE KEY UPDATE sendernumber=?,isInner = ?,timestamp=?,message=?,createdticket=?,lastAlertTimestamp=?,outalerttimestamp=?",
                    params, conn, pstmt, rs);
            conn.commit();
        } catch (Exception e) {
            result = -1;
            conn.rollback();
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
            return result;
        }
    }


    public int deleteTicket(String ticket_id) throws Exception {
        String[] params = {ticket_id};
        int result = -1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "update ticket set activefl = 1  where ticket_id = ?",
                    params, conn, pstmt, rs);
            conn.commit();
        } catch (Exception e) {
            result = 1;
            conn.rollback();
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
            return result;
        }

    }

    public int updateTicket(String ticket_id, String type, String groupname, String description, String
            principal, String recorder,
                            String period, String uid, String status, String onduty_status, String reason_label,String product,String requirements_classification,String avgRespTime) throws Exception {
        String[] params = {ticket_id};
        int result = 0;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            String sql = "update ticket set";
            if (type != null && !"".equalsIgnoreCase(type)) {
                sql += (" type = '" + type + "', ");
            }
            if (groupname != null && !"".equalsIgnoreCase(groupname)) {
                sql += (" groupname = '" + groupname + "', ");
            }
            if (description != null && !"".equalsIgnoreCase(description)) {
                description = description.replaceAll("'", " ");
                sql += (" description = '" + description + "', ");
            }
            if (principal != null && !"".equalsIgnoreCase(principal)) {
                sql += (" principal = '" + principal + "', ");
            }
            if (recorder != null && !"".equalsIgnoreCase(recorder)) {
                sql += (" recorder = '" + recorder + "', ");
            }
            if (period != null && !"".equalsIgnoreCase(period)) {
                sql += (" period = '" + period + "', last_notice_ts = unix_timestamp(str_to_date(now(), '%Y-%m-%d %H:%i:%S')) , ");
            }
            if (uid != null && !"".equalsIgnoreCase(uid)) {
                sql += (" uid = '" + uid + "', ");
            }
            if (reason_label != null && !"".equalsIgnoreCase(reason_label)) {
                sql += (" reason_label = '" + reason_label + "', ");
            }
            if (product != null && !"".equalsIgnoreCase(product)) {
                sql += (" product = '" + product + "', ");
            }
            if (avgRespTime != null && !"".equalsIgnoreCase(avgRespTime)) {
                sql += (" avgRespTime = '" + avgRespTime + "', ");
            }
            if (requirements_classification != null && !"".equalsIgnoreCase(requirements_classification)) {
                sql += (" requirements_classification = '" + requirements_classification + "', ");
            }
            if (status != null && !"".equalsIgnoreCase(status)) {
                if ("0".equalsIgnoreCase(status)) {
                    sql += (" status = '" + status + "', ");
                } else {
                    sql += (" status = '" + status + "',  finishdate_ts = unix_timestamp(now()), ");
                }
            }


            if (onduty_status != null && !"".equalsIgnoreCase(onduty_status)) {
                sql += (" onduty_status = '" + onduty_status + "', ");
            }

            sql = sql.substring(0, sql.length() - 2);
            sql += " where ticket_id = ?";

            logger.info("sql:" + sql);
            result = update(sql, params, conn, pstmt);
            conn.commit();
        } catch (Exception e) {
            result = -1;
            conn.rollback();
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
            return result;
        }

    }

    public String getUidByGroupId(String groupId) throws Exception {
        String uid = "";

        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;

        try {
            conn = getMarsConnection();
            String sql = "select uid from qq_groups where qq=? ";

            Object[] params = {groupId};
            rs = query(sql, params, conn, pstmt);


            while (rs.next()) {
                uid = rs.getString("uid");
            }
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

        return uid;
    }

    public List<String> getLastWeekTicketSituation() throws Exception {
        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;
        List<String> situation = new ArrayList<>();
        try {
            conn = getConnection();
            String sql = "SELECT principal,COUNT(*) AS total_ticket_count,SUM(CASE WHEN status = '1' THEN 1 ELSE 0 END) AS finished_ticket_count FROM ticket WHERE createdate_ts BETWEEN UNIX_TIMESTAMP(NOW() - INTERVAL 7 DAY) AND UNIX_TIMESTAMP(NOW()) AND activefl = '0' GROUP BY principal ORDER BY total_ticket_count DESC;";

            Object[] params = {};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                String principal = rs.getString("principal");
                String total_ticket_count = rs.getString("total_ticket_count");
                String finished_ticket_count = rs.getString("finished_ticket_count");
                situation.add(principal + "@" + total_ticket_count + "@" + finished_ticket_count);

            }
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

        return situation;
    }

    public Group getGroupInfoByGroupNumber(String groupnumber) throws Exception {
        logger.info("getNeedAlertGroups11");
        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;
        Group group = new Group();
        group.setGroupnumber(groupnumber);
        String uid = "";

        try {
            conn = getMarsConnection();
            Object[] params = {groupnumber};
            rs = query("select uid, name from qq_groups where qq = ?", params, conn, pstmt);
            boolean found = fillGroupFromQqGroups(group, rs);
            if (!found) {
                rs.close();
                rs = query("select uid, name from qq_groups where qq like CONCAT('%', ?, '%')", params, conn, pstmt);
                fillGroupFromQqGroups(group, rs);
            }
            uid = group.getUid() == null ? "" : group.getUid();

            if (uid.length() > 0) {
                rs.close();
                Object[] uidParams = {uid};
                rs = query(
                        "select GROUP_CONCAT(rank SEPARATOR ',') as ranks from (select rank from developer_ranks where uid = ? order by month desc limit 6) A",
                        uidParams, conn, pstmt);
                while (rs.next()) {
                    group.setSix_months_ranks(rs.getString("ranks"));
                }

                rs.close();
                rs = query("select username, level from developer_managers where uid = ? and level in (1, 2)", uidParams, conn, pstmt);
                while (rs.next()) {
                    String level = rs.getString("level");
                    if ("1".equals(level)) {
                        group.setMainTam(rs.getString("username"));
                    } else if ("2".equals(level)) {
                        group.setBackupTam(rs.getString("username"));
                    }
                }
            }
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

        return group;
    }

    private boolean fillGroupFromQqGroups(Group group, ResultSet rs) throws Exception {
        boolean found = false;
        while (rs.next()) {
            found = true;
            String rowUid = rs.getString("uid");
            if (rowUid != null && !"".equalsIgnoreCase(rowUid.trim())) {
                group.setUid(rowUid);
            }
            group.setGroupname(rs.getString("name"));
        }
        return found;
    }

    public String getPhoneNumber(String username) throws Exception {
        if (username == null || username.trim().length() == 0) {
            return "";
        }
        Map<String, String> phones = getPhoneNumbers(Collections.singletonList(username.trim()));
        return phoneOrEmpty(phones, username.trim());
    }

    public Map<String, String> getPhoneNumbers(List<String> usernames) throws Exception {
        Map<String, String> phones = new HashMap<String, String>();
        if (usernames == null || usernames.isEmpty()) {
            return phones;
        }
        List<String> uniqueNames = new ArrayList<String>();
        Set<String> seen = new HashSet<String>();
        for (String username : usernames) {
            if (username == null) {
                continue;
            }
            String trimmed = username.trim();
            if (trimmed.length() == 0 || !seen.add(trimmed)) {
                continue;
            }
            uniqueNames.add(trimmed);
        }
        if (uniqueNames.isEmpty()) {
            return phones;
        }

        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getMarsConnection();
            StringBuilder sql = new StringBuilder();
            sql.append("select username, phone from users where division = '增长产品部' and username in (");
            Object[] params = new Object[uniqueNames.size()];
            for (int i = 0; i < uniqueNames.size(); i++) {
                if (i > 0) {
                    sql.append(",");
                }
                sql.append("?");
                params[i] = uniqueNames.get(i);
            }
            sql.append(")");
            rs = query(sql.toString(), params, conn, pstmt);
            while (rs.next()) {
                phones.put(rs.getString("username"), rs.getString("phone"));
            }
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
        return phones;
    }

    private void addIfPresent(Set<String> values, String value) {
        if (value != null && value.trim().length() > 0) {
            values.add(value.trim());
        }
    }

    private String phoneOrEmpty(Map<String, String> phones, String username) {
        if (username == null || username.trim().length() == 0 || phones == null) {
            return "";
        }
        String phone = phones.get(username.trim());
        return phone == null ? "" : phone;
    }

    public int getCountForUsernameAndNumber(String username, String number) throws Exception {
        int count = 0;

        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;

        try {
            conn = getMarsConnection();
            String sql = "select 1 from users where fullname =? and qqs like CONCAT('%',?,'%') limit 1";

            Object[] params = {username, number};
            rs = query(sql, params, conn, pstmt);

            if (rs.next()) {
                count = 1;
            }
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

        return count;
    }

    public List<Ticket> getTicketsByTimeRange(long startTs, long endTs) throws Exception {
        List<Ticket> tickets = new ArrayList<Ticket>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            String sql = "select ticket_id,type,groupname,description,principal,status,uid,from_unixtime(createdate_ts) as createdate from ticket where activefl = 0 and createdate_ts >= ? and createdate_ts <= ? order by createdate_ts desc";
            Object[] params = {startTs, endTs};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                Ticket ticket = new Ticket();
                ticket.setTicket_id(rs.getString("ticket_id"));
                ticket.setType(rs.getString("type"));
                ticket.setGroupname(rs.getString("groupname"));
                ticket.setDescription(rs.getString("description"));
                ticket.setPrincipal(rs.getString("principal"));
                ticket.setStatus(rs.getString("status"));
                ticket.setUid(rs.getString("uid"));
                ticket.setCreatedate(rs.getString("createdate"));
                tickets.add(ticket);
            }
            return tickets;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) { rs.close(); }
            if (pstmt != null) { pstmt.close(); }
            if (conn != null) { conn.close(); }
        }
    }


}
