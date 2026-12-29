package com.mars.util;

import java.sql.*;
import java.util.List;

import com.mars.util.C3p0Utils;
import com.mars.util.MarsUtil;
import org.slf4j.LoggerFactory;

public class BaseDao {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    // 创建jdbc要用到的类属性

    public Connection getConnection() {
        return C3p0Utils.getConnection();
    }

    public Connection getMarsConnection() {
        return C3p0Utils.getConnection(true);
    }

    // 创建一个通用的查询方法 传递一条String sql语句 和一个Object[]数组， 返回一个查询结果的集合
    // object 里面装了 sql许多的 ？变量 。 目的：防止sql注入（ 就是 （"select * from admin where name=?
    // and pwd=?",new Object[]{name,pwd}） ）
    public ResultSet query(String sql, Object[] object, Connection conn, PreparedStatement pstmt) throws Exception {
        ResultSet rs = null;
        try {
            pstmt = conn.prepareStatement(sql); // 创建一个预编译通道 对象
            if (object == null) { // 判断一下 object 是否为空 如果为空直接执行sql语句
                rs = pstmt.executeQuery();
                return rs;
            } else { // 如果不为空 循环给所有的 ‘？’赋值（‘？’的下标是从 1 开始的）
                for (int i = 0; i < object.length; i++) {
                    pstmt.setObject(i + 1, object[i]);
                }
                if ("on".equalsIgnoreCase(MarsUtil.getPropertiesValue("params.BaseDao.showSql"))) {
                    logger.info(pstmt.toString());
                }
                rs = pstmt.executeQuery(); // 最后执行executeQuery()方法 执行sql语句
                return rs; // 返回 查询信息的集合
            }

        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }

    }

    public ResultSet query(String sql, List<String> object, Connection conn, PreparedStatement pstmt) throws Exception {
        ResultSet rs = null;
        try {
            pstmt = conn.prepareStatement(sql); // 创建一个预编译通道 对象
            if (object == null) { // 判断一下 object 是否为空 如果为空直接执行sql语句
                rs = pstmt.executeQuery();
                return rs;
            } else { // 如果不为空 循环给所有的 ‘？’赋值（‘？’的下标是从 1 开始的）
                for (int i = 0; i < object.size(); i++) {
                    pstmt.setObject(i + 1, object.get(i));
                }
                if ("on".equalsIgnoreCase(MarsUtil.getPropertiesValue("params.BaseDao.showSql"))) {
                    System.out.println(pstmt.toString());
                }
                rs = pstmt.executeQuery(); // 最后执行executeQuery()方法 执行sql语句
                return rs; // 返回 查询信息的集合
            }

        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }

    }
    // 以下方法原理相同

    // 创建一个通用的增、删、改的方法 传递一条String sql语句 和一个Object[] 数组， 返回受影响行数
    public int insert(String sql, Object[] object, Connection conn, PreparedStatement pstmt, ResultSet rs) throws Exception {
        int primarykey = -1;
        try {
            pstmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            if (object == null || object.equals("")) {
                int count = pstmt.executeUpdate();
                return count;
            } else {
                for (int i = 0; i < object.length; i++) {
                    pstmt.setObject(i + 1, object[i]);
                }
                if ("on".equalsIgnoreCase(MarsUtil.getPropertiesValue("params.BaseDao.showSql"))) {
                    System.out.println(pstmt.toString());
                }
                pstmt.executeUpdate();
                rs = pstmt.getGeneratedKeys();
                if (rs.next()) {
                    primarykey = rs.getInt(1);
                }
                return primarykey;
            }
        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }

    }


    /**
     * 通用批量插入方法
     *
     * @param sql        SQL语句（带占位符，如 INSERT INTO table (col1, col2) VALUES (?, ?)）
     * @param paramsList 参数列表（每个Object[]对应一组参数）
     * @param conn       数据库连接（需外部管理事务）
     * @return 受影响的总行数
     */
    public int batchInsert(String sql, List<Object[]> paramsList, Connection conn) throws SQLException {
        PreparedStatement pstmt = null;
        boolean originalAutoCommit = false; // 保存原始自动提交状态
        try {
            // 1. 禁用自动提交（开启事务）
            originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);

            // 2. 创建 PreparedStatement
            pstmt = conn.prepareStatement(sql);

            // 3. 设置批量参数
            for (Object[] params : paramsList) {
                if (params != null) {
                    for (int i = 0; i < params.length; i++) {
                        pstmt.setObject(i + 1, params[i]);
                    }
                    pstmt.addBatch();
                }
            }

            // 4. 日志输出（可选）
            if ("on".equalsIgnoreCase(MarsUtil.getPropertiesValue("params.BaseDao.showSql"))) {
                System.out.println("Batch SQL: " + sql);
                System.out.println("Params count: " + paramsList.size());
            }

            // 5. 执行批处理
            int[] batchResult = pstmt.executeBatch();

            // 6. 计算总行数
            int totalRows = 0;
            for (int rows : batchResult) {
                if (rows == Statement.SUCCESS_NO_INFO) {
                    totalRows += 1;
                }
            }

            // 7. 提交事务
            conn.commit();
            return totalRows;

        } catch (SQLException e) {
            // 8. 回滚事务
            if (conn != null && !conn.isClosed()) {
                try {
                    conn.rollback();
                } catch (SQLException ex) {
                    ex.printStackTrace();
                }
            }
            throw e;
        } finally {
            // 9. 恢复原始自动提交状态
            if (conn != null && !conn.isClosed()) {
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }

            // 10. 关闭 PreparedStatement
            if (pstmt != null) {
                try {
                    pstmt.close();
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }
        }
    }

    public int update(String sql, Object[] object, Connection conn, PreparedStatement pstmt) throws Exception {
        try {
            pstmt = conn.prepareStatement(sql);
            if (object == null || object.equals("")) {
                int count = pstmt.executeUpdate();
                return count;
            } else {
                for (int i = 0; i < object.length; i++) {
                    pstmt.setObject(i + 1, object[i]);
                }
                if ("on".equalsIgnoreCase(MarsUtil.getPropertiesValue("params.BaseDao.showSql"))) {
                    System.out.println(pstmt.toString());
                }
                int count = pstmt.executeUpdate();
                return count;
            }
        } catch (Exception e) {
            e.printStackTrace();
            throw e;
        }

    }

}
