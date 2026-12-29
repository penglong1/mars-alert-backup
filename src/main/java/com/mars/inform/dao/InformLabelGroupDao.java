package com.mars.inform.dao;

import com.mars.inform.entity.InformLabelGroup;
import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

@Component
public class InformLabelGroupDao extends BaseDao {

    public List<InformLabelGroup> getGroupsByLabelId(int labelId) throws Exception {
        List<InformLabelGroup> list = new ArrayList<InformLabelGroup>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT id, label_id, group_id, create_by, createtime FROM inform_label_group WHERE label_id = ?";
            Object[] params = {String.valueOf(labelId)};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                InformLabelGroup group = new InformLabelGroup();
                group.setId(rs.getInt("id"));
                group.setLabelId(rs.getInt("label_id"));
                group.setGroupId(rs.getString("group_id"));
                group.setCreateBy(rs.getString("create_by"));
                group.setCreateTime(rs.getString("createtime"));
                list.add(group);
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

    public int createLabelGroup(int labelId, String groupId, String createBy) throws Exception {
        String[] params = {String.valueOf(labelId), groupId, createBy};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            int result = insert(
                    "INSERT INTO inform_label_group(label_id, group_id, create_by, createtime) VALUES(?,?,?,now())",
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

    public int deleteByLabelId(int labelId) throws Exception {
        String[] params = {String.valueOf(labelId)};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            int result = update("DELETE FROM inform_label_group WHERE label_id = ?", params, conn, pstmt);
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

    public int deleteById(int id) throws Exception {
        String[] params = {String.valueOf(id)};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            int result = update("DELETE FROM inform_label_group WHERE id = ?", params, conn, pstmt);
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