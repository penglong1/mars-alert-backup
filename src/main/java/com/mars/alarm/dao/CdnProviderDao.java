package com.mars.alarm.dao;

import com.mars.alarm.entity.CdnProvider;
import com.mars.util.BaseDao;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

@Repository
public class CdnProviderDao extends BaseDao {


    public List<CdnProvider> getCdnProviderList() throws SQLException {
        Connection con = null;
        PreparedStatement ps = null;
        ResultSet rs = null;
        String sql = "select cdn,account,name,geo_cover from cdn_provider";
        Object[] params = new Object[]{};
        List<CdnProvider> cdnProviders = new ArrayList<>();
        try {
            con = getConnection();
            rs = query(sql, params, con, ps);
            while (rs.next()) {
                CdnProvider cdnProvider = new CdnProvider();
                cdnProvider.setCdn(rs.getString("cdn"));
                cdnProvider.setAccount(rs.getString("account"));
                cdnProvider.setName(rs.getString("name"));
                cdnProvider.setGeoCover(rs.getString("geo_cover"));
                cdnProviders.add(cdnProvider);
            }
            return cdnProviders;
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (rs != null) {
                rs.close();
            }
            if (ps != null) {
                ps.close();
            }
            if (con != null) {
                con.close();
            }
        }
    }

    public boolean deleteCdnProvider() throws SQLException {
        Connection con = null;
        PreparedStatement ps = null;
        String sql = "delete from cdn_provider where flag = 1";
        int result = 0;
        try {
            con = getConnection();
            return update(sql, null, con, ps) > 0;
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            if (ps != null) {
                ps.close();
            }
            if (con != null) {
                con.close();
            }
        }
    }


    public int batchInsertCdnProvider(List<Object[]> cdnProviders) {
        Connection conn = null;
        String sql = "insert into cdn_provider (cdn,account,name,geo_cover,flag) values(?,?,?,?,?)";
        try {
            conn = getConnection();
            return batchInsert(sql, cdnProviders, conn);
        } catch (Exception e) {
            throw new RuntimeException(e);
        } finally {
            // 关闭资源
            if (conn != null) {
                try {
                    conn.close();
                } catch (SQLException e) {
                    e.printStackTrace();
                }
            }
        }
    }

}
