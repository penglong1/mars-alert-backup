package com.mars.ticket.dao;

import com.mars.ticket.entity.TicketLabelCountDto;
import com.mars.ticket.entity.TicketLabelCountVo;
import com.mars.ticket.entity.TicketLabelTrendDto;
import com.mars.util.BaseDao;
import com.mars.util.TimeUtil;
import org.joda.time.DateTime;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Repository
public class TicketLabelDao extends BaseDao {

    public TicketLabelCountDto countTicketLabel(long startDate, long endDate, int page, int pageSize) throws SQLException {
        TicketLabelCountDto ticketLabelCountDto = new TicketLabelCountDto();
        List<TicketLabelCountVo> ticketLabelCountVoList = new ArrayList<>();
        int rows = 0;

        Connection connection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;
        ResultSet countRS = null;

        String sql = "select reason_label label,count(*) number from ticket\n" +
                "where createdate_ts between ? and ? \n" +
                "group by reason_label\n" +
                "order by count(*) desc\n" +
                "limit ?,?;";

        String countSql = "select count(*) rows_count\n" +
                "from (select reason_label\n" +
                "      from ticket\n" +
                "      where createdate_ts between ? and ?\n" +
                "      group by reason_label) as sub;";

        Object[] params = new Object[]{startDate, endDate, (page - 1) * pageSize, pageSize};

        Object[] countParams = new Object[]{startDate, endDate};

        try {
            connection = getConnection();
            resultSet = query(sql, params, connection, preparedStatement);
            countRS = query(countSql, countParams, connection, preparedStatement);
            while (resultSet.next()) {
                TicketLabelCountVo ticketLabelCountVo = new TicketLabelCountVo();
                ticketLabelCountVo.setLabel(resultSet.getString("label"));
                ticketLabelCountVo.setNumber(resultSet.getInt("number"));
                ticketLabelCountVoList.add(ticketLabelCountVo);
            }

            while (countRS.next()) {
                rows = countRS.getInt("rows_count");
            }

        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (resultSet != null) {
                resultSet.close();
            }
            if (countRS != null) {
                countRS.close();
            }
            if (connection != null) {
                connection.close();
            }
        }

        ticketLabelCountDto.setTicketLabelCountVos(ticketLabelCountVoList);
        ticketLabelCountDto.setRows(rows);
        return ticketLabelCountDto;
    }

    public Map<String, Integer> getLabelsTrend(TicketLabelTrendDto ticketLabelTrendDto) throws SQLException {
        Connection connection = null;
        PreparedStatement preparedStatement = null;
        ResultSet resultSet = null;

        Map<String, Integer> result = new HashMap<>();

        // 解析 startDate 并转换为下一天的开始时间戳
        long startTimestamp = TimeUtil.getCurrentDayTimestamp(ticketLabelTrendDto.getDate().get(0)) / 1000;

        // 解析 endDate 并转换为下一天的开始时间戳
        long endTimestamp = TimeUtil.getNextDayTimestamp(ticketLabelTrendDto.getDate().get(1)) / 1000;

        // 生成IN条件的占位符（如?, ?, ?）
        StringBuilder inClause = new StringBuilder();
        for (int i = 0; i < ticketLabelTrendDto.getLabels().size(); i++) {
            if (i > 0) {
                inClause.append(", ");
            }
            inClause.append("?");
        }

        // 拼接完整SQL
        String sql = "select reason_label, " +
                "FROM_UNIXTIME(createdate_ts, '%Y-%m-%d') createdate, " +
                "count(*) number " +
                "from ticket " +
                "where createdate_ts between ? and ? " +
                "and reason_label in (" + inClause.toString() + ") " +  // 插入动态生成的占位符
                "group by reason_label, FROM_UNIXTIME(createdate_ts, '%Y-%m-%d') " +
                "order by count(*) desc";

        List<String> params = new ArrayList<>();
        params.add(startTimestamp + "");
        params.add(endTimestamp + "");
        params.addAll(ticketLabelTrendDto.getLabels());

        try {
            connection = getConnection();
            resultSet = query(sql, params, connection, preparedStatement);
            while (resultSet.next()) {
                result.put(resultSet.getString("reason_label") + "-" + resultSet.getString("createdate"), resultSet.getInt("number"));
            }
        } catch (Exception e) {
            throw new RuntimeException(e);
        }finally {
            if (resultSet != null) {
                resultSet.close();
            }
            if (connection != null) {
                connection.close();
            }
        }

        return result;
    }


}
