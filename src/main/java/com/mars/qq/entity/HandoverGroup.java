package com.mars.qq.entity;

// 使用交接专用 DTO，避免修改 ticket 机器人链路复用的 Group 实体返回结构；groupNumber 用来组装 hook 的 groupid。
public class HandoverGroup {
    private String uid;
    private String groupNumber;
    private String groupName;
    private String currentMainTam;
    private String currentBackupTam;

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getGroupNumber() {
        return groupNumber;
    }

    public void setGroupNumber(String groupNumber) {
        this.groupNumber = groupNumber;
    }

    public String getGroupName() {
        return groupName;
    }

    public void setGroupName(String groupName) {
        this.groupName = groupName;
    }

    public String getCurrentMainTam() {
        return currentMainTam;
    }

    public void setCurrentMainTam(String currentMainTam) {
        this.currentMainTam = currentMainTam;
    }

    public String getCurrentBackupTam() {
        return currentBackupTam;
    }

    public void setCurrentBackupTam(String currentBackupTam) {
        this.currentBackupTam = currentBackupTam;
    }
}