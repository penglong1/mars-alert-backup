package com.mars.whiteboard.entity;

import net.sf.json.JSONObject;

public class WhiteboardItem {
    private long id;
    private String uid;
    private String category;
    private String content;
    private String status;
    private String createdAt;
    private String updatedAt;
    private String createdBy;
    private String demandSide;
    private String scheduledDate;

    public long getId() {
        return id;
    }

    public void setId(long id) {
        this.id = id;
    }

    public String getUid() {
        return uid;
    }

    public void setUid(String uid) {
        this.uid = uid;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(String updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public void setCreatedBy(String createdBy) {
        this.createdBy = createdBy;
    }

    public String getDemandSide() {
        return demandSide;
    }

    public void setDemandSide(String demandSide) {
        this.demandSide = demandSide;
    }

    public String getScheduledDate() {
        return scheduledDate;
    }

    public void setScheduledDate(String scheduledDate) {
        this.scheduledDate = scheduledDate;
    }

    public JSONObject toJson() {
        JSONObject item = new JSONObject();
        item.put("id", id);
        item.put("uid", text(uid));
        item.put("category", text(category));
        item.put("content", text(content));
        item.put("status", text(status));
        item.put("created_at", formatTime(createdAt));
        item.put("updated_at", formatTime(updatedAt));
        item.put("created_by", text(createdBy));
        item.put("demand_side", text(demandSide));
        item.put("scheduled_date", text(scheduledDate));
        return item;
    }

    public static String formatTime(String value) {
        if (value == null) {
            return "";
        }
        String text = value.trim().replace('T', ' ');
        if (text.endsWith("Z")) {
            text = text.substring(0, text.length() - 1).trim();
        }
        int dot = text.indexOf('.');
        if (dot >= 0) {
            text = text.substring(0, dot);
        }
        int plus = text.indexOf('+');
        if (plus >= 0) {
            text = text.substring(0, plus).trim();
        }
        return text;
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
