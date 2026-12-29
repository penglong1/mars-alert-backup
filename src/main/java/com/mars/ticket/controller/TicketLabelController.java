package com.mars.ticket.controller;


import com.alibaba.fastjson.JSONArray;
import com.alibaba.fastjson.JSONObject;
import com.mars.ticket.dao.TicketLabelDao;
import com.mars.ticket.entity.TicketLabelCountDto;
import com.mars.ticket.entity.TicketLabelCountVo;
import com.mars.ticket.entity.TicketLabelTrendDto;
import com.mars.util.TimeUtil;
import org.joda.time.DateTime;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.sql.SQLException;
import java.util.*;

@RestController
@RequestMapping("api/mars_alert/ticket/label")
@CrossOrigin
public class TicketLabelController {

    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());


    @Autowired
    private TicketLabelDao ticketLabelDao;


    @GetMapping("/labelCount")
    public TicketLabelCountDto getLabelsBYGroupCount(@RequestParam("startDate") String startDate,
                                                     @RequestParam("endDate") String endDate,
                                                     @RequestParam("page") int page,
                                                     @RequestParam(value = "pageSize") int pageSize) {
        logger.info("[api/mars_alert/ticket/label/count] in");
        logger.info("[api/mars_alert/ticket/label/count] startDate:{},endDate:{},page:{},pageSize:{}", startDate, endDate, page, pageSize);

        // 解析 startDate 并转换为当天的开始时间戳
        long startTimestamp = TimeUtil.getCurrentDayTimestamp(startDate) / 1000;
        // 解析 endDate 并转换为下一天的开始时间戳
        long endTimestamp = TimeUtil.getNextDayTimestamp(endDate) / 1000;
        try {
            return ticketLabelDao.countTicketLabel(startTimestamp, endTimestamp, page, pageSize);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }


    @PostMapping("/labelTrend")
    public Map<String, Object> getLabelsTrend(@RequestBody TicketLabelTrendDto ticketLabelTrendDto) {
        logger.info("[api/mars_alert/ticket/label/labelTrend] in");
        logger.info("[api/mars_alert/ticket/label/labelTrend] params:{}", ticketLabelTrendDto);

        try {
            // 获取粒度参数，默认为天
            String granularity = ticketLabelTrendDto.getGranularity();
            if (granularity == null || granularity.isEmpty()) {
                granularity = "day";
            }

            // 获取日期范围
            List<String> dateRange = ticketLabelTrendDto.getDate();
            if (dateRange == null || dateRange.size() != 2) {
                throw new IllegalArgumentException("日期范围参数不正确");
            }

            DateTimeFormatter inputFormatter = DateTimeFormat.forPattern("yyyy-MM-dd");
            DateTime startDate = inputFormatter.parseDateTime(dateRange.get(0));
            DateTime endDate = inputFormatter.parseDateTime(dateRange.get(1));

            // 根据粒度获取对应的数据
            Map<String, Integer> labelsTrend = ticketLabelDao.getLabelsTrend(ticketLabelTrendDto);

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
            for (String label : ticketLabelTrendDto.getLabels()) {
                List<Integer> data = new ArrayList<>();
                for (String timeUnit : categories) {
                    // 查找该标签在该时间单位内的所有记录并求和
                    int total = 0;
                    String prefix = label + "-";
                    for (String key : labelsTrend.keySet()) {
                        if (key.startsWith(prefix)) {
                            String datePart = key.substring(prefix.length());
                            // 将日期转换为当前粒度进行匹配
                            try {
                                DateTime date = inputFormatter.parseDateTime(datePart);
                                String formattedDate = outputFormatter.print(date);
                                if (formattedDate.equals(timeUnit)) {
                                    total += labelsTrend.get(key);
                                }
                            } catch (Exception e) {
                                logger.warn("日期格式解析错误: {}", datePart, e);
                            }
                        }
                    }
                    data.add(total);
                }
                series.put(label, data);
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
            logger.error("获取标签趋势数据失败", e);
            throw new RuntimeException("获取标签趋势数据失败", e);
        }
    }


}
