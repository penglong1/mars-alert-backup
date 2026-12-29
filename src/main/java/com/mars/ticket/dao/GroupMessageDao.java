package com.mars.ticket.dao;

import com.mars.ticket.entity.GroupMessageKeywordsAlertDto;
import com.mars.ticket.entity.GroupMessageStatisticsDto;
import com.mars.util.BaseDao;
import com.mars.util.ConstValues;
import org.joda.time.DateTime;
import org.joda.time.format.DateTimeFormat;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

@Repository
public class GroupMessageDao extends BaseDao {

    public void saveGroupMessage(String groupNumber, String senderNumber, int isInner, int isInnerGroup, String displayName, String content) throws Exception {
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;

        DateTime createDate = DateTime.now();

        DateTime dateTime = createDate.withMinuteOfHour(createDate.getMinuteOfHour() / 5 * 5);

        // 生成不同粒度的统计时间字符串
        String countDate = dateTime.toString(DateTimeFormat.forPattern("yyyy-MM-dd HH:mm"));  // 分钟粒度
        String countHour = dateTime.toString(DateTimeFormat.forPattern("yyyy-MM-dd HH:00"));    // 小时粒度
        String countDay = dateTime.toString(DateTimeFormat.forPattern("yyyy-MM-dd"));      // 天粒度

        //如果是客户，senderNumber设置为0，方便统计
        if (isInner == 0 && !ConstValues.tamToSenderNumberMap.containsKey(senderNumber)) {
            senderNumber = "0";
        }

        if (ConstValues.tamToSenderNumberMap.containsKey(senderNumber)) {
            isInner = 1;
        }

        Object[] params = {groupNumber, senderNumber, displayName, isInner, isInnerGroup, content, createDate.toString(DateTimeFormat.forPattern("yyyy-MM-dd HH:mm:ss")), countDate, countHour, countDay};

        try {
            conn = getConnection();
            conn.setAutoCommit(false);
            String sql = "insert into group_message(group_number,sender_number,display_name,is_inner,is_inner_group,content,create_date,count_date,count_hour,count_day) values(?,?,?,?,?,?,?,?,?,?)";
            logger.info(sql);
            insert(sql, params, conn, pstmt, rs);
            conn.commit();
        } catch (Exception e) {
            conn.rollback();
            throw new RuntimeException(e);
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


    public List<GroupMessageStatisticsDto> getGroupMessageByTime(String startTime, String endTime, int granularity) throws SQLException {
        Connection conn = null;
        ResultSet rs = null;
        PreparedStatement pstmt = null;

        List<GroupMessageStatisticsDto> result = new ArrayList<>();

        try {
            conn = getConnection();

            // 根据粒度确定时间字段
            String timeField;
            if (granularity == 5) {
                timeField = "count_date";
            } else if (granularity == 60) {
                timeField = "count_hour";
            } else {
                timeField = "count_day";
            }

            // 动态构建 SQL
            String sql = String.format(
                    "SELECT %s as time_granularity , is_inner, sender_number, COUNT(*) AS statistics_number " +
                            "FROM group_message " +
                            "WHERE create_date BETWEEN ? AND ? " +
                            "GROUP BY %s, is_inner, sender_number " +
                            "ORDER BY %s;",
                    timeField, timeField, timeField
            );


            logger.info(sql);

            Object[] params = {startTime, endTime};
            rs = query(sql, params, conn, pstmt);

            while (rs.next()) {
                GroupMessageStatisticsDto groupMessageStatisticsDto = new GroupMessageStatisticsDto();
                groupMessageStatisticsDto.setTimeGranularity(rs.getString("time_granularity"));
                groupMessageStatisticsDto.setIsInner(rs.getInt("is_inner"));
                groupMessageStatisticsDto.setSenderNumber(rs.getString("sender_number"));
                groupMessageStatisticsDto.setGroupMessageNumber(rs.getInt("statistics_number"));
                result.add(groupMessageStatisticsDto);
            }

            return result;

        } catch (Exception e) {
            throw new RuntimeException(e);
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


    public List<GroupMessageKeywordsAlertDto> getKeywordsAlert(DateTime startDate, DateTime endDate) throws Exception {
        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            conn = getConnection();
            String sql = "select alertwords.keywords, count(*) keywords_num,alertwords.frequency\n" +
                    "from (select content\n" +
                    "      from group_message\n" +
                    "      where create_date between ? and ? \n" +
                    "        and is_inner = 0\n" +
                    "        and is_inner_group = 0) message\n" +
                    "         join group_message_alert_keywords alertwords\n" +
                    "              on message.content like concat('%', keywords, '%')\n" +
                    "group by alertwords.keywords, alertwords.frequency\n" +
                    "having count(*) >= alertwords.frequency;";

            Object[] params = {startDate.toString(), endDate.toString()};
            rs = query(sql, params, conn, pstmt);
            List<GroupMessageKeywordsAlertDto> keywordsAlertDtos = new ArrayList<>();
            while (rs.next()) {
                GroupMessageKeywordsAlertDto keywordsAlertDto = new GroupMessageKeywordsAlertDto();
                //keywordsAlertDto.setGroupNumber(rs.getString("group_number"));
                keywordsAlertDto.setKeywords(rs.getString("keywords"));
                keywordsAlertDto.setAlertNumber(rs.getInt("keywords_num"));
                keywordsAlertDto.setFrequency(rs.getInt("frequency"));
                keywordsAlertDtos.add(keywordsAlertDto);
            }
            return keywordsAlertDtos;
        } catch (Exception e) {
            throw new RuntimeException(e);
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

}
