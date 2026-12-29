package com.mars.alert.dao;

import com.mars.alert.entity.*;
import com.mars.alert.jobDetailhandler.JobDetailsThreadPool;
import com.mars.alert.jobDetailhandler.JobDetalsHandlerThread;
import com.mars.util.BaseDao;
import com.mars.util.IDUtils;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Component
public class AlertDao extends BaseDao {

    public List<Alert> getAlerts(int page, String alertkey, String content, String starttime, String endtime,
                                 String createdby, String signatureContent) throws Exception {
        Object[] params = {alertkey, content, starttime, endtime, createdby, signatureContent, page};
        List<Alert> alerts = new ArrayList<Alert>();


        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;

        ResultSet rs2 = null;
        PreparedStatement pstmt2 = null;

        try {
            conn = getConnection();
            rs = query(
                    "SELECT  distinct A.* ,B.signaturekey as signaturekey,B.content as signature_content ,B.activefl as signature_activefl FROM alert A,signature B where A.alertkey like CONCAT('%',?,'%')  and  A.content like CONCAT('%',?,'%')  and A.createdate between ? and ? and A.createdby like CONCAT('%',?,'%') and A.signature_id = B.id and B.content like CONCAT('%',?,'%')   order by A.createdate desc  limit ?,15",
                    params, conn, pstmt);
            while (rs.next()) {
                List<JobDetails> jobDetails = new ArrayList<JobDetails>();
                List<Assigner> assigners = new ArrayList<Assigner>();
                Alert alert = new Alert();
                Signature signature2 = new Signature();
                alert.setContent(rs.getString("content"));
                alert.setCreatedate(rs.getString("createdate"));
                alert.setCreatedby(rs.getString("createdby"));
                alert.setId(rs.getString("id"));
                alert.setAlertkey(rs.getString("alertkey"));
                alert.setStatus(rs.getString("status"));
                alert.setPicurls(rs.getString("picurls"));
                signature2.setActivefl(rs.getString("signature_activefl"));
                signature2.setId(rs.getString("signature_id"));
                signature2.setSignaturekey(rs.getString("signaturekey"));
                signature2.setContent(rs.getString("signature_content"));
                alert.setSignature(signature2);
                Object[] params2 = {rs.getString("id")};
                rs2 = query(
                        "SELECT distinct B.*FROM alert_alertgroup A,alertgroup B WHERE A.alertgroup_id=B.id AND A.alert_id=?",
                        params2, conn, pstmt2);
                while (rs2.next()) {
                    AlertGroup alertGroup = new AlertGroup();
                    alertGroup.setId(rs2.getString("id"));
                    alertGroup.setAlertgroupkey(rs2.getString("alertgroupkey"));
                    alertGroup.setCreatedby(rs2.getString("createdby"));
                    alertGroup.setActivefl(rs2.getString("activefl"));
                    alertGroup.setCreatedate(rs2.getString("createdate"));
                    alertGroup.setName(rs2.getString("name"));
                    alertGroup.setKey("组-" + rs2.getString("id"));
                    assigners.add(alertGroup);
                }
                rs2 = query(
                        "SELECT distinct B.*FROM alert_basicsession A,basicsession B WHERE A.basicsession_id=B.id AND A.alert_id=?",
                        params2, conn, pstmt2);
                while (rs2.next()) {
                    BasicSession session = new BasicSession();
                    session.setId(rs2.getString("id"));
                    session.setBasicsessionkey(rs2.getString("basicsessionkey"));
                    ;
                    session.setActivefl(rs2.getString("activefl"));
                    session.setCreatedate(rs2.getString("createdate"));
                    session.setCreatedby(rs2.getString("createdby"));
                    session.setDestination(rs2.getString("destination"));
                    session.setName(rs2.getString("name"));
                    session.setType(rs2.getString("type"));
                    session.setKey("基-" + rs2.getString("id"));
                    assigners.add(session);
                }

                rs2 = query("Select distinct A.*,B.name as name ,B.basicsessionkey as basicsessionkey from jobdetails A,basicsession B where A.basicsession_id = B.id and A.alert_id = ?", params2, conn, pstmt2);
                int inprogress = 0;
                int success = 0;
                int failed = 0;
                while (rs2.next()) {
                    if ("审核通过".equalsIgnoreCase(alert.getStatus().trim())) {
                        if ("1".equals(rs2.getString("status"))) {
                            success++;
                        } else if ("2".equals(rs2.getString("status"))) {
                            failed++;
                        } else {
                            inprogress++;
                        }

                    }
                    BasicSession session = new BasicSession();
                    JobDetails jobDetail = new JobDetails();
                    jobDetail.setId(rs2.getString("id"));
                    jobDetail.setJobkey(rs2.getString("jobkey"));
                    jobDetail.setComment(rs2.getString("comment"));
                    jobDetail.setStatus(rs2.getString("status"));
                    session.setId(rs2.getString("basicsession_id"));
                    session.setBasicsessionkey(rs2.getString("basicsessionkey"));
                    session.setName(rs2.getString("name"));
                    jobDetail.setBasicsession(session);
                    jobDetails.add(jobDetail);

                }
                if ("审核通过".equalsIgnoreCase(alert.getStatus().trim())) {
                    alert.setStatus("<span style='color:#412f1f'>处理中:</span>" + inprogress
                            + "| <span style='color:#45b97c'>成功</span>:" + success
                            + "| <span style='color:#d71345'>失败:</span>" + failed);
                } else if ("审核失败".equalsIgnoreCase(alert.getStatus().trim())) {
                    alert.setStatus("<span style='color:#d71345'>审核失败</span>");
                }
                alert.setJobDetails(jobDetails);
                alert.setAssigners(assigners);
                alerts.add(alert);
            }
            return alerts;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) {
                rs.close();
            }
            if (pstmt != null) {
                pstmt.close();
            }
            if (rs2 != null) {
                rs2.close();
            }
            if (pstmt2 != null) {
                pstmt2.close();
            }
            if (conn != null) {
                conn.close();
            }
        }

    }

    public String getpicUrlsByAlertId(String alertid) throws Exception {
        String picUrls = "";
        Object[] params = {alertid};
        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;

        try {
            conn = getConnection();
            rs = query(
                    "SELECT  picurls  from alert where id = ? ",
                    params, conn, pstmt);
            while (rs.next()) {
                picUrls = rs.getString("picurls");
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

        return picUrls;
    }

    public int getAlertsCount(String alertkey, String content, String starttime, String endtime, String createdby,
                              String signatureContent) throws Exception {
        int total = 0;
        Object[] params = {alertkey, content, starttime, endtime, createdby, signatureContent};
        ResultSet rs = null;
        Connection conn = null;
        PreparedStatement pstmt = null;

        try {
            conn = getConnection();
            rs = query(
                    "SELECT  count(1)  as countit from (select A.* FROM alert A,signature B where A.alertkey like CONCAT('%',?,'%')  and  A.content like CONCAT('%',?,'%')  and A.createdate between ? and ? and A.createdby like CONCAT('%',?,'%') and A.signature_id = B.id and B.content like CONCAT('%',?,'%')) AA  ",
                    params, conn, pstmt);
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

    public int createOneAlert(String content, String signatureid, String createdby, String alertkey, String status,
                              JSONArray assigners, String finalJobDetailsHrefCombos) throws Exception {
        String[] params = {content, signatureid, createdby, alertkey, status, finalJobDetailsHrefCombos};
        int result = 0;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "insert into alert(content,signature_id,createdby,createdate,alertkey,status,picurls) values(?,?,?,NOW(),?,?,?)",
                    params, conn, pstmt, rs);

            for (Object assigner : assigners) {
                Object[] params2 = {result, ((JSONObject) assigner).getString("id")};
                if (((JSONObject) assigner).containsKey("type")) {
                    update("insert into alert_basicsession(alert_id,basicsession_id) values(?,?)", params2,
                            conn, pstmt);
                } else {
                    update("insert into alert_alertgroup(alert_id,alertgroup_id) values(?,?)", params2, conn,
                            pstmt);
                }

            }
//			for(String basicsessionid :uniqBasicSessionIds) {
//				Object[] params4 = {IDUtils.createID("JOB"),id,basicsessionid};
//				update("insert into   jobdetails(job_id,alert_id,basicsession_id,status) values(?,?,?,0)", params4, conn, pstmt2);
//			}
            conn.commit();
        } catch (Exception e) {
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
        }
        return result;
    }

    public int updateAlertStatus(String alertid, String status, JSONArray assigners, String content,
                                 String signatureContent) throws Exception {
        String[] params = {status, alertid};
        int result = 0;
        Connection conn = null;
        PreparedStatement pstmt = null;
        Set<String> basicsessionIDs = new HashSet<String>();
        ResultSet rs2 = null;
        PreparedStatement pstmt2 = null;
        try {
            conn = getConnection();
            result = update("update alert set status  =? where id = ?", params, conn, pstmt);

            if ("审核通过".equals(status.trim())) {
                for (Object assigner : assigners) {
                    String assignerid = ((JSONObject) assigner).getString("id");
                    String activeFL = ((JSONObject) assigner).getString("activefl");
                    if (((JSONObject) assigner).containsKey("type")) {
                        if ("1".equalsIgnoreCase(activeFL.trim())) {
                            basicsessionIDs.add(assignerid);
                        }
                    } else {
                        // get basicsession by alertgroupid
                        if ("1".equalsIgnoreCase(activeFL.trim())) {
                            Object[] params2 = {assignerid};
                            rs2 = query("select B.* from alertgroup_basicsession A,basicsession B where A.basicsession_id =B.id and  group_id = ?", params2, conn,
                                    pstmt2);
                            while (rs2.next()) {
                                if ("1".equalsIgnoreCase(rs2.getString("activefl"))) {
                                    basicsessionIDs.add(rs2.getString("id"));
                                }
                            }
                        }

                    }

                }

                for (String sessionID : basicsessionIDs) {
                    String[] params3 = {IDUtils.createID("JOB"), alertid, sessionID, "0"};
                    result = update(
                            "insert into jobdetails(jobkey,alert_id,basicsession_id,status) values(?,?,?,?)",
                            params3, conn, pstmt);
                    if (result > 0) {
                        JobDetalsHandlerThread thread = new JobDetalsHandlerThread();
                        thread.setAlertid(alertid);
                        thread.setContent(content);
                        thread.setBasicsessionid(sessionID);
                        thread.setSignature(signatureContent);
                        thread.setBasicSessionDao(new BasicSessionDao());
                        thread.setAlertDao(new AlertDao());
                        JobDetailsThreadPool.getPool().execute(thread);
                    }
                }
            }
        } catch (Exception e) {
            throw e;
        } finally {
            if (pstmt != null) {
                pstmt.close();
            }
            if (conn != null) {
                conn.close();
            }
        }
        return result;
    }

    public int updateJobDetails(String alertid, String basicsessionid, String status, String comment) throws Exception {
        String[] params = {status, comment, alertid, basicsessionid};
        int result = 0;
        Connection conn = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            result = update("update jobdetails set status = ?,comment=? where alert_id =? and basicsession_id =?",
                    params, conn, pstmt);
        } catch (Exception e) {
            throw e;
        } finally {
            if (pstmt != null) {
                pstmt.close();
            }
            if (conn != null) {
                conn.close();
            }
        }
        return result;
    }

    public List<Assigner> getAssignersByName(String name) throws Exception {
        ResultSet rs = null;
        List<Assigner> assigners = new ArrayList<Assigner>();
        PreparedStatement pstmt = null;
        Connection conn = null;
        Object[] params = {name};
        try {
            conn = getConnection();
            rs = query("select * from alertgroup where name like  CONCAT('%',?,'%') and activefl = 1 limit 0,15", params, conn, pstmt);
            while (rs.next()) {
                AlertGroup alertGroup = new AlertGroup();
                alertGroup.setId(rs.getString("id"));
                alertGroup.setAlertgroupkey(rs.getString("alertgroupkey"));
                alertGroup.setCreatedby(rs.getString("createdby"));
                alertGroup.setActivefl(rs.getString("activefl"));
                alertGroup.setCreatedate(rs.getString("createdate"));
                alertGroup.setName(rs.getString("name"));
                alertGroup.setKey("组-" + rs.getString("id"));
                assigners.add(alertGroup);
            }
            rs = query("select * from basicsession where name like  CONCAT('%',?,'%') and activefl = 1  limit 0,15", params, conn, pstmt);
            while (rs.next()) {
                BasicSession session = new BasicSession();
                session.setId(rs.getString("id"));
                session.setBasicsessionkey(rs.getString("basicsessionkey"));
                ;
                session.setActivefl(rs.getString("activefl"));
                session.setCreatedate(rs.getString("createdate"));
                session.setCreatedby(rs.getString("createdby"));
                session.setDestination(rs.getString("destination"));
                session.setName(rs.getString("name"));
                session.setType(rs.getString("type"));
                session.setKey("基-" + rs.getString("id"));
                assigners.add(session);
            }
            return assigners;
        } catch (Exception e) {
            throw e;
        } finally {

        }
    }

}
