package com.mars.alarmmessage.dao;

import com.mars.alarmmessage.entity.AlarmMessage;
import com.mars.util.BaseDao;
import com.mars.util.MarsUtil;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

@Component
public class AlarmMessageDao extends BaseDao {

    public List<AlarmMessage> getMessages(int page, String createdBy,String uid_or_domain_value, String desc)throws Exception{
        List<AlarmMessage> messages = new ArrayList<AlarmMessage>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT need302ScheSuccessRate,need302SrcRate,need302ScheRate,message_id,time,uid_or_domain_value,type,period,region,isp,provider,statuscode, needBw,needSpeed,needFirstByteTime,needThreeIspRate,roboturl,from_unixtime(createdate) as createdate,created_by ,from_unixtime(lastsendtime) as lastsendtime,activefl,uid_or_domain_type,comment ,enable from alarm_message ";
            sql += "where created_by like CONCAT('%',?,'%') and  uid_or_domain_value like CONCAT('%',?,'%') and activefl='0'";
            sql +=" order by "+desc;
            if (page >= 0) {
            sql += " limit ?,15";
        }
            Object[] params = {createdBy, uid_or_domain_value,page};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                AlarmMessage message = new AlarmMessage();
                message.setMessageId(rs.getString("message_id"));
                message.setTime(MarsUtil.jsonToList(rs.getString("time")));
                message.setUidOrDomainValue(rs.getString("uid_or_domain_value"));
                message.setType(rs.getString("type"));
                message.setPeriod(rs.getString("period"));
                message.setRegion(MarsUtil.jsonToList(rs.getString("region")));
                message.setIsp(MarsUtil.jsonToList(rs.getString("isp")));
                message.setProvider(MarsUtil.jsonToList(rs.getString("provider")));
                message.setStatuscode(MarsUtil.jsonToList(rs.getString("statuscode")));
                message.setNeedBw(rs.getBoolean("needBw"));
                message.setNeedSpeed(rs.getBoolean("needSpeed"));
                message.setNeedFirstByteTime(rs.getBoolean("needFirstByteTime"));
                message.setNeedThreeIspRate(rs.getBoolean("needThreeIspRate"));
                message.setRoboturl(rs.getString("roboturl"));
                message.setLastsendtime(rs.getString("lastsendtime"));
                message.setCreatedBy(rs.getString("created_by"));
                message.setCreatedate(rs.getString("createdate"));
                message.setActivefl(rs.getString("activefl"));
                message.setUidOrDomainType(rs.getString("uid_or_domain_type"));
                message.setComment(rs.getString("comment"));
                message.setEnable(rs.getString("enable"));
                message.setNeed302ScheRate(rs.getBoolean("need302ScheRate"));
                message.setNeed302ScheSuccessRate(rs.getBoolean("need302ScheSuccessRate"));
                message.setNeed302SrcRate(rs.getBoolean("need302SrcRate"));
                messages.add(message);

            }
            return messages;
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

    public int getMessagesCounts(String createdBy,String uid_or_domain_value) throws Exception {
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        int result = 0;
        try {
            conn = getConnection();
            String sql = "SELECT count(1) as result from alarm_message ";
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



    public int createAlarmMessage(String alarmMessage_id, String time, String uid_or_domain_type, String uid_or_domain_value, String type, String period, String region, String isp, String provider, String statuscode, String needBw, String needSpeed, String needFirstByteTime, String needThreeIspRate, String roboturl, String created_by,String comment,String need302ScheSuccessRate,String need302SrcRate,String need302ScheRate
    ) throws Exception {
        String[] params = {alarmMessage_id, time, uid_or_domain_type, uid_or_domain_value, type, period, region, isp, provider, statuscode, needBw, needSpeed, needFirstByteTime, needThreeIspRate, roboturl, created_by,comment,need302ScheSuccessRate,need302SrcRate,need302ScheRate};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "insert into alarm_message(message_id,  time,  uid_or_domain_type, uid_or_domain_value ,type,  period,  region,  isp,  provider, statuscode, needBw, needSpeed, needFirstByteTime, needThreeIspRate, roboturl, created_by,comment,createdate,lastsendtime,activefl,enable,need302ScheSuccessRate,need302SrcRate,need302ScheRate) " +
                            "          values(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,unix_timestamp(now()),'0','0','0',?,?,?)",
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


    public int updateAlarmMessage(String alarmMessage_id, String time, String uid_or_domain_type, String uid_or_domain_value, String type, String period, String region, String isp, String provider, String statuscode, String needBw, String needSpeed, String needFirstByteTime, String needThreeIspRate, String roboturl,String comment,String need302ScheSuccessRate,String need302SrcRate,String need302ScheRate) throws Exception {
        String[] params = {time, uid_or_domain_type, uid_or_domain_value, type, period, region, isp, provider, statuscode, needBw, needSpeed, needFirstByteTime, needThreeIspRate, roboturl,comment, need302ScheSuccessRate,need302SrcRate,need302ScheRate,alarmMessage_id};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = update(
                    "update alarm_message set time=?,uid_or_domain_type=?,uid_or_domain_value=?,type=?,period=?,region=?, isp=? ,provider=?,statuscode=?,needBw=? ,needSpeed =?,needFirstByteTime=?,needThreeIspRate=? ,roboturl=?,comment=?,need302ScheSuccessRate=?,need302SrcRate=?, need302ScheRate=? where message_id = ?",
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

    public int updateLastMessageDate(String alarmMessage_id) throws Exception {
        String[] params = {alarmMessage_id};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = update(
                    "update alarm_message set lastsendtime = unix_timestamp(now()) where message_id = ?",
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

    public int updateAlarmMessageStatus (String alarmMessage_id,String status) throws Exception {
        String[] params = {alarmMessage_id};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = update(
                    "update alarm_message set enable = '"+status+"' where message_id = ?",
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

    public int deleteAlarmMessage (String alarmMessage_id) throws Exception {
        String[] params = {alarmMessage_id};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = update(
                    " delete from alarm_message  where message_id = ?",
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

    public List<AlarmMessage> getAllNeedAlarmMessages() throws Exception {
        List<AlarmMessage> alarmMessages = new ArrayList<AlarmMessage>();
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            Object[] params = {};
            conn = getConnection();
            String sql = "SELECT * FROM alarm_message WHERE activefl = '0' AND enable='0' AND unix_timestamp(now()) - lastsendtime > (period * 60) AND TIME(NOW()) BETWEEN JSON_UNQUOTE(JSON_EXTRACT(time, '$[0]'))  AND JSON_UNQUOTE(JSON_EXTRACT(time, '$[1]'))";
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                AlarmMessage alarmMessage = new AlarmMessage();

                alarmMessage.setId(rs.getInt("id"));
                alarmMessage.setMessageId(rs.getString("message_id"));
                alarmMessage.setTime(MarsUtil.jsonToList(rs.getString("time")));
                alarmMessage.setUidOrDomainValue(rs.getString("uid_or_domain_value"));
                alarmMessage.setType(rs.getString("type"));
                alarmMessage.setPeriod(rs.getString("period"));
                alarmMessage.setRegion(MarsUtil.jsonToList(rs.getString("region")));
                alarmMessage.setIsp(MarsUtil.jsonToList(rs.getString("isp")));
                alarmMessage.setProvider(MarsUtil.jsonToList(rs.getString("provider")));
                alarmMessage.setStatuscode(MarsUtil.jsonToList(rs.getString("statuscode")));
                alarmMessage.setNeedBw(rs.getBoolean("needBw"));
                alarmMessage.setNeedSpeed(rs.getBoolean("needSpeed"));
                alarmMessage.setNeedFirstByteTime(rs.getBoolean("needFirstByteTime"));
                alarmMessage.setNeedThreeIspRate(rs.getBoolean("needThreeIspRate"));
                alarmMessage.setRoboturl(rs.getString("roboturl"));
                alarmMessage.setLastsendtime(rs.getString("lastsendtime"));
                alarmMessage.setCreatedBy(rs.getString("created_by"));
                alarmMessage.setCreatedate(rs.getString("createdate"));
                alarmMessage.setActivefl(rs.getString("activefl"));
                alarmMessage.setUidOrDomainType(rs.getString("uid_or_domain_type"));
                alarmMessage.setComment(rs.getString("comment"));
                alarmMessage.setEnable(rs.getString("enable"));
                alarmMessage.setNeed302ScheRate(rs.getBoolean("need302ScheRate"));
                alarmMessage.setNeed302ScheSuccessRate(rs.getBoolean("need302ScheSuccessRate"));
                alarmMessage.setNeed302SrcRate(rs.getBoolean("need302SrcRate"));

                // 将对象添加到列表中
                alarmMessages.add(alarmMessage);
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

        return alarmMessages;
    }

}
