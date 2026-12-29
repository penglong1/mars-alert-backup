package com.mars.complain.dao;

import com.mars.complain.entity.Complain;
import com.mars.ticket.entity.Ticket;
import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class ComplainDao extends BaseDao {


    public int createComplain(String complain_id, String complain_content, String complain_picurls, String createdby, String uid, String complain_to, String chatid, String groupname
    ) throws Exception {
        String[] params = {complain_id, complain_content, complain_picurls, createdby, uid, complain_to, chatid, groupname};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "insert into complain(complain_id,complain_content,complain_picurls,createdby,uid,complain_to,status,chatid,istrue,groupname ,createdate_ts) " +
                            "          values(?,?,?,?,?,?,0, ?,0,?,unix_timestamp(now()))",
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


    public int updateComplain(String complain_id, String complain_content, String complain_picurls, String uid
            , String current_handle_user, String handle_content, String handle_picurls, String status, String istrue) throws Exception {
        String[] params = {complain_content, complain_picurls, uid, status, current_handle_user, complain_content, complain_picurls, istrue,handle_content,handle_picurls, complain_id};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = update(
                    "update complain set complain_content=?,complain_picurls=?,uid=?,status=?,current_handle_user=?,complain_content=?, complain_picurls=? ,istrue=?,handle_content=?,handle_picurls=? ,finishdate_ts = unix_timestamp(now()) where complain_id = ?",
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

    public List<Complain> getComplains(int page, String complain_id, String description, String starttime, String endtime, String current_handle_user,
                                       String uid, String status, String istrue, String related, String orderby) throws Exception {
        List<Complain> complains = new ArrayList<Complain>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT complain_content,complain_picurls,handle_content,handle_picurls,createdby,complain_id,current_handle_user,uid,complain_to, status,from_unixtime(createdate_ts) as createdate ,from_unixtime(finishdate_ts) as finishdate,chatid,istrue,groupname from complain ";
            sql += "where complain_id like CONCAT('%',?,'%') and (complain_content like CONCAT('%',?,'%') or handle_content like CONCAT('%',?,'%')) ";
            if (!"".equals(starttime) && !"".equals(endtime)) {
                sql += " and createdate_ts >= unix_timestamp(str_to_date(?, '%Y-%m-%d %H:%i:%S')) and createdate_ts <= unix_timestamp(str_to_date(?, '%Y-%m-%d %H:%i:%S'))";
            }
            sql += " and current_handle_user like CONCAT('%',?,'%') and uid like CONCAT('%',?,'%') and status like CONCAT('%',?,'%') and istrue like CONCAT('%',?,'%') and (createdby like CONCAT('%',?,'%') or complain_to like  CONCAT('%',?,'%') or current_handle_user like CONCAT('%',?,'%')) order by " + orderby;
            if (page >= 0) {
                sql += " limit ?,15";
                if (!"".equals(starttime) && !"".equals(endtime)) {
                    Object[] params = {complain_id, description, description, starttime, endtime, current_handle_user, uid, status, istrue, related, related, related, page};
                    rs = query(sql, params, conn, pstmt);
                } else {
                    Object[] params = {complain_id, description, description, current_handle_user, uid, status, istrue, related, related, related, page};
                    rs = query(sql, params, conn, pstmt);
                }


            } else {
                if (!"".equals(starttime) && !"".equals(endtime)) {
                    Object[] params = {complain_id, description, description, starttime, endtime, current_handle_user, uid, status, istrue, related, related, related};
                    rs = query(sql, params, conn, pstmt);
                } else {
                    Object[] params = {complain_id, description, description, current_handle_user, uid, status, istrue, related, related, related,};
                    rs = query(sql, params, conn, pstmt);
                }

            }

            while (rs.next()) {
                Complain complain = new Complain();
                complain.setChatid(rs.getString("chatid"));
                complain.setComplain_content(rs.getString("complain_content"));
                complain.setComplain_picurls(rs.getString("complain_picurls"));
                complain.setComplain_to(rs.getString("complain_to"));
                complain.setComplain_id(rs.getString("complain_id"));
                complain.setCreatedate(rs.getString("createdate"));
                complain.setCreatedby(rs.getString("createdby"));
                complain.setCurrent_handle_user(rs.getString("current_handle_user"));
                complain.setHandle_content(rs.getString("handle_content"));
                complain.setHandle_picurls(rs.getString("handle_picurls"));
                complain.setUid(rs.getString("uid"));
                complain.setStatus(rs.getString("status"));
                complain.setFinishdate(rs.getString("finishdate"));
                complain.setIstrue(rs.getString("istrue"));
                complain.setGroupname(rs.getString("groupname"));
                complains.add(complain);

            }
            return complains;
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

    public int getComplainsCounts(String complain_id, String description, String starttime, String endtime, String current_handle_user,
                                  String uid, String status, String istrue, String related) throws Exception {
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        int result = 0;
        try {
            conn = getConnection();
            String sql = "SELECT count(1) as result from complain ";
            sql += "where complain_id like CONCAT('%',?,'%') and (complain_content like CONCAT('%',?,'%') or handle_content like CONCAT('%',?,'%')) ";
            if (!"".equals(starttime) && !"".equals(endtime)) {
                sql += " and createdate_ts >= unix_timestamp(str_to_date(?, '%Y-%m-%d %H:%i:%S')) and createdate_ts <= unix_timestamp(str_to_date(?, '%Y-%m-%d %H:%i:%S'))";
            }
            sql += " and current_handle_user like CONCAT('%',?,'%') and uid like CONCAT('%',?,'%') and status like CONCAT('%',?,'%') and istrue like CONCAT('%',?,'%') and (createdby like CONCAT('%',?,'%') or complain_to like  CONCAT('%',?,'%') or current_handle_user like CONCAT('%',?,'%'))";
            if (!"".equals(starttime) && !"".equals(endtime)) {
                Object[] params = {complain_id, description, description, starttime, endtime, current_handle_user, uid, status, istrue, related, related, related};
                rs = query(sql, params, conn, pstmt);
            } else {
                Object[] params = {complain_id, description, description, current_handle_user, uid, status, istrue, related, related, related};
                rs = query(sql, params, conn, pstmt);
            }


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
}

