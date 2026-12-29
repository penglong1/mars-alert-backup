package com.mars.ticket.entity;

import java.time.LocalDateTime;

public class GroupMessage {

    private int id;

    private String groupNumber;

    private String senderNumber;

    private String displayName;

    //区分客户和内部人员
    private int isInner;

    //区分客户群内部群
    private int isInnerGroup;

    private String content;

    private LocalDateTime createDate;

    private String countDate;

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getGroupNumber() {
        return groupNumber;
    }

    public void setGroupNumber(String groupNumber) {
        this.groupNumber = groupNumber;
    }

    public String getSenderNumber() {
        return senderNumber;
    }

    public void setSenderNumber(String senderNumber) {
        this.senderNumber = senderNumber;
    }

    public String getDisplayName() {
        return displayName;
    }

    public void setDisplayName(String displayName) {
        this.displayName = displayName;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public LocalDateTime getCreateDate() {
        return createDate;
    }

    public void setCreateDate(LocalDateTime createDate) {
        this.createDate = createDate;
    }

    public String getCountDate() {
        return countDate;
    }

    public void setCountDate(String countDate) {
        this.countDate = countDate;
    }

    public int getIsInner() {
        return isInner;
    }

    public void setIsInner(int isInner) {
        this.isInner = isInner;
    }

    public int getIsInnerGroup() {
        return isInnerGroup;
    }

    public void setIsInnerGroup(int isInnerGroup) {
        this.isInnerGroup = isInnerGroup;
    }
}
