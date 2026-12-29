package com.mars.ticket.dao;

import com.mars.ticket.entity.GroupMessageAlertKeywords;
import com.mars.ticket.entity.KeywordsPageDto;
import com.mars.util.BaseDao;
import org.joda.time.DateTime;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;
import org.springframework.stereotype.Repository;

import java.sql.*;

@Repository
public class GroupMessageAlertKeywordsDao extends BaseDao {

    private static final DateTimeFormatter DATE_TIME_FORMATTER =
            DateTimeFormat.forPattern("yyyy-MM-dd HH:mm:ss");

    public Integer saveGroupMessageAlertKeywords(Integer id, String keywords, Integer frequency, String createBy) throws SQLException {

        Connection connection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        boolean isUpdate = (id != null && id > 0); // 判断是否为更新操作

        try {
            connection = getConnection();
            String sql;
            Object[] params;
            int result;

            if (isUpdate) {
                sql = "UPDATE group_message_alert_keywords SET keywords = ?, frequency = ? WHERE id = ?";
                params = new Object[]{keywords, frequency, id};
                result = update(sql, params, connection, preparedStatement);
            } else {
                sql = "insert into group_message_alert_keywords (keywords,frequency,create_by) values(?,?,?)";
                params = new Object[]{keywords, frequency, createBy};
                result = insert(sql, params, connection, preparedStatement, resultSet);
            }

            return result;
        } catch (SQLException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (resultSet != null) {
                resultSet.close();
            }
            if (preparedStatement != null) {
                preparedStatement.close();
            }
            if (connection != null) {
                connection.close();
            }
        }
    }


    public KeywordsPageDto listKeywordsPage(Integer page, Integer pageSize) throws Exception {
        Connection connection = null;
        PreparedStatement preparedStatement = null;
        ResultSet rs = null;
        ResultSet totalRs = null;

        try {
            connection = getConnection();
            Object[] params = {(page - 1) * pageSize, pageSize};
            String sql = "select id,keywords,frequency,create_date,update_date,create_by from group_message_alert_keywords limit ?,?";
            String countSql = "select count(*) total from group_message_alert_keywords";

            rs = query(sql, params, connection, preparedStatement);
            totalRs = query(countSql, new Object[]{}, connection, preparedStatement);

            KeywordsPageDto keywordsPageDto = new KeywordsPageDto();

            while (rs.next()) {
                GroupMessageAlertKeywords keywords = new GroupMessageAlertKeywords();
                keywords.setId(rs.getInt("id"));
                keywords.setKeywords(rs.getString("keywords"));
                keywords.setFrequency(rs.getInt("frequency"));
                Timestamp createTimestamp = rs.getTimestamp("create_date");
                Timestamp updateTimestamp = rs.getTimestamp("update_date");

                // 处理创建时间
                if (createTimestamp != null) {
                    DateTime createDateTime = new DateTime(createTimestamp.getTime()); // 转换为Joda-Time对象
                    keywords.setCreateDate(createDateTime.toString(DATE_TIME_FORMATTER));
                } else {
                    keywords.setCreateDate(null); // 或空字符串
                }

                // 处理更新时间
                if (updateTimestamp != null) {
                    DateTime updateDateTime = new DateTime(updateTimestamp.getTime());
                    keywords.setUpdateDate(updateDateTime.toString(DATE_TIME_FORMATTER));
                } else {
                    keywords.setUpdateDate(null); // 或空字符串
                }

                keywords.setCreateBy(rs.getString("create_by"));
                keywordsPageDto.getKeywordsList().add(keywords);
            }

            if (totalRs.next()) {
                keywordsPageDto.setTotal(totalRs.getInt("total"));
            }

            return keywordsPageDto;
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (rs != null) {
                rs.close();
            }
            if (totalRs != null) {
                totalRs.close();
            }
            if (preparedStatement != null) {
                preparedStatement.close();
            }
            if (connection != null) {
                connection.close();
            }
        }
    }


    public Integer deleteKeywords(Integer id) throws Exception {
        Connection connection = null;
        PreparedStatement preparedStatement = null;
        try {
            connection = getConnection();
            String sql = "delete from group_message_alert_keywords where id = ?";
            Object[] params = {id};
            return update(sql, params, connection, preparedStatement);
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (preparedStatement != null) {
                preparedStatement.close();
            }
            if (connection != null) {
                connection.close();
            }
        }

    }

}
