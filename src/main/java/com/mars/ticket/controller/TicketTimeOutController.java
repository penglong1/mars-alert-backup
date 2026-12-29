package com.mars.ticket.controller;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.mars.ticket.entity.Group;
import com.mars.ticket.entity.TicketLabelTrendDto;
import com.mars.ticket.entity.TicketTimeOutCountDto;
import com.mars.ticket.service.TimeOutService;
import com.mars.util.TimeUtil;
import org.joda.time.DateTime;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("api/mars_alert/ticket/timeout")
@CrossOrigin
public class TicketTimeOutController {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private TimeOutService timeOutService;


    @PostMapping("/count")
    public Map<String, Object> countTicketTimeOut(@RequestBody TicketTimeOutCountDto ticketTimeOutCountDto) {
        logger.info("[api/mars_alert/ticket/timeout/count] in");
        logger.info("[api/mars_alert/ticket/timeout/count] params:{}", ticketTimeOutCountDto);
        return timeOutService.countTicketTimeOut(ticketTimeOutCountDto);
    }

}
