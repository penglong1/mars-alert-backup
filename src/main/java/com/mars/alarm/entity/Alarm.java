package com.mars.alarm.entity;

import java.util.List;

public class Alarm {
    private int id;
    private String alarmId;
    private List<String> time;
    private String uidOrDomainValue;
    private String period;
    private List<String> region;
    private List<String>  isp;
    private List<String>  provider;
    private String createdBy;
    private String createdate;
    private String activefl;
    private String uidOrDomainType;
    private String comment;
    private String enable;
    private String roboturl;
    private List<String>  template;
    private List<String> oncallPhones;

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getAlarmId() {
        return alarmId;
    }

    public void setAlarmId(String alarmId) {
        this.alarmId = alarmId;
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

    public String getRoboturl() {
        return roboturl;
    }

    public void setRoboturl(String roboturl) {
        this.roboturl = roboturl;
    }

    public List<String> getTemplate() {
        return template;
    }

    public void setTemplate(List<String> template) {
        this.template = template;
    }

    public List<String> getOncallPhones() {
        return oncallPhones;
    }

    public void setOncallPhones(List<String> oncallPhones) {
        this.oncallPhones = oncallPhones;
    }

    @Override
    public String toString() {
        return "Alarm{" +
                "id=" + id +
                ", alarmId='" + alarmId + '\'' +
                ", time=" + time +
                ", uidOrDomainValue='" + uidOrDomainValue + '\'' +
                ", period='" + period + '\'' +
                ", region=" + region +
                ", isp=" + isp +
                ", provider=" + provider +
                ", createdBy='" + createdBy + '\'' +
                ", createdate='" + createdate + '\'' +
                ", activefl='" + activefl + '\'' +
                ", uidOrDomainType='" + uidOrDomainType + '\'' +
                ", comment='" + comment + '\'' +
                ", enable='" + enable + '\'' +
                ", roboturl='" + roboturl + '\'' +
                ", template=" + template +
                ", oncallPhones=" + oncallPhones +
                '}';
    }
}
