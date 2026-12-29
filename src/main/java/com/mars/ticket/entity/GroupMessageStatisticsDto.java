package com.mars.ticket.entity;

public class GroupMessageStatisticsDto {

    private String timeGranularity;

    private int isInner;

    private String senderNumber;

    private Integer groupMessageNumber;

    public String getTimeGranularity() {
        return timeGranularity;
    }

    public void setTimeGranularity(String timeGranularity) {
        this.timeGranularity = timeGranularity;
    }

    public int getIsInner() {
        return isInner;
    }

    public void setIsInner(int isInner) {
        this.isInner = isInner;
    }

    public String getSenderNumber() {
        return senderNumber;
    }

    public void setSenderNumber(String senderNumber) {
        this.senderNumber = senderNumber;
    }

    public Integer getGroupMessageNumber() {
        return groupMessageNumber;
    }

    public void setGroupMessageNumber(Integer groupMessageNumber) {
        this.groupMessageNumber = groupMessageNumber;
    }
}
