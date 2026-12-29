package com.mars.inform.dao;

import com.mars.inform.entity.InformTask;
import com.mars.util.BaseDao;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;

@Component
public class InformTaskDao extends BaseDao {

    public List<InformTask> getTasksByInformId(int informId) throws Exception {
        List<InformTask> list = new ArrayList<InformTask>();
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT id, inform_id, group_id, status FROM inform_task WHERE inform_id = ?";
            Object[] params = {String.valueOf(informId)};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                InformTask task = new InformTask();
                task.setId(rs.getInt("id"));
                task.setInformId(rs.getInt("inform_id"));
                task.setGroupId(rs.getString("group_id"));
                task.setStatus(rs.getInt("status"));
                list.add(task);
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

    /**
     * 获取通知的任务统计 (已通知数, 总任务数)
     */
    public int[] getTaskProgress(int informId) throws Exception {
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;
        try {
            conn = getConnection();
            String sql = "SELECT count(1) as total, sum(case when status = 1 then 1 else 0 end) as done FROM inform_task WHERE inform_id = ?";
            Object[] params = {String.valueOf(informId)};
            rs = query(sql, params, conn, pstmt);
            if (rs.next()) {
                return new int[]{rs.getInt("total"), rs.getInt("done")};
            }
            return new int[]{0, 0};
        } catch (Exception e) {
            throw e;
        } finally {
            if (rs != null) rs.close();
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        }
    }

    public void createTask(int informId, String groupId) throws Exception {
        String[] params = {String.valueOf(informId), groupId};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            insert("INSERT INTO inform_task(inform_id, group_id, status) VALUES(?,?,0)",
                    params, conn, pstmt, rs);
            conn.commit();
        } catch (Exception e) {
            conn.rollback();
            throw e;
        } finally {
            if (rs != null) rs.close();
            if (pstmt != null) pstmt.close();
            if (conn != null) conn.close();
        }
    }

    public int updateStatus(int id, int status) throws Exception {
        String[] params = {String.valueOf(status), String.valueOf(id)};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            int result = update("UPDATE inform_task SET status = ? WHERE id = ?", params, conn, pstmt);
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

    public int deleteByInformId(int informId) throws Exception {
        String[] params = {String.valueOf(informId)};
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            int result = update("DELETE FROM inform_task WHERE inform_id = ?", params, conn, pstmt);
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