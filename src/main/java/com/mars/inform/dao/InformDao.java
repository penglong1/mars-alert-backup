package com.mars.inform.dao;

import com.mars.inform.entity.Inform;
import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

@Component
public class InformDao extends BaseDao {

    public List<Inform> getInformList(int page, int pageSize) throws Exception {
        List<Inform> list = new ArrayList<Inform>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT id, content, create_by, createtime FROM inform ORDER BY createtime DESC LIMIT ?, ?";
            Object[] params = {page, pageSize};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                Inform inform = new Inform();
                inform.setId(rs.getInt("id"));
                inform.setContent(rs.getString("content"));
                inform.setCreateBy(rs.getString("create_by"));
                inform.setCreateTime(rs.getString("createtime"));
                list.add(inform);
            }
            return list;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) rs.close();
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        }
    }

    public int getInformCount() throws Exception {
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        int result = 0;
        try {
            conn = getConnection();
            String sql = "SELECT count(1) as result FROM inform";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);
            if (rs.next()) {
                result = rs.getInt("result");
            }
            return result;
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) rs.close();
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        }
    }

    /**
     * 创建通知，返回自增ID
     */
    public int createInform(String content, String createBy) throws Exception {
        String[] params = {content, createBy};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            int result = insert(
                    "INSERT INTO inform(content, create_by, createtime) VALUES(?,?,now())",
                    params, conn, pstmt, rs);
            conn.commit();
            return result;
        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            if (rs != null) rs.close();
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        }
    }

    public int deleteInform(int id) throws Exception {
        String[] params = {String.valueOf(id)};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            int result = update("DELETE FROM inform WHERE id = ?", params, conn, pstmt);
            conn.commit();
            return result;
        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            if (rs != null) rs.close();
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        }
    }
}