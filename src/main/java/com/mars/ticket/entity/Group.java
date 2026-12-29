package com.mars.ticket.entity;

public class Group {
    public String groupnumber;
    public String groupname;
    public String uid;
    public String lastAlertTimestamp;
    public String createdticket;
    public String mainTam;
    public String mainTamPhone;
    public String backupTam;
    public String backupTamPhone;
    public String senderNumber;
    public String isInner;
    public String timestamp;
    public String message;
    public String six_months_ranks;
    public String outalerttimestamp;
    public String ondutyANumber;
    public String ondutyBNumber;
    public String ondutyA;
    public String ondutyB;
    public Boolean isVip;


    public String getGroupnumber() {
        return groupnumber;
    }

    public void setGroupnumber(String groupnumber) {
        this.groupnumber = groupnumber;
    }

    public String getGroupname() {
        return groupname;
    }

    public void setGroupname(String groupname) {
        this.groupname = groupname;
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getLastAlertTimestamp() {
        return lastAlertTimestamp;
    }

    public void setLastAlertTimestamp(String lastAlertTimestamp) {
        this.lastAlertTimestamp = lastAlertTimestamp;
    }

    public String getCreatedticket() {
        return createdticket;
    }

    public void setCreatedticket(String createdticket) {
        this.createdticket = createdticket;
    }

    public String getMainTam() {
        return mainTam;
    }

    public void setMainTam(String mainTam) {
        this.mainTam = mainTam;
    }

    public String getBackupTam() {
        return backupTam;
    }

    public void setBackupTam(String backupTam) {
        this.backupTam = backupTam;
    }

    public String getSenderNumber() {
        return senderNumber;
    }

    public void setSenderNumber(String senderNumber) {
        this.senderNumber = senderNumber;
    }

    public String getIsInner() {
        return isInner;
    }

    public void setIsInner(String isInner) {
        this.isInner = isInner;
    }

    public String getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(String timestamp) {
        this.timestamp = timestamp;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getMainTamPhone() {
        return mainTamPhone;
    }

    public void setMainTamPhone(String mainTamPhone) {
        this.mainTamPhone = mainTamPhone;
    }

    public String getBackupTamPhone() {
        return backupTamPhone;
    }

    public void setBackupTamPhone(String backupTamPhone) {
        this.backupTamPhone = backupTamPhone;
    }

    public String getSix_months_ranks() {
        return six_months_ranks;
    }

    public void setSix_months_ranks(String six_months_ranks) {
        this.six_months_ranks = six_months_ranks;
    }

    public String getOutalerttimestamp() {
        if(outalerttimestamp == null){
            outalerttimestamp = "0";
        }
        return outalerttimestamp;
    }

    public void setOutalerttimestamp(String outalerttimestamp) {
        this.outalerttimestamp = outalerttimestamp;
    }

    public String getOndutyANumber() {
        return ondutyANumber;
    }

    public void setOndutyANumber(String ondutyANumber) {
        this.ondutyANumber = ondutyANumber;
    }

    public String getOndutyBNumber() {
        return ondutyBNumber;
    }

    public void setOndutyBNumber(String ondutyBNumber) {
        this.ondutyBNumber = ondutyBNumber;
    }

    public String getOndutyA() {
        return ondutyA;
    }

    public void setOndutyA(String ondutyA) {
        this.ondutyA = ondutyA;
    }




    public String getOndutyB() {
        return ondutyB;
    }

    public void setOndutyB(String ondutyB) {
        this.ondutyB = ondutyB;
    }

    public Boolean getVip() {
        return isVip;
    }

    public void setVip(Boolean vip) {
        isVip = vip;
    }

    @Override
    public String toString() {
        return "Group{" +
                "groupnumber='" + groupnumber + '\'' +
                ", groupname='" + groupname + '\'' +
                ", uid='" + uid + '\'' +
                ", lastAlertTimestamp='" + lastAlertTimestamp + '\'' +
                ", createdticket='" + createdticket + '\'' +
                ", mainTam='" + mainTam + '\'' +
                ", mainTamPhone='" + mainTamPhone + '\'' +
                ", backupTam='" + backupTam + '\'' +
                ", backupTamPhone='" + backupTamPhone + '\'' +
                ", senderNumber='" + senderNumber + '\'' +
                ", isInner='" + isInner + '\'' +
                ", timestamp='" + timestamp + '\'' +
                ", message='" + message + '\'' +
                ", six_months_ranks='" + six_months_ranks + '\'' +
                ", outalerttimestamp='" + outalerttimestamp + '\'' +
                ", ondutyANumber='" + ondutyANumber + '\'' +
                ", ondutyBNumber='" + ondutyBNumber + '\'' +
                ", ondutyA='" + ondutyA + '\'' +
                ", ondutyB='" + ondutyB + '\'' +
                ", isVip=" + isVip +
                '}';
    }
}
