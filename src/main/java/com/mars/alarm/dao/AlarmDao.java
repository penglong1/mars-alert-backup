package com.mars.alarm.dao;

import com.mars.alarm.entity.Alarm;
import com.mars.util.BaseDao;
import com.mars.util.MarsUtil;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

@Component
public class AlarmDao extends BaseDao {

    public List<Alarm> getAlarm(int page, String createdBy, String uid_or_domain_value, String desc)throws Exception{
        List<Alarm> Alarm = new ArrayList<Alarm>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT alarm_id,time,uid_or_domain_value,period,region,isp,provider,roboturl,from_unixtime(createdate) as createdate,created_by ,template,activefl,uid_or_domain_type,comment ,enable,oncallphones from alarm ";
            sql += "where created_by like CONCAT('%',?,'%') and  uid_or_domain_value like CONCAT('%',?,'%') and activefl='0'";
            sql +=" order by "+desc;
            if (page >= 0) {
            sql += " limit ?,15";
        }
            Object[] params = {createdBy, uid_or_domain_value,page};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                Alarm alarm = new Alarm();
                alarm.setAlarmId(rs.getString("alarm_id"));
                alarm.setTime(MarsUtil.jsonToList(rs.getString("time")));
                alarm.setUidOrDomainValue(rs.getString("uid_or_domain_value"));
                alarm.setPeriod(rs.getString("period"));
                alarm.setRegion(MarsUtil.jsonToList(rs.getString("region")));
                alarm.setIsp(MarsUtil.jsonToList(rs.getString("isp")));
                alarm.setProvider(MarsUtil.jsonToList(rs.getString("provider")));
                alarm.setRoboturl(rs.getString("roboturl"));
                alarm.setCreatedBy(rs.getString("created_by"));
                alarm.setCreatedate(rs.getString("createdate"));
                alarm.setActivefl(rs.getString("activefl"));
                alarm.setUidOrDomainType(rs.getString("uid_or_domain_type"));
                alarm.setComment(rs.getString("comment"));
                alarm.setEnable(rs.getString("enable"));
                alarm.setTemplate(MarsUtil.jsonToList(rs.getString("template")));
                alarm.setOncallPhones(MarsUtil.jsonToList(rs.getString("oncallPhones")));
                Alarm.add(alarm);

            }
            return Alarm;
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

    public int getAlarmCounts(String createdBy,String uid_or_domain_value) throws Exception {
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        int result = 0;
        try {
            conn = getConnection();
            String sql = "SELECT count(1) as result from alarm ";
            sql += "where created_By like CONCAT('%',?,'%') and  uid_or_domain_value like CONCAT('%',?,'%') and activefl='0'";

            Object[] params = {createdBy, uid_or_domain_value};
            rs = query(sql, params, conn, pstmt);
            while (rs.next()) {
                result = rs.getInt("result");

            }
            return result;
        } catch (
                Exception e) {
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



    public int createAlarm(String alarm_id, String time, String uid_or_domain_type, String uid_or_domain_value, String period, String region, String isp, String provider, String template, String roboturl, String created_by,String comment,String oncallPhones
    ) throws Exception {
        String[] params = {alarm_id, time, uid_or_domain_type, uid_or_domain_value, period, region, isp, provider,template, roboturl, created_by,comment,oncallPhones};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "insert into alarm(alarm_id,  time,  uid_or_domain_type, uid_or_domain_value,   period,  region,  isp,  provider, template, roboturl, created_by,comment,createdate,activefl,enable,oncallPhones) " +
                            "          values(?,?,?,?,?,?,?,?,?,?,?,?,unix_timestamp(now()),'0','0',?)",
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


    public int updateAlarm(String Alarm_id, String time, String uid_or_domain_type, String uid_or_domain_value, String period, String region, String isp, String provider, String template, String roboturl,String comment,String oncallPhones) throws Exception {
        String[] params = {time, uid_or_domain_type, uid_or_domain_value, period, region, isp, provider, template, roboturl,comment,oncallPhones, Alarm_id};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = update(
                    "update alarm set time=?,uid_or_domain_type=?,uid_or_domain_value=?,period=?,region=?, isp=? ,provider=?,template=? ,roboturl=?,comment=?,oncallphones=? where alarm_id = ?",
                    params, conn, pstmt);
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



    public int updateAlarmStatus (String Alarm_id,String status) throws Exception {
        String[] params = {Alarm_id};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = update(
                    "update alarm set enable = '"+status+"' where alarm_id = ?",
                    params, conn, pstmt);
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

    public int updateAlarmTemplate(String alarmId, String template) throws Exception {
        String[] params = {template, alarmId};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = update("update alarm set template=? where alarm_id = ?", params, conn, pstmt);
            conn.commit();
        } catch (Exception e) {
            result = -1;
            if (conn != null) conn.rollback();
            throw e;
        } finally {
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        }
        return result;
    }

    public int deleteAlarm (String Alarm_id) throws Exception {
        String[] params = {Alarm_id};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = update(
                    " delete from alarm  where alarm_id = ?",
                    params, conn, pstmt);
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

    public List<Alarm> getAllNeedAlarm() throws Exception {
        List<Alarm> alarms = new ArrayList<Alarm>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            Object[] params = {};
            conn = getConnection();
            String sql = "SELECT * FROM alarm WHERE activefl = '0' AND enable='0'  AND TIME(NOW()) BETWEEN JSON_UNQUOTE(JSON_EXTRACT(time, '$[0]'))  AND JSON_UNQUOTE(JSON_EXTRACT(time, '$[1]'))";
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {

                Alarm alarm = new Alarm();
                alarm.setAlarmId(rs.getString("alarm_id"));
                alarm.setTime(MarsUtil.jsonToList(rs.getString("time")));
                alarm.setUidOrDomainValue(rs.getString("uid_or_domain_value"));
                alarm.setPeriod(rs.getString("period"));
                alarm.setRegion(MarsUtil.jsonToList(rs.getString("region")));
                alarm.setIsp(MarsUtil.jsonToList(rs.getString("isp")));
                alarm.setProvider(MarsUtil.jsonToList(rs.getString("provider")));
                alarm.setRoboturl(rs.getString("roboturl"));
                alarm.setCreatedBy(rs.getString("created_by"));
                alarm.setCreatedate(rs.getString("createdate"));
                alarm.setActivefl(rs.getString("activefl"));
                alarm.setUidOrDomainType(rs.getString("uid_or_domain_type"));
                alarm.setComment(rs.getString("comment"));
                alarm.setEnable(rs.getString("enable"));
                alarm.setTemplate(MarsUtil.jsonToList(rs.getString("template")));
                alarm.setOncallPhones(MarsUtil.jsonToList(rs.getString("oncallPhones")));
                alarms.add(alarm);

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

        return alarms;
    }

}
