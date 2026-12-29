package com.mars.inform.entity;

import java.io.Serializable;

public class InformTask implements Serializable {
    private static final long serialVersionUID = 1L;

    private int id;
    private int informId;
    private String groupId;
    private int status; // 0-未通知 1-已通知

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getInformId() {
        return informId;
    }

    public void setInformId(int informId) {
        this.informId = informId;
    }

    public String getGroupId() {
        return groupId;
    }

    public void setGroupId(String groupId) {
        this.groupId = groupId;
    }

    public int getStatus() {
        return status;
    }

    public void setStatus(int status) {
        this.status = status;
    }

    @Override
    public String toString() {
        return "InformTask{" +
                "id=" + id +
                ", informId=" + informId +
                ", groupId='" + groupId + '\'' +
                ", status=" + status +
                '}';
    }
}