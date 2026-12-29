package com.mars.alarm.entity;

public class CdnProvider {

    private Integer id;

    private String cdn;

    private String account;

    private String name;

    private String geoCover;

    //标识数据的来源 1表示从funsion的接口获取的
    private Integer flag;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getCdn() {
        return cdn;
    }

    public void setCdn(String cdn) {
        this.cdn = cdn;
    }

    public String getAccount() {
        return account;
    }

    public void setAccount(String account) {
        this.account = account;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getGeoCover() {
        return geoCover;
    }

    public void setGeoCover(String geoCover) {
        this.geoCover = geoCover;
    }

    public Integer getFlag() {
        return flag;
    }

    public void setFlag(Integer flag) {
        this.flag = flag;
    }
}
