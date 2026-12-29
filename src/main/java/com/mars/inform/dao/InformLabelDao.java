package com.mars.inform.dao;

import com.mars.inform.entity.InformLabel;
import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

@Component
public class InformLabelDao extends BaseDao {

    public List<InformLabel> getLabelList() throws Exception {
        List<InformLabel> list = new ArrayList<InformLabel>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT id, label, create_by, createtime FROM inform_label ORDER BY createtime DESC";
            Object[] params = {};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                InformLabel label = new InformLabel();
                label.setId(rs.getInt("id"));
                label.setLabel(rs.getString("label"));
                label.setCreateBy(rs.getString("create_by"));
                label.setCreateTime(rs.getString("createtime"));
                list.add(label);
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

    public int createLabel(String label, String createBy) throws Exception {
        String[] params = {label, createBy};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            int result = insert(
                    "INSERT INTO inform_label(label, create_by, createtime) VALUES(?,?,now())",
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

    public int deleteLabel(int id) throws Exception {
        String[] params = {String.valueOf(id)};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            int result = update("DELETE FROM inform_label WHERE id = ?", params, conn, pstmt);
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