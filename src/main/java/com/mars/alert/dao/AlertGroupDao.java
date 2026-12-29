package com.mars.alert.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import com.mars.alert.entity.AlertGroup;
import com.mars.alert.entity.BasicSession;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@Component
public class AlertGroupDao extends BaseDao {

	/**
	 * @param page
	 * @param id
	 * @param content
	 * @param starttime
	 * @param endtime
	 * @param createdby
	 * @return
	 * @throws Exception
	 */
	public List<AlertGroup> getAlertGroups(int page, String alertgroupkey, String name, String starttime,
			String endtime, String createdby) throws Exception {
		List<AlertGroup> alertGroups = new ArrayList<AlertGroup>();
		Object[] params = { alertgroupkey, name, starttime, endtime, createdby, page };
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		ResultSet rs2 = null;
		PreparedStatement pstmt2 = null;
		List<BasicSession> sessions = null;
		try {
			conn = getConnection();
			rs = query(
					"SELECT * FROM alertgroup where alertgroupkey like CONCAT('%',?,'%')  and  name like CONCAT('%',?,'%')  and createdate between ? and ? and createdby like CONCAT('%',?,'%') and activefl =1  order by createdate desc limit ?,15",
					params, conn, pstmt);
			while (rs.next()) {
				sessions = new ArrayList<BasicSession>();
				Object[] params2 = { rs.getString("id") };
				rs2 = query(
						"select B.* from alertgroup_basicsession A,basicsession B where A.basicsession_id = B.id and A.group_id = ?",
						params2, conn, pstmt2);
				while (rs2.next()) {
					BasicSession session = new BasicSession();
					session.setId(rs2.getString("id"));
					session.setBasicsessionkey(rs2.getString("basicsessionkey"));
					session.setActivefl(rs2.getString("activefl"));
					session.setCreatedate(rs2.getString("createdate"));
					session.setCreatedby(rs2.getString("createdby"));
					session.setDestination(rs2.getString("destination"));
					session.setName(rs2.getString("name"));
					session.setType(rs2.getString("type"));
					sessions.add(session);
				}
				AlertGroup alertGroup = new AlertGroup();
				alertGroup.setId(rs.getString("id"));
				alertGroup.setAlertgroupkey(rs.getString("alertgroupkey"));
				alertGroup.setCreatedby(rs.getString("createdby"));
				alertGroup.setActivefl(rs.getString("activefl"));
				alertGroup.setCreatedate(rs.getString("createdate"));
				alertGroup.setName(rs.getString("name"));
				alertGroup.setBasicSessionList(sessions);
				alertGroups.add(alertGroup);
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
		return alertGroups;
	}

	public int getGroupsCount(String alertgroupkey, String name, String starttime, String endtime, String createdby)
			throws Exception {
		int total = 0;
		Object[] params = { alertgroupkey, name, starttime, endtime, createdby };
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;

		try {
			conn = getConnection();
			rs = query(
					"SELECT count(*) as countit FROM alertgroup where alertgroupkey like CONCAT('%',?,'%')  and  name like CONCAT('%',?,'%')  and createdate between ? and ? and createdby like CONCAT('%',?,'%') and activefl =1 ",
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

	public AlertGroup getAlertGroupByID(String id) throws Exception {

		String[] params = { id };
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		AlertGroup alertGroup = null;
		ResultSet rs2 = null;
		PreparedStatement pstmt2 = null;
		List<BasicSession> sessions = null;
		try {
			conn = getConnection();
			rs = query("select * from alertgroup where id=?", params, conn, pstmt);
			while (rs.next()) {
				sessions = new ArrayList<BasicSession>();
				Object[] params2 = { rs.getString("alertgroup_id") };
				rs2 = query(
						"select * from alertgroup_basicsession A,basicsession B where A.basicsession_id = B.id and A.group_id = ?",
						params2, conn, pstmt2);
				while (rs2.next()) {
					BasicSession session = new BasicSession();
					session.setId(rs2.getString("id"));
					session.setBasicsessionkey(rs2.getString("basicsessionkey"));
					session.setActivefl(rs2.getString("activefl"));
					session.setCreatedate(rs2.getString("createdate"));
					session.setCreatedby(rs2.getString("createdby"));
					session.setDestination(rs2.getString("destination"));
					session.setName(rs2.getString("name"));
					session.setType(rs2.getString("type"));
					sessions.add(session);
				}
				alertGroup = new AlertGroup();
				alertGroup.setId(rs.getString("id"));
				alertGroup.setAlertgroupkey(rs.getString("alertgroupkey"));
				alertGroup.setCreatedby(rs.getString("createdby"));
				alertGroup.setActivefl(rs.getString("activefl"));
				alertGroup.setCreatedate(rs.getString("createdate"));
				alertGroup.setName(rs.getString("name"));
			}
			return alertGroup;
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

	public int deleteOneGroup(String id) throws Exception {
		String[] params = { id };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			result = update("update alertgroup set activefl =0 where id = ?", params, conn, pstmt);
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

	public int createOneGroup(String name, String createdby, String alertgroupkey, JSONArray alertGroupBasicSessionArr)
			throws Exception {
		String[] params = { alertgroupkey, name, createdby };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			conn = getConnection();
			conn.setAutoCommit(false);
			result = insert(
					"insert into alertgroup(alertgroupkey,name,createdby,createdate,activefl) values(?,?,?,NOW(),1)",
					params, conn, pstmt, rs);

			for (Object alertGroupBasicSession : alertGroupBasicSessionArr) {
				String basicsessionid = alertGroupBasicSession.toString();
				Object[] params2 = { result, basicsessionid };
				update("insert into alertgroup_basicsession(group_id,basicsession_id) values(?,?)", params2, conn,
						pstmt);
			}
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

	public int updateGroup(String name, String id, JSONArray alertGroupBasicSessionArr) throws Exception {
		String[] params = { name, id };
		String[] params3 = { id };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			conn.setAutoCommit(false);
			result = update("update alertgroup set name=? where id =?", params, conn, pstmt);
			result = update("delete from alertgroup_basicsession where group_id =?", params3, conn, pstmt);
			for (Object alertGroupBasicSession : alertGroupBasicSessionArr) {
				String basicsessionid = ((JSONObject) alertGroupBasicSession).getString("id");
				String[] params2 = { id, basicsessionid };
				result = update("insert into alertgroup_basicsession(group_id,basicsession_id) values(?,?)", params2,
						conn, pstmt);
			}
			conn.commit();
		} catch (Exception e) {
			conn.rollback();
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

}
