package com.mars.ticket.entity;

public class Ticket {

    private String ticket_id;
    private String type;
    private String groupname;
    private String uid;
    private String principal;
    private String status;
    private String onduty_status;
    private String last_notice_date;
    private String period;
    private String description;
    private String createdate;
    private String finishdate;
    private String recorder;
    private String reason_label;
    private String product;
    private String requirements_classification;
    private String avgRespTime;


    public String getTicket_id() {
        return ticket_id;
    }

    public void setTicket_id(String ticket_id) {
        this.ticket_id = ticket_id;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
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

    public String getPrincipal() {
        return principal;
    }

    public void setPrincipal(String principal) {
        this.principal = principal;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getOnduty_status() {
        return onduty_status;
    }

    public void setOnduty_status(String onduty_status) {
        this.onduty_status = onduty_status;
    }

    public String getLast_notice_date() {
        return last_notice_date;
    }

    public void setLast_notice_date(String last_notice_date) {
        this.last_notice_date = last_notice_date;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCreatedate() {
        return createdate;
    }

    public void setCreatedate(String createdate) {
        this.createdate = createdate;
    }

    public String getRecorder() {
        return recorder;
    }

    public void setRecorder(String recorder) {
        this.recorder = recorder;
    }

    public String getFinishdate() {
        return finishdate;
    }

    public void setFinishdate(String finishdate) {
        this.finishdate = finishdate;
    }

    public String getReason_label() { return reason_label; }

    public void setReason_label(String reason_label) { this.reason_label = reason_label; }

    public String getProduct() {
        return product;
    }

    public void setProduct(String product) {
        this.product = product;
    }

    public String getRequirements_classification() {
        return requirements_classification;
    }

    public String getAvgRespTime() {
        return avgRespTime;
    }

    public void setAvgRespTime(String avgRespTime) {
        this.avgRespTime = avgRespTime;
    }

    public void setRequirements_classification(String requirements_classification) {
        this.requirements_classification = requirements_classification;
    }

    @Override
    public String toString() {
        return "Ticket{" +
                "ticket_id='" + ticket_id + '\'' +
                ", type='" + type + '\'' +
                ", groupname='" + groupname + '\'' +
                ", uid='" + uid + '\'' +
                ", principal='" + principal + '\'' +
                ", status='" + status + '\'' +
                ", onduty_status='" + onduty_status + '\'' +
                ", last_notice_date='" + last_notice_date + '\'' +
                ", period='" + period + '\'' +
                ", description='" + description + '\'' +
                ", createdate='" + createdate + '\'' +
                ", finishdate='" + finishdate + '\'' +
                ", recorder='" + recorder + '\'' +
                ", reason_label='" + reason_label + '\'' +
                ", product='" + product + '\'' +
                ", requirements_classification='" + requirements_classification + '\'' +
                ", avgRespTime='" + avgRespTime + '\'' +
                '}';
    }
}
