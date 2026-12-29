package com.mars.ticket.entity;

import java.util.List;

public class TicketLabelCountDto {

    private int rows;

    private List<TicketLabelCountVo> ticketLabelCountVos;

    public int getRows() {
        return rows;
    }

    public void setRows(int rows) {
        this.rows = rows;
    }

    public List<TicketLabelCountVo> getTicketLabelCountVos() {
        return ticketLabelCountVos;
    }

    public void setTicketLabelCountVos(List<TicketLabelCountVo> ticketLabelCountVos) {
        this.ticketLabelCountVos = ticketLabelCountVos;
    }
}
