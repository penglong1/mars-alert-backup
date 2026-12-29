package com.mars.ticket.entity;

import java.util.List;

public class TicketLabelTrendDto {

    private List<String> date;

    private List<String> labels;

    private String granularity; // 可以是 "day", "week", "month"


    public List<String> getDate() {
        return date;
    }

    public void setDate(List<String> date) {
        this.date = date;
    }

    public List<String> getLabels() {
        return labels;
    }

    public void setLabels(List<String> labels) {
        this.labels = labels;
    }

    public String getGranularity() {
        return granularity;
    }

    public void setGranularity(String granularity) {
        this.granularity = granularity;
    }

    @Override
    public String toString() {
        return "TicketLabelTrendDto{" +
                "date=" + date +
                ", labels=" + labels +
                ", granularity='" + granularity + '\'' +
                '}';
    }
}
