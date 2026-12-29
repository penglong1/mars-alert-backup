package com.mars.ticket.service;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.mars.ticket.dao.TimeOutDao;
import com.mars.ticket.entity.Group;
import com.mars.ticket.entity.TicketTimeOutCountDto;
import com.mars.ticket.entity.TimeOut;
import com.mars.ticket.schedule.ScheduledTasks;
import com.mars.util.ConstValues;
import com.mars.util.TimeUtil;
import org.joda.time.DateTime;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestBody;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class TimeOutService {

    @Autowired
    private TimeOutDao timeOutDao;

    private Logger logger = LoggerFactory.getLogger(TimeOutService.class);


    public void saveTimeOutRecord(Group group) {

        String tamA = group.getMainTam();
        String tamB = group.getBackupTam();

        if (StringUtils.isEmpty(tamA) && StringUtils.isEmpty(tamB)) {
            return;
        }

        LocalDate nowDate = LocalDate.now();
        LocalDateTime nowDateTime = LocalDateTime.now();

        TimeOut timeOutA = new TimeOut();
        TimeOut timeOutB = new TimeOut();


        timeOutA.setTam(tamA);
        timeOutA.setTimeOutType("main");

        timeOutA.setTimeOutTime(nowDate.toString());

        timeOutA.setCreateTime(nowDateTime.toString());


        timeOutB.setTam(tamB);
        timeOutB.setTimeOutType("backup");
        timeOutB.setTimeOutTime(nowDate.toString());
        timeOutB.setCreateTime(nowDateTime.toString());


        //工作日值班和周末值班
        if ((!ScheduledTasks.isWeekend(nowDate) && ScheduledTasks.isBetween6PMAndMidnight()) || (ScheduledTasks.isWeekend(nowDate) && ScheduledTasks.isBetween9AMAndMidnight())) {
            if (group.getOndutyA() != null && group.getOndutyA().equals(group.getOndutyB())) {
                group.setOndutyB("");
            }

            timeOutA.setTam(group.getOndutyA());
            timeOutA.setTimeOutType("onDuty");

            timeOutB.setTam(group.getOndutyB());
            timeOutB.setTimeOutType("onDuty");
        }

        int timeOutASuccess = timeOutDao.insertTimeOut(timeOutA);
        int timeOutBSuccess = timeOutDao.insertTimeOut(timeOutB);

        logger.info("saveTimeOutRecord:tamA:{},timeOutType:{},timeOutTime:{},createTime:{},success:{}", timeOutA.getTam(), timeOutA.getTimeOutType(), timeOutA.getTimeOutTime(), timeOutA.getCreateTime(), timeOutASuccess > 0);
        logger.info("saveTimeOutRecord:tamB:{},timeOutType:{},timeOutTime:{},createTime:{},success:{}", timeOutB.getTam(), timeOutB.getTimeOutType(), timeOutB.getTimeOutTime(), timeOutB.getCreateTime(), timeOutBSuccess > 0);
    }

    public Map<String, Object> countTicketTimeOut(TicketTimeOutCountDto ticketTimeOutCountDto) {
        try {
            // 获取粒度参数，默认为天
            String granularity = ticketTimeOutCountDto.getGranularity();
            if (granularity == null || granularity.isEmpty()) {
                granularity = "day";
            }

            // 获取日期范围
            List<String> dateRange = ticketTimeOutCountDto.getDate();
            if (dateRange == null || dateRange.size() != 2) {
                throw new IllegalArgumentException("日期范围参数不正确");
            }

            DateTimeFormatter inputFormatter = DateTimeFormat.forPattern("yyyy-MM-dd");
            DateTime startDate = inputFormatter.parseDateTime(dateRange.get(0));
            DateTime endDate = inputFormatter.parseDateTime(dateRange.get(1));

            // 根据粒度获取对应的数据
            Map<String, Integer> timeOutCount = timeOutDao.countTimeOut(dateRange.get(0), dateRange.get(1));

            // 生成时间分类
            Set<String> categories = new LinkedHashSet<>();
            DateTimeFormatter outputFormatter;

            switch (granularity) {
                case "week":
                    outputFormatter = DateTimeFormat.forPattern("yyyy-'W'ww");
                    TimeUtil.handleWeeks(startDate, endDate, categories, outputFormatter);
                    break;
                case "month":
                    outputFormatter = DateTimeFormat.forPattern("yyyy-MM");
                    TimeUtil.handleMonths(startDate, endDate, categories, outputFormatter);
                    break;
                case "day":
                default:
                    outputFormatter = DateTimeFormat.forPattern("yyyy-MM-dd");
                    TimeUtil.handleDays(startDate, endDate, categories, outputFormatter);
                    break;
            }

            // 构建数据系列
            Map<String, List<Integer>> series = new HashMap<>();
            for (String tam : ConstValues.tamToSenderNumberMap.values()) {
                List<Integer> data = new ArrayList<>();
                for (String timeUnit : categories) {
                    // 查找该标签在该时间单位内的所有记录并求和
                    int total = 0;
                    String prefix = tam + "-";
                    for (String key : timeOutCount.keySet()) {
                        if (key.startsWith(prefix)) {
                            String datePart = key.substring(prefix.length());
                            // 将日期转换为当前粒度进行匹配
                            try {
                                DateTime date = inputFormatter.parseDateTime(datePart);
                                String formattedDate = outputFormatter.print(date);
                                if (formattedDate.equals(timeUnit)) {
                                    total += timeOutCount.get(key);
                                }
                            } catch (Exception e) {
                                logger.warn("日期格式解析错误: {}", datePart, e);
                            }
                        }
                    }
                    data.add(total);
                }
                series.put(tam, data);
            }

            // 构建返回结果
            JSONObject result = new JSONObject();
            result.put("categories", categories);

            JSONArray seriesArray = new JSONArray();
            for (Map.Entry<String, List<Integer>> entry : series.entrySet()) {
                JSONObject seriesObj = new JSONObject();
                seriesObj.put("name", entry.getKey());
                seriesObj.put("data", entry.getValue());
                seriesArray.add(seriesObj);
            }
            result.put("series", seriesArray);

            return result;
        } catch (Exception e) {
            logger.error("统计工单超时失败", e);
            throw new RuntimeException("统计工单超时失败", e);
        }
    }


}
