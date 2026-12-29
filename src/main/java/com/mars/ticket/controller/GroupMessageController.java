package com.mars.ticket.controller;

import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.mars.ticket.dao.GroupMessageDao;
import com.mars.ticket.entity.GroupMessageStatisticsDto;
import com.mars.util.ConstValues;
import com.mars.util.TimeUtil;
import org.joda.time.DateTime;
import org.joda.time.LocalDateTime;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;


import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

@RestController
@RequestMapping("api/mars_alert/group_message")
public class GroupMessageController {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private GroupMessageDao groupMessageDao;


    @CrossOrigin
    @RequestMapping(value = "/getGroupMessage", produces = "application/json;charset=UTF-8")
    public String getGroupMessage(@RequestBody(required = false) String body) {
        logger.info("[api/mars_alert/group_message/getGroupMessage] in");
        logger.info("[api/mars_alert/group_message/getGroupMessage] body:{}", body);

        List<GroupMessageStatisticsDto> groupMessageStatistics;

        try {
            JSONObject bodyObj = JSONObject.parseObject(body);
            String startTime = bodyObj.getString("startdate");
            String endTime = bodyObj.getString("enddate");
            //时间粒度 5：5分钟 60：一小时 1440：一天
            int granularity = bodyObj.getInteger("granularity");

            groupMessageStatistics = groupMessageDao.getGroupMessageByTime(startTime, endTime, granularity);

            Map<String, Integer> groupNumberToDate = new HashMap<>();
            //x轴日期
            Set<String> categories = new LinkedHashSet<>();

            DateTimeFormatter inputFormatter = DateTimeFormat.forPattern("yyyy-MM-dd HH:mm:ss");
            DateTime start = inputFormatter.parseDateTime(startTime);
            DateTime end = inputFormatter.parseDateTime(endTime);

            switch (granularity) {
                case 5:
                case 60:
                    TimeUtil.handleMinutesAndHours(start, end, granularity, categories);
                    break;
                case 1440:
                    TimeUtil.handleDays(start, end, categories);
                    break;
                default:
                    throw new IllegalArgumentException("Unsupported granularity: " + granularity);
            }

            for (GroupMessageStatisticsDto item : groupMessageStatistics) {
                groupNumberToDate.put((item.getIsInner() == 0 ? "客户" : item.getSenderNumber()) + "-" + item.getTimeGranularity(), item.getGroupMessageNumber());
            }

            //保存每个tam的数据
            Map<String, List<Integer>> seriesTamMap = new HashMap<>();

            //构造每个点的数据
            Map<String, List<Integer>> series = new HashMap<>();
            //List<Integer> tamSeriesArray = new ArrayList<>();
            List<Integer> customerSeriesArray = new ArrayList<>();

            //汇总
            List<Integer> allGroupMessageNumber = new ArrayList<>();

            for (String item : categories) {
                String customerKey = "客户" + "-" + item;
                Integer allMessageNumber = 0;
                customerSeriesArray.add(groupNumberToDate.containsKey(customerKey) ? groupNumberToDate.get(customerKey) : 0);
                allMessageNumber += (groupNumberToDate.containsKey(customerKey) ? groupNumberToDate.get(customerKey) : 0);

                for (Map.Entry<String, String> entry : ConstValues.tamToSenderNumberMap.entrySet()) {
                    String key = entry.getKey();
                    String tamKey = key + "-" + item;
                    if (seriesTamMap.containsKey(key)) {
                        seriesTamMap.get(key).add(groupNumberToDate.containsKey(tamKey) ? groupNumberToDate.get(tamKey) : 0);
                    } else {
                        List<Integer> tamGroupMessageNumber = new ArrayList<>();
                        tamGroupMessageNumber.add(groupNumberToDate.containsKey(tamKey) ? groupNumberToDate.get(tamKey) : 0);
                        seriesTamMap.put(key, tamGroupMessageNumber);
                    }
                    allMessageNumber += (groupNumberToDate.containsKey(tamKey) ? groupNumberToDate.get(tamKey) : 0);
                }
                allGroupMessageNumber.add(allMessageNumber);
            }

            series.put("客户", customerSeriesArray);
            series.put("全部", allGroupMessageNumber);

            for (Map.Entry<String, String> entry : ConstValues.tamToSenderNumberMap.entrySet()) {
                String key = entry.getKey();
                String value = entry.getValue();
                series.put(value, seriesTamMap.get(key));
            }

//            ConstValues.tamToSenderNumberMap.forEach((key, value) -> {
//                series.put(value, seriesTamMap.get(key));
//            });

            JSONObject data = new JSONObject();
            data.put("categories", categories);
            JSONArray seriesArray = new JSONArray();

            for (Map.Entry<String, List<Integer>> entry : series.entrySet()) {
                String key = entry.getKey();
                List<Integer> value = entry.getValue();
                JSONObject seriesObj = new JSONObject();
                seriesObj.put("name", key);
                seriesObj.put("data", value);
                seriesArray.add(seriesObj);
            }

//            series.forEach((key, value) -> {
//                JSONObject seriesObj = new JSONObject();
//                seriesObj.put("name", key);
//                seriesObj.put("data", value);
//                seriesArray.add(seriesObj);
//            });
            data.put("series", seriesArray);
            return data.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/group_message/getGroupMessage] err");
            e.printStackTrace();
            return JSONObject.parse("{msg:'err'}").toString();
        }
    }


}
