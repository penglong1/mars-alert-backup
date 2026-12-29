package com.mars.ai.dao;

import com.mars.ticket.entity.Tam;
import com.mars.util.BaseDao;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.springframework.stereotype.Component;

import java.sql.*;
@Component
public class AiDao extends BaseDao {

    public  JSONObject queryBysql(String sql) throws SQLException {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;
        try {
            conn = getMarsConnection(); // 假设已实现
            pstmt = conn.prepareStatement(sql); // 注意：这里不支持动态参数传入，如果后面要支持参数请修改
            rs = pstmt.executeQuery();
            // 获取结果集元信息：字段名、类型等
            ResultSetMetaData metaData = rs.getMetaData();
            int columnCount = metaData.getColumnCount();
            JSONArray resultArray = new JSONArray();
            // 遍历每一条记录
            while (rs.next()) {
                JSONObject rowJson = new JSONObject();
                for (int i = 1; i <= columnCount; i++) {
                    String columnName = metaData.getColumnName(i);
                    Object value = rs.getObject(i);
                    // 把 null 转成 JSON null（保持一致性）
                    rowJson.put(columnName, value == null ? null : value);
                }
                resultArray.add(rowJson);
            }
            // 返回结果：通常是一个数组，但如果你希望包装成对象，也可以加 key
            JSONObject response = new JSONObject();
            response.put("data", resultArray); // 可选：加一层 data 包装

            return response;
        } catch (Exception e) {
            // 可以记录日志，避免暴露堆栈
            JSONObject errorJson = new JSONObject();
            errorJson.put("error", e.getMessage());
            errorJson.put("sql", sql);
            return errorJson;
        } finally {
            // 优雅关闭资源
            if (rs != null) try { rs.close(); } catch (SQLException ignored) {}
            if (pstmt != null) try { pstmt.close(); } catch (SQLException ignored) {}
            if (conn != null) try { conn.close(); } catch (SQLException ignored) {}
        }
    }


}
