package com.mars.qq.entity;

// developer_managers 中一条主备关系。level 的主备语义必须与 TicketDao#getTam 保持一致。
public class HandoverManagerRow {
    private String uid;
    private String username;
    private String level;

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getLevel() {
        return level;
    }

    public void setLevel(String level) {
        this.level = level;
    }
}