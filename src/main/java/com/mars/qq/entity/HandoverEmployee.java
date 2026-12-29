package com.mars.qq.entity;

public class HandoverEmployee {
    private String username;
    private String fullname;
    private String department;
    private String division;
    private String phone;

    // 外部 callInviteUserToGroupApi 的 userids 成员 ID；当前默认从 users.qqs 承接，上线前必须验证字段值是否匹配。
    private String inviteUserid;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullname() {
        return fullname;
    }

    public void setFullname(String fullname) {
        this.fullname = fullname;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public String getDivision() {
        return division;
    }

    public void setDivision(String division) {
        this.division = division;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getInviteUserid() {
        return inviteUserid;
    }

    public void setInviteUserid(String inviteUserid) {
        this.inviteUserid = inviteUserid;
    }
}