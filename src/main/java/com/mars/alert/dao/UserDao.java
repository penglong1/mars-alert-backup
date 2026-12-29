package com.mars.alert.dao;

import com.mars.util.BaseDao;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.mars.alert.entity.Role;
import com.mars.alert.entity.User;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@Component
public class UserDao extends BaseDao {

	public List<User> getUsers(int page, String userKey, String username, String starttime, String endtime)
			throws Exception {
		List<User> users = new ArrayList<User>();
		List<User> usersTmp = new ArrayList<User>();
		Object[] params = { userKey, username, starttime, endtime, page };
		List<Role> roles = null;
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			rs = query(
					"SELECT * FROM user where userkey like CONCAT('%',?,'%') and  username like CONCAT('%',?,'%') and createdate between ? and ?  and activefl = 1 limit ?,15 ",
					params, conn, pstmt);
			while (rs.next()) {
				User user = new User();
				user.setId(rs.getString("id"));
				user.setUserkey(rs.getString("userkey"));
				user.setUsername(rs.getString("username"));
				user.setCreatedate(rs.getString("createdate"));
				usersTmp.add(user);
			}
			rs.close();
			for (User u : usersTmp) {
				String rolesStr = "";
				roles = new ArrayList<Role>();
				Object[] paramsForRole = { u.getId() };

				rs = query(
						"SELECT A.id,A.rolekey,A.type FROM role A,user_role B where A.id =B.role_id and B.user_id = ?",
						paramsForRole, conn, pstmt);
				while (rs.next()) {
					Role role = new Role();
					role.setId(rs.getString("id"));
					role.setRolekey(rs.getString("rolekey"));
					role.setType(rs.getString("type"));
					rolesStr = rs.getString("type") + "-" + rolesStr;
					roles.add(role);
				}
				u.setRolesStr(rolesStr);
				u.setRoles(roles);
				users.add(u);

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
		return users;
	}

	public List<String> getEmpsByName(String name) throws Exception {
		List<String> emps = new ArrayList<String>();
		ResultSet rs = null;

		Object[] params = { name };
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			rs = query("SELECT destination FROM basicsession where type='企业微信个人' and destination   like CONCAT('%',?,'%') limit 0,15 ",
					params, conn, pstmt);
			while (rs.next()) {
				emps.add(rs.getString("destination"));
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
		return emps;
	}

	public User getUserByUsername(String username) throws Exception {
		User user = new User();
		List<Role> roles = null;
		ResultSet rs = null;

		Object[] params = { username };
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			rs = query("SELECT * FROM user where username =? and activefl=1", params, conn, pstmt);
			while (rs.next()) {
				user.setId(rs.getString("id"));
				user.setUserkey(rs.getString("userkey"));
				user.setUsername(rs.getString("username"));
				user.setCreatedate(rs.getString("createdate"));
			}
			rs.close();
			String rolesStr = "";
			roles = new ArrayList<Role>();
			Object[] paramsForRole = { user.getId() };
			rs = query("SELECT A.* FROM role A,user_role B where A.id =B.role_id and B.user_id = ?", paramsForRole,
					conn, pstmt);
			while (rs.next()) {
				Role role = new Role();
				role.setId(rs.getString("id"));
				role.setRolekey(rs.getString("rolekey"));
				role.setType(rs.getString("type"));
				rolesStr = rs.getString("type") + "-" + rolesStr;
				roles.add(role);
			}
			user.setRolesStr(rolesStr);
			user.setRoles(roles);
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
		return user;
	}

	public int getUsersCount(String userKey, String username, String starttime, String endtime) throws Exception {
		int total = 0;
		String[] params = { userKey, username, starttime, endtime };
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			rs = query(
					"SELECT count(1) as countit FROM user where userkey like CONCAT('%',?,'%') and username like CONCAT('%',?,'%') and createdate between ? and ?  and activefl = 1",
					params, conn, pstmt);
			while (rs.next()) {
				total = rs.getInt("countit");
			}
			rs.close();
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

	public int createOneUser(String userkey, String username, JSONArray roles) throws Exception {

		String[] params = { userkey, username };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			conn = getConnection();
			conn.setAutoCommit(false);
			int userid = insert("insert into user(userkey,username,createdate,activefl) values(?,?,NOW(),1)", params,
					conn, pstmt, rs);
			for (Object role : roles) {
				String roleid = ((JSONObject) role).getString("id");
				Object[] paramsForRole = { userid, roleid };
				result = update("insert into user_role(user_id,role_id) values(?,?)", paramsForRole, conn, pstmt);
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

	public int updateUser(String username, String id, JSONArray roles) throws Exception {
		String[] params = { username, id };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			conn.setAutoCommit(false);
			result = update("update user set username = ? where id = ?", params, conn, pstmt);
			String[] paramsForDelete = { id };
			result = update("delete from user_role where user_id=?", paramsForDelete, conn, pstmt);
			for (Object role : roles) {
				String roleid = ((JSONObject) role).getString("id");
				String[] paramsForRole = { id, roleid };
				result = update("insert into user_role(user_id,role_id) values(?,?)", paramsForRole, conn, pstmt);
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

	public int deleteUser(String id) throws Exception {
		String[] params = { id };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			conn.setAutoCommit(false);
			result = update("update user set activefl = 0 where id = ?", params, conn, pstmt);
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
