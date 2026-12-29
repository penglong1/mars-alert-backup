package com.mars.qq.entity;

public class QqGroupProposal {
    private int id;
    private String uid;
    private String company;
    private String groupName;
    private String proposer;
    private String supportCategory;
    private String services;
    private String remark;
    private int needInternalGroup;
    private int needInternalAlarmGroup;
    private String createdAt;
    private String tam;
    private String level;
    private String accessTime;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }

    public String getCompany() { return company; }
    public void setCompany(String company) { this.company = company; }

    public String getGroupName() { return groupName; }
    public void setGroupName(String groupName) { this.groupName = groupName; }

    public String getProposer() { return proposer; }
    public void setProposer(String proposer) { this.proposer = proposer; }

    public String getSupportCategory() { return supportCategory; }
    public void setSupportCategory(String supportCategory) { this.supportCategory = supportCategory; }

    public String getServices() { return services; }
    public void setServices(String services) { this.services = services; }

    public String getRemark() { return remark; }
    public void setRemark(String remark) { this.remark = remark; }

    public int getNeedInternalGroup() { return needInternalGroup; }
    public void setNeedInternalGroup(int needInternalGroup) { this.needInternalGroup = needInternalGroup; }

    public int getNeedInternalAlarmGroup() { return needInternalAlarmGroup; }
    public void setNeedInternalAlarmGroup(int needInternalAlarmGroup) { this.needInternalAlarmGroup = needInternalAlarmGroup; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getTam() { return tam; }
    public void setTam(String tam) { this.tam = tam; }

    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }

    public String getAccessTime() { return accessTime; }
    public void setAccessTime(String accessTime) { this.accessTime = accessTime; }

}