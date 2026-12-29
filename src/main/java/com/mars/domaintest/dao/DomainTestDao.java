package com.mars.domaintest.dao;

import com.mars.complain.entity.Complain;
import com.mars.domaintest.entity.DomainTest;
import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

@Component
public class DomainTestDao extends BaseDao {

    public int createDomainTest(String domaintest_id ,String template,String createdby) throws Exception {
        String[] params = {domaintest_id,template, createdby};
        int result = 1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "insert into domaintest(domaintest_id,template,createdby ,createdate_ts) " +
                            "          values(?,?,?,unix_timestamp(now()))",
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

    public List<DomainTest> getDomainTests(int page, String domaintestId, String url, String name) throws Exception{

        List<DomainTest> domainTests = new ArrayList<DomainTest>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT template,createdby,domaintest_id,from_unixtime(createdate_ts) as createdate  from domaintest ";
            sql += "where domaintest_id like CONCAT('%',?,'%') and template like CONCAT('%',?,'%') and template  like CONCAT('%',?,'%')";
           if (page >= 0) {
                sql += " limit ?,15";
               Object[] params = {domaintestId,url,name,page};
               rs = query(sql, params, conn, pstmt);

            } else {
               Object[] params = {domaintestId,url,name};
               rs = query(sql, params, conn, pstmt);
            }

            while (rs.next()) {
                DomainTest domainTest = new DomainTest();
                domainTest.setCreatedate(rs.getString("createdate"));
                domainTest.setCreatedby(rs.getString("createdby"));
                domainTest.setDomaintest_id(rs.getString("domaintest_id"));
                domainTest.setTemplate(rs.getString("template"));
                domainTests.add(domainTest);
            }
            return domainTests;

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



    public int getDomainTestsCounts(String domaintestId, String url,String name) throws Exception{
       int count = 0;
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT count(1)  as result from domaintest ";
            sql += "where domaintest_id like CONCAT('%',?,'%') and template like CONCAT('%',?,'%') and template  like CONCAT('%',?,'%')";
                Object[] params = {domaintestId,url,name};
                rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
               count = rs.getInt("result");
            }
            return count;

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

    public int delete(String domaintestId)throws Exception {

        String[] params = {domaintestId };
        int result = -1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "delete from domaintest where domaintest_id = ?",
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

    public int updateDomainTest(String domaintestId, String template) throws Exception{
        String[] params = {template,domaintestId };
        int result = -1;
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            result = insert(
                    "update domaintest set template = ? where domaintest_Id=?",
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
}}

