package com.mars.alert.dao;

import com.mars.alert.entity.Signature;
import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
@Component
public class SignatureDao extends BaseDao {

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
	public List<Signature> getSignatures(int page, String signaturekey, String content, String starttime, String endtime,
			String createdby) throws Exception {
		List<Signature> signuatures = new ArrayList<Signature>();
		Object[] params = { signaturekey, content, starttime, endtime, createdby, page };
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			rs = query(
					"SELECT * FROM signature where signaturekey like CONCAT('%',?,'%') and content like CONCAT('%',?,'%') and createdate between ? and ? and createdby like CONCAT('%',?,'%')  and activefl=1 order by createdate desc limit ?,15",
					params,conn,pstmt);
			while (rs.next()) {
				Signature signature = new Signature();
				signature.setId(rs.getString("id"));
				signature.setSignaturekey(rs.getString("signaturekey"));
				signature.setCreatedby(rs.getString("createdby"));
				signature.setActivefl(rs.getString("activefl"));
				signature.setCreatedate(rs.getString("createdate"));
				signature.setContent(rs.getString("content"));
				signuatures.add(signature);
			}
		} catch (Exception e) {
			throw e;
		} finally {
			if(rs!=null) {
				rs.close();
			}
			if(pstmt!=null) {
				pstmt.close();
			}
			if(conn !=null) {
				conn.close();
			}
		}
		return signuatures;
	}

	public int getSignaturesCount(String id, String content, String starttime, String endtime, String createdby)
			throws Exception {
		int total = 0;
		String[] params = { id, content, starttime, endtime, createdby };
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			rs = query(
					"SELECT count(1) as countit FROM signature where signaturekey like CONCAT('%',?,'%') and content like CONCAT('%',?,'%') and createdate between ? and ? and createdby like CONCAT('%',?,'%')  and activefl='Y' ",
					params,conn,pstmt);
			while (rs.next()) {
				total = rs.getInt("countit");
			}
		} catch (Exception e) {
			throw e;
		} finally {
			if(rs!=null) {
				rs.close();
			}
			if(pstmt!=null) {
				pstmt.close();
			}
			if(conn !=null) {
				conn.close();
			}
		}

		return total;

	}

	public Signature getSignatureByID(String id) throws Exception {

		String[] params = { id };
		ResultSet rs = null;
		Connection conn = null;
		Signature signature = new Signature();
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			rs = query("select * from signature where id=?", params,conn,pstmt);
			while (rs.next()) {
				signature.setId(rs.getString("id"));
				signature.setSignaturekey(rs.getString("signaturekey"));
				signature.setCreatedby(rs.getString("createdby"));
				signature.setActivefl(rs.getString("activefl"));
				signature.setCreatedate(rs.getString("createdate"));
				signature.setContent(rs.getString("content"));
			}
		} catch (Exception e) {
			throw e;
		} finally {
			if(rs!=null) {
				rs.close();
			}
			if(pstmt!=null) {
				pstmt.close();
			}
			if(conn !=null) {
				conn.close();
			}
		}
		return signature;
	}

	public int createOneSignature(String content, String createdby, String signaturekey) throws Exception {
		String[] params = { signaturekey, content, createdby };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			result = update(
					"insert into signature(signaturekey,content,createdby,createdate,activefl) values(?,?,?,NOW(),1)",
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

	public int deleteOneSignature(String id) throws Exception {
		String[] params = { id };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			result = update("update signature set activefl =0 where id = ?", params,conn,pstmt);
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

	public int updateSignatrue(String id, String content) throws Exception {
		String[] params = { content, id };
		Connection conn = null;
		int result  = 0;
		PreparedStatement pstmt = null;
		try {
		conn = getConnection();
		result= update("update signature set content=? where id=?", params,conn,pstmt);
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
}
