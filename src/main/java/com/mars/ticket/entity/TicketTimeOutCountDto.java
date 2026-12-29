package com.mars.ticket.entity;

import java.util.List;

public class TicketTimeOutCountDto {

    private List<String> date;

    private String granularity; // 可以是 "day", "week", "month"


    public List<String> getDate() {
        return date;
    }

    public void setDate(List<String> date) {
        this.date = date;
    }

    public String getGranularity() {
        return granularity;
    }

    public void setGranularity(String granularity) {
        this.granularity = granularity;
    }
}
