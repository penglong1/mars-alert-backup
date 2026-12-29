package com.mars.ticket.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

public class TimeOut {

    private Integer id;

    private String tam;

    //main:主负责人 backup:备 onDuty:值班
    private String timeOutType;

    private String timeOutTime;

    private String createTime;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public String getTam() {
        return tam;
    }

    public void setTam(String tam) {
        this.tam = tam;
    }

    public String getTimeOutType() {
        return timeOutType;
    }

    public void setTimeOutType(String timeOutType) {
        this.timeOutType = timeOutType;
    }

    public String getTimeOutTime() {
        return timeOutTime;
    }

    public void setTimeOutTime(String timeOutTime) {
        this.timeOutTime = timeOutTime;
    }

    public String getCreateTime() {
        return createTime;
    }

    public void setCreateTime(String createTime) {
        this.createTime = createTime;
    }
}
