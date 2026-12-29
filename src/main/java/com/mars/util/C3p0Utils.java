package com.mars.util;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import com.mchange.v2.c3p0.ComboPooledDataSource;

public class C3p0Utils {
    static org.apache.log4j.Logger logger=org.apache.log4j.Logger.getLogger(C3p0Utils.class.getName());
    
    //通过标识名来创建相应连接池
    static ComboPooledDataSource dataSource=new ComboPooledDataSource();
    static ComboPooledDataSource dataSource_Mars=new ComboPooledDataSource();
    
    
    //从连接池中取用一个连接
    public static Connection getConnection(){
        try {
        	if(dataSource.getJdbcUrl() == null) {
        		dataSource.setDriverClass("com.mysql.jdbc.Driver");
        		dataSource.setJdbcUrl(MarsUtil.getPropertiesValue("params.BaseDao.jdbcUrl"));
        		dataSource.setUser(MarsUtil.getPropertiesValue("params.BaseDao.user"));
        		dataSource.setPassword(MarsUtil.getPropertiesValue("params.BaseDao.password"));
        		configurePool(dataSource);
        	}
            return dataSource.getConnection();
            
        } catch (Exception e) {
            logger.error("Exception in C3p0Utils!", e);
            throw new RuntimeException("数据库连接出错!", e);            
        }
    }


    public static Connection getConnection(boolean isMars){
        try {
            if(dataSource_Mars.getJdbcUrl() == null) {
                dataSource_Mars.setDriverClass("com.mysql.jdbc.Driver");
                dataSource_Mars.setJdbcUrl(MarsUtil.getPropertiesValue("params.BaseDao.jdbcUrl_mars"));
                dataSource_Mars.setUser(MarsUtil.getPropertiesValue("params.BaseDao.user_mars"));
                dataSource_Mars.setPassword(MarsUtil.getPropertiesValue("params.BaseDao.password_mars"));
                configurePool(dataSource_Mars);
            }
            return dataSource_Mars.getConnection();

        } catch (Exception e) {
            logger.error("Exception in C3p0Utils!", e);
            throw new RuntimeException("数据库连接出错!", e);
        }
    }

    private static void configurePool(ComboPooledDataSource dataSource) throws Exception {
        dataSource.setMaxPoolSize(1500);
        dataSource.setInitialPoolSize(100);
        dataSource.setMinPoolSize(50);
        dataSource.setCheckoutTimeout(30000);
        dataSource.setMaxIdleTime(600);
        dataSource.setMaxIdleTimeExcessConnections(300);
        dataSource.setAcquireIncrement(50);
        dataSource.setAcquireRetryAttempts(5);
        dataSource.setAcquireRetryDelay(1000);
        dataSource.setNumHelperThreads(20);
        dataSource.setIdleConnectionTestPeriod(60);
        dataSource.setPreferredTestQuery("SELECT 1");
        dataSource.setTestConnectionOnCheckout(false);
        dataSource.setTestConnectionOnCheckin(true);
    }

    //释放连接回连接池
     public static void close(Connection conn,PreparedStatement pst){  
            if(pst!=null){  
                try {  
                    pst.close();  
                } catch (SQLException e) {  
                    logger.error("Exception in C3p0Utils!", e);
                    throw new Error("数据库连接关闭出错!", e);    
                }  
            }  
      
            if(conn!=null){  
                try {  
                    conn.close();  
                } catch (SQLException e) {  
                    logger.error("Exception in C3p0Utils!", e);
                    throw new Error("数据库连接关闭出错!", e);    
                }  
            }  
        }  
}