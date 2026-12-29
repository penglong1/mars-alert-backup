package com.mars.ticket.dao;

import com.mars.ticket.entity.TimeOut;
import com.mars.util.BaseDao;
import org.joda.time.DateTime;
import org.springframework.stereotype.Repository;
import org.springframework.util.StringUtils;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

@Repository
public class TimeOutDao extends BaseDao {

    public int insertTimeOut(TimeOut timeOut) {
        Connection connection = null;
        PreparedStatement ps = null;
        ResultSet rs = null;

        String sql = "insert into timeout_count (tam,timeout_type,timeout_time,create_time) values(?,?,?,?)";
        Object[] params = {timeOut.getTam(), timeOut.getTimeOutType(), timeOut.getTimeOutTime(), timeOut.getCreateTime()};
        try {
            connection = getConnection();
            ps = connection.prepareStatement(sql);
            return insert(sql, params, connection, ps, rs);
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (rs != null) {
                try {
                    rs.close();
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            }
            if (ps != null) {
                try {
                    ps.close();
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            }
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            }
        }

    }


    public Map<String, Integer> countTimeOut(String startDate, String endDate) {
        Connection connection = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        String sql = "select tam,timeout_time,count(*) counts from timeout_count\n" +
                "where timeout_time between ? and ?\n" +
                "group by tam,timeout_time\n";
        Object[] params = {startDate, endDate};
        Map<String, Integer> resultMap = new HashMap<String, Integer>();
        try {
            connection = getConnection();
            rs = query(sql, params, connection, ps);
            while (rs.next()) {
                String tam = rs.getString("tam");
                String timeoutTime = rs.getString("timeout_time");
                Integer count = rs.getInt("counts");
                if (!StringUtils.isEmpty(tam)) {
                    resultMap.put(tam + "-" + timeoutTime, count);
                }
            }

        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (rs != null) {
                try {
                    rs.close();
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            }
            if (ps != null) {
                try {
                    ps.close();
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            }
            if (connection != null) {
                try {
                    connection.close();
                } catch (SQLException e) {
                    throw new RuntimeException(e);
                }
            }
        }
        return resultMap;
    }


}
