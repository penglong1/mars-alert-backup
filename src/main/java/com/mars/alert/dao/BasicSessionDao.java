package com.mars.alert.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import com.mars.alert.entity.BasicSession;

@Component
public class BasicSessionDao extends BaseDao {

	public List<BasicSession> getSessions(int page, String basicsessionkey, String type, String destination, String name,
			String starttime, String endtime, String createdby) throws Exception {
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		List<BasicSession> sessions = new ArrayList<BasicSession>();
		Object[] params = { basicsessionkey, type, destination, name, starttime, endtime, createdby, page };
		try {
			conn = getConnection();
			rs = query(
					"SELECT * FROM basicsession where basicsessionkey like CONCAT('%',?,'%') and type like CONCAT('%',?,'%') and destination like CONCAT('%',?,'%') and name like CONCAT('%',?,'%')  and createdate between ? and ? and createdby like CONCAT('%',?,'%')  and activefl=1 order by id desc limit ?,15",
					params, conn, pstmt);
			while (rs.next()) {
				BasicSession session = new BasicSession();
				session.setId(rs.getString("id"));
				session.setBasicsessionkey(rs.getString("basicsessionkey"));
				session.setActivefl(rs.getString("activefl"));
				session.setCreatedate(rs.getString("createdate"));
				session.setCreatedby(rs.getString("createdby"));
				session.setDestination(rs.getString("destination"));
				session.setName(rs.getString("name"));
				session.setType(rs.getString("type"));
				sessions.add(session);
			}
			return sessions;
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

	public int getSessionsCount(String basicsessionkey, String type, String destination, String name, String starttime,
			String endtime, String createdby) throws Exception {
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		int total = 0;
		Object[] params = { basicsessionkey, type, destination, name, starttime, endtime, createdby };
		try {
			conn = getConnection();
			rs = query(
					"SELECT count(1) countit FROM basicsession where basicsessionkey like CONCAT('%',?,'%') and type like CONCAT('%',?,'%') and destination like CONCAT('%',?,'%') and name like CONCAT('%',?,'%')  and createdate between ? and ? and createdby like CONCAT('%',?,'%')  and activefl=1 ",
					params, conn, pstmt);
			while (rs.next()) {
				total = rs.getInt("countit");
			}
			return total;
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

	public List<BasicSession> getSessionsByIDs(List<String> ids) throws Exception {
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		List<BasicSession> sessions = new ArrayList<BasicSession>();
		try {
			conn = getConnection();
			if (ids.size() > 0) {
				String sql = "(";
				for (String id : ids) {
					sql = sql + "?,";
				}
				sql = sql + "'')";
				rs = query("SELECT * FROM basicsession where id in " + sql, ids, conn, pstmt);
				while (rs.next()) {
					BasicSession session = new BasicSession();
					session.setId(rs.getString("id"));
					session.setBasicsessionkey(rs.getString("basicsessionkey"));
					session.setActivefl(rs.getString("activefl"));
					session.setCreatedate(rs.getString("createdate"));
					session.setCreatedby(rs.getString("createdby"));
					session.setDestination(rs.getString("destination"));
					session.setName(rs.getString("name"));
					session.setType(rs.getString("type"));
					sessions.add(session);
				}
			}

			return sessions;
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
	
	
	public int deleteOneSession(String id) throws Exception {
		String[] params = { id };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			result = update("update basicsession set activefl =0 where id = ?", params,conn,pstmt);
		} catch (Exception e) {
			throw e;
		} finally {
			if(pstmt!=null) {
				pstmt.close();
			}
			if(conn !=null) {
				conn.close();
			}
		}
		return result;
	}
	
	public int createOneSession(String name, String type, String destination,String createdby,String basicsessionkey) throws Exception {
		String[] params = {basicsessionkey,  name,  type,  destination, createdby };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			result = update(
					"insert into basicsession(basicsessionkey,name,type,destination,createdby,createdate,activefl) values(?,?,?,?,?,NOW(),1)",
					params,conn,pstmt);
		} catch (Exception e) {
			throw e;
		} finally {
			if(pstmt!=null) {
				pstmt.close();
			}
			if(conn !=null) {
				conn.close();
			}
		}
		return result;
	}
	
	public int updateSession(String id, String name, String type, String destination) throws Exception {
		String[] params = { name,type,destination, id };
		Connection conn = null;
		int result  = 0;
		PreparedStatement pstmt = null;
		try {
		conn = getConnection();
		result= update("update basicsession set name=?,type=?,destination=? where id=?", params,conn,pstmt);
		} catch (Exception e) {
			throw e;
		} finally {
			if(pstmt!=null) {
				pstmt.close();
			}
			if(conn !=null) {
				conn.close();
			}
		}
		return result;
	}
	
	public List<BasicSession> getQQSessions(String code) throws Exception{
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		List<BasicSession> sessions = new ArrayList<BasicSession>();
		Object[] params = { code };
		try {
			conn = getConnection();
			rs = query(
					"select * from basicsession where type='对外qq群' and destination=?",
					params, conn, pstmt);
			while (rs.next()) {
				BasicSession session = new BasicSession();
				session.setId(rs.getString("id"));
				session.setBasicsessionkey(rs.getString("basicsessionkey"));
				session.setActivefl(rs.getString("activefl"));
				session.setCreatedate(rs.getString("createdate"));
				session.setCreatedby(rs.getString("createdby"));
				session.setDestination(rs.getString("destination"));
				session.setName(rs.getString("name"));
				session.setType(rs.getString("type"));
				sessions.add(session);
			}
			return sessions;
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
	
	public List<BasicSession> getWechatEmps(String type,String userid) throws Exception{
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		List<BasicSession> sessions = new ArrayList<BasicSession>();
		Object[] params = { type,userid };
		try {
			conn = getConnection();
			rs = query(
					"select * from basicsession where type=? and destination=?",
					params, conn, pstmt);
			while (rs.next()) {
				BasicSession session = new BasicSession();
				session.setId(rs.getString("id"));
				session.setBasicsessionkey(rs.getString("basicsessionkey"));
				session.setActivefl(rs.getString("activefl"));
				session.setCreatedate(rs.getString("createdate"));
				session.setCreatedby(rs.getString("createdby"));
				session.setDestination(rs.getString("destination"));
				session.setName(rs.getString("name"));
				session.setType(rs.getString("type"));
				sessions.add(session);
			}
			return sessions;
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
	
	
	public List<BasicSession> getSessionsById( String id) throws Exception{
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		List<BasicSession> sessions = new ArrayList<BasicSession>();
		Object[] params = { id };
		try {
			conn = getConnection();
			rs = query(
					"select * from basicsession where id=?",
					params, conn, pstmt);
			while (rs.next()) {
				BasicSession session = new BasicSession();
				session.setId(rs.getString("id"));
				session.setBasicsessionkey(rs.getString("basicsessionkey"));
				session.setActivefl(rs.getString("activefl"));
				session.setCreatedate(rs.getString("createdate"));
				session.setCreatedby(rs.getString("createdby"));
				session.setDestination(rs.getString("destination"));
				session.setName(rs.getString("name"));
				session.setType(rs.getString("type"));
				sessions.add(session);
			}
			return sessions;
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

}
