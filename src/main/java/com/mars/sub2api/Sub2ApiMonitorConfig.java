package com.mars.sub2api;

/**
 * sub2api 监控配置，记录两个平台的登录地址、账号密码等信息
 */
public class Sub2ApiMonitorConfig {

    /** 平台名称便于辨认 */
    private String name;
    /** 登录接口地址 */
    private String loginUrl;
    /** 错误趋势查询接口地址 */
    private String errorTrendUrl;
    /** 登录邮箱 */
    private String email;
    /** 登录密码 */
    private String password;

    public Sub2ApiMonitorConfig() {
    }

    public Sub2ApiMonitorConfig(String name, String loginUrl, String errorTrendUrl, String email, String password) {
        this.name = name;
        this.loginUrl = loginUrl;
        this.errorTrendUrl = errorTrendUrl;
        this.email = email;
        this.password = password;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getLoginUrl() {
        return loginUrl;
    }

    public void setLoginUrl(String loginUrl) {
        this.loginUrl = loginUrl;
    }

    public String getErrorTrendUrl() {
        return errorTrendUrl;
    }

    public void setErrorTrendUrl(String errorTrendUrl) {
        this.errorTrendUrl = errorTrendUrl;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    @Override
    public String toString() {
        return "Sub2ApiMonitorConfig{" +
                "name='" + name + '\'' +
                ", loginUrl='" + loginUrl + '\'' +
                ", errorTrendUrl='" + errorTrendUrl + '\'' +
                ", email='" + email + '\'' +
                '}';
    }
}