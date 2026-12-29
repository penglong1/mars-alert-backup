package com.mars.ticket.entity;

import java.util.ArrayList;
import java.util.List;

public class KeywordsPageDto {

    private Integer total;

    private final List<GroupMessageAlertKeywords> keywordsList = new ArrayList<>();

    public Integer getTotal() {
        return total;
    }

    public void setTotal(Integer total) {
        this.total = total;
    }

    public List<GroupMessageAlertKeywords> getKeywordsList() {
        return keywordsList;
    }
}
