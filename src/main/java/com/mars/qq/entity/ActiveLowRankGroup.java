package com.mars.qq.entity;

public class ActiveLowRankGroup {
    private String uid;
    private String groupNumber;
    private String groupName;
    private String currentLevel;
    private String levelError;
    private long messageCount;
    private long activeSenderCount;
    private String firstSendTime;
    private String lastSendTime;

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

    public String getCurrentLevel() {
        return currentLevel;
    }

    public void setCurrentLevel(String currentLevel) {
        this.currentLevel = currentLevel;
    }

    public String getLevelError() {
        return levelError;
    }

    public void setLevelError(String levelError) {
        this.levelError = levelError;
    }

    public long getMessageCount() {
        return messageCount;
    }

    public void setMessageCount(long messageCount) {
        this.messageCount = messageCount;
    }

    public long getActiveSenderCount() {
        return activeSenderCount;
    }

    public void setActiveSenderCount(long activeSenderCount) {
        this.activeSenderCount = activeSenderCount;
    }

    public String getFirstSendTime() {
        return firstSendTime;
    }

    public void setFirstSendTime(String firstSendTime) {
        this.firstSendTime = firstSendTime;
    }

    public String getLastSendTime() {
        return lastSendTime;
    }

    public void setLastSendTime(String lastSendTime) {
        this.lastSendTime = lastSendTime;
    }
}
