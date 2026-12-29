package com.mars.alarmmessage.entity;

import java.io.Serializable;
import java.util.List;

public class AlarmMessage implements Serializable {
    private static final long serialVersionUID = 1L;

    private int id;
    private String messageId;
    private List<String> time;
    private String uidOrDomainValue;
    private String type;
    private String period;
    private List<String> region;
    private List<String>  isp;
    private List<String>  provider;
    private List<String>  statuscode;
    private boolean needBw;
    private boolean needSpeed;
    private boolean needFirstByteTime;
    private boolean needThreeIspRate;
    private boolean need302SrcRate;
    private boolean need302ScheRate;
    private boolean need302ScheSuccessRate;
    private String roboturl;
    private String lastsendtime;
    private String createdBy;
    private String createdate;
    private String activefl;
    private String uidOrDomainType;
    private String comment;
    private String enable;

    // Getters and Setters
    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getMessageId() {
        return messageId;
    }

    public void setMessageId(String messageId) {
        this.messageId = messageId;
    }

    public List<String> getTime() {
        return time;
    }

    public void setTime(List<String> time) {
        this.time = time;
    }

    public String getUidOrDomainValue() {
        return uidOrDomainValue;
    }

    public void setUidOrDomainValue(String uidOrDomainValue) {
        this.uidOrDomainValue = uidOrDomainValue;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }


    public List<String> getRegion() {
        return region;
    }

    public void setRegion(List<String> region) {
        this.region = region;
    }

    public List<String> getIsp() {
        return isp;
    }

    public void setIsp(List<String> isp) {
        this.isp = isp;
    }

    public List<String> getProvider() {
        return provider;
    }

    public void setProvider(List<String> provider) {
        this.provider = provider;
    }

    public List<String> getStatuscode() {
        return statuscode;
    }

    public void setStatuscode(List<String> statuscode) {
        this.statuscode = statuscode;
    }

    public boolean isNeedBw() {
        return needBw;
    }

    public void setNeedBw(boolean needBw) {
        this.needBw = needBw;
    }

    public boolean isNeedSpeed() {
        return needSpeed;
    }

    public void setNeedSpeed(boolean needSpeed) {
        this.needSpeed = needSpeed;
    }

    public boolean isNeedFirstByteTime() {
        return needFirstByteTime;
    }

    public void setNeedFirstByteTime(boolean needFirstByteTime) {
        this.needFirstByteTime = needFirstByteTime;
    }

    public boolean isNeedThreeIspRate() {
        return needThreeIspRate;
    }

    public void setNeedThreeIspRate(boolean needThreeIspRate) {
        this.needThreeIspRate = needThreeIspRate;
    }

    public String getRoboturl() {
        return roboturl;
    }

    public void setRoboturl(String roboturl) {
        this.roboturl = roboturl;
    }

    public String getLastsendtime() {
        return lastsendtime;
    }

    public void setLastsendtime(String lastsendtime) {
        this.lastsendtime = lastsendtime;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public String getCreatedate() {
        return createdate;
    }

    public void setCreatedate(String createdate) {
        this.createdate = createdate;
    }

    public String getActivefl() {
        return activefl;
    }

    public void setActivefl(String activefl) {
        this.activefl = activefl;
    }

    public String getUidOrDomainType() {
        return uidOrDomainType;
    }

    public void setUidOrDomainType(String uidOrDomainType) {
        this.uidOrDomainType = uidOrDomainType;
    }

    public String getComment() {
        return comment;
    }

    public void setComment(String comment) {
        this.comment = comment;
    }

    public String getEnable() {
        return enable;
    }

    public void setEnable(String enable) {
        this.enable = enable;
    }

    public boolean isNeed302SrcRate() {
        return need302SrcRate;
    }

    public void setNeed302SrcRate(boolean need302SrcRate) {
        this.need302SrcRate = need302SrcRate;
    }

    public boolean isNeed302ScheRate() {
        return need302ScheRate;
    }

    public void setNeed302ScheRate(boolean need302ScheRate) {
        this.need302ScheRate = need302ScheRate;
    }

    public boolean isNeed302ScheSuccessRate() {
        return need302ScheSuccessRate;
    }

    public void setNeed302ScheSuccessRate(boolean need302ScheSuccessRate) {
        this.need302ScheSuccessRate = need302ScheSuccessRate;
    }

    @Override
    public String toString() {
        return "AlarmMessage{" +
                "id=" + id +
                ", messageId='" + messageId + '\'' +
                ", time=" + time +
                ", uidOrDomainValue='" + uidOrDomainValue + '\'' +
                ", type='" + type + '\'' +
                ", period='" + period + '\'' +
                ", region=" + region +
                ", isp=" + isp +
                ", provider=" + provider +
                ", statuscode=" + statuscode +
                ", needBw=" + needBw +
                ", needSpeed=" + needSpeed +
                ", needFirstByteTime=" + needFirstByteTime +
                ", needThreeIspRate=" + needThreeIspRate +
                ", roboturl='" + roboturl + '\'' +
                ", lastsendtime='" + lastsendtime + '\'' +
                ", createdBy='" + createdBy + '\'' +
                ", createdate='" + createdate + '\'' +
                ", activefl='" + activefl + '\'' +
                ", uidOrDomainType='" + uidOrDomainType + '\'' +
                ", comment='" + comment + '\'' +
                ", enable='" + enable + '\'' +
                '}';
    }
}
