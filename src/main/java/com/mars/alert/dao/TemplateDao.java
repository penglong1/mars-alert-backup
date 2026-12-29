package com.mars.alert.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import com.mars.alert.entity.AlertGroup;
import com.mars.alert.entity.Assigner;
import com.mars.alert.entity.BasicSession;
import com.mars.alert.entity.Signature;
import com.mars.alert.entity.Template;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@Component
public class TemplateDao extends BaseDao {

	public List<Template> getTemplates(int page, String templatekey, String content, String starttime, String endtime,
			String createdby, String signature, String name) throws Exception {
		Object[] params = { templatekey, content, starttime, endtime, createdby, signature, name, page };
		List<Template> templates = new ArrayList<Template>();
		Connection conn = null;
		ResultSet rs = null;
		PreparedStatement pstmt = null;

		ResultSet rs2 = null;
		PreparedStatement pstmt2 = null;

		try {
			conn = getConnection();
			rs = query(
					"SELECT  distinct A.* ,B.signaturekey as signaturekey , B.content as signature_content ,B.activefl as signature_activefl FROM template A,signature B where A.templatekey like CONCAT('%',?,'%')  and  A.content like CONCAT('%',?,'%')  and A.createdate between ? and ? and A.createdby like CONCAT('%',?,'%') and A.signature_id = B.id and B.content like CONCAT('%',?,'%') and A.activefl=1 and A.name like CONCAT('%',?,'%') order by A.createdate desc  limit ?,15",
					params, conn, pstmt);
			while (rs.next()) {
				Template template = new Template();
				List<Assigner> assigners = new ArrayList<Assigner>();
				Signature signature2 = new Signature();
				template.setActivefl(rs.getString("activefl"));
				template.setContent(rs.getString("content"));
				template.setCreatedate(rs.getString("createdate"));
				template.setCreatedby(rs.getString("createdby"));
				template.setId(rs.getString("id"));
				template.setTemplatekey(rs.getString("templatekey"));
				template.setName(rs.getString("name"));
				signature2.setActivefl(rs.getString("signature_activefl"));
				signature2.setId(rs.getString("signature_id"));
				signature2.setSignaturekey(rs.getString("signaturekey"));
				signature2.setContent(rs.getString("signature_content"));
				template.setSignature(signature2);
				Object[] params2 = { rs.getString("id") };
				rs2 = query(
						"SELECT distinct B.*FROM template_alertgroup A,alertgroup B WHERE A.alertgroup_id=B.id AND A.template_id=?",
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
						"SELECT distinct B.*FROM template_basicsession A,basicsession B WHERE A.basicsession_id=B.id AND A.template_id=?",
						params2, conn, pstmt2);
				while (rs2.next()) {
					BasicSession session = new BasicSession();
					session.setId(rs2.getString("id"));
					session.setBasicsessionkey(rs2.getString("basicsessionkey"));;
					session.setActivefl(rs2.getString("activefl"));
					session.setCreatedate(rs2.getString("createdate"));
					session.setCreatedby(rs2.getString("createdby"));
					session.setDestination(rs2.getString("destination"));
					session.setName(rs2.getString("name"));
					session.setType(rs2.getString("type"));
					session.setKey("基-" + rs2.getString("id"));
					assigners.add(session);
				}
				template.setAssigners(assigners);
				templates.add(template);
				}
			return templates;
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

	public int getTemplatesCount(String templatekey, String content, String starttime, String endtime, String createdby,
			String signature, String name) throws Exception {
		int total = 0;
		Object[] params = { templatekey, content, starttime, endtime, createdby, signature, name };
		ResultSet rs = null;
		Connection conn = null;
		PreparedStatement pstmt = null;

		try {
			conn = getConnection();
			rs = query(
					"select count(1) as countit from(SELECT distinct A.*  FROM template A,signature B where A.templatekey like CONCAT('%',?,'%')  and  A.content like CONCAT('%',?,'%')  and A.createdate between ? and ? and A.createdby like CONCAT('%',?,'%') and A.signature_id = B.id and B.content like CONCAT('%',?,'%') and A.activefl=1 and A.name like CONCAT('%',?,'%')) AA ",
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
	
	
	public int createOneTemplate(String content,String signatureid,String createdby,String templatekey,String name,JSONArray assigners) throws Exception {
		String[] params = {  content, signatureid, createdby, templatekey, name };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			conn = getConnection();
			conn.setAutoCommit(false);
			result = insert(
					"insert into template(content,signature_id,createdby,createdate,activefl,templatekey,name) values(?,?,?,NOW(),1,?,?)",
					params, conn, pstmt,rs);
			
			for (Object assigner : assigners) {
				Object[] params2 = {   result, ((JSONObject)assigner).getString("id") };
				if(((JSONObject) assigner).containsKey("type")) {
					result = update(
							"insert into template_basicsession(template_id,basicsession_id) values(?,?)",
							params2, conn, pstmt);
				}else {
					result = update(
							"insert into template_alertgroup(template_id,alertgroup_id) values(?,?)",
							params2, conn, pstmt);
				}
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
	
	
	public int deleteOneTemplate(String id) throws Exception {
		String[] params = {  id };
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			conn.setAutoCommit(false);
			result = update(
					"update template set activefl =0 where id = ?",
					params, conn, pstmt);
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

	public int updateTemplate(String id, String content,String signatureid,String name,JSONArray assigners) throws Exception {
		String[] params = {  content, signatureid, name , id};
		String[] params2 = {id};
		int result = 0;
		Connection conn = null;
		PreparedStatement pstmt = null;
		try {
			conn = getConnection();
			conn.setAutoCommit(false);
			result = update(
					"update template set content=?,signature_id=?,name=? where id=?",
					params, conn, pstmt);
			result = update(
					"delete from template_basicsession where template_id=?",
					params2, conn, pstmt);
			result = update(
					"delete from template_alertgroup where template_id=?",
					params2, conn, pstmt);
			for (Object assigner : assigners) {
				String[] params3 = {   id, ((JSONObject)assigner).getString("id") };
				if(((JSONObject) assigner).containsKey("type")) {
					result = update(
							"insert into template_basicsession(template_id,basicsession_id) values(?,?)",
							params3, conn, pstmt);
				}else {
					result = update(
							"insert into template_alertgroup(template_id,alertgroup_id) values(?,?)",
							params3, conn, pstmt);
				}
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
