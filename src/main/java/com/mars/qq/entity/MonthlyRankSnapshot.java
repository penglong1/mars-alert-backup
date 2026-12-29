package com.mars.qq.entity;

public class MonthlyRankSnapshot {
    private int id;
    private String uid;
    private String companyName;
    private String rank;
    private String level;
    private String snapshotDay;
    private String createdAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }

    public String getCompanyName() { return companyName; }
    public void setCompanyName(String companyName) { this.companyName = companyName; }

    public String getRank() { return rank; }
    public void setRank(String rank) { this.rank = rank; }

    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }

    public String getSnapshotDay() { return snapshotDay; }
    public void setSnapshotDay(String snapshotDay) { this.snapshotDay = snapshotDay; }

    public String getSnapshotMonth() { return snapshotDay; }
    public void setSnapshotMonth(String snapshotMonth) { this.snapshotDay = snapshotMonth; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }
}
