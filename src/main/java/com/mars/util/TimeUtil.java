package com.mars.util;

import org.joda.time.DateTime;
import org.joda.time.format.DateTimeFormat;
import org.joda.time.format.DateTimeFormatter;

import java.util.Set;

public class TimeUtil {

    //转换为当天的开始时间戳 ms
    public static long getCurrentDayTimestamp(String currentDay) {
        // 定义日期格式
        DateTimeFormatter formatter = DateTimeFormat.forPattern("yyyy-MM-dd");

        // 解析 startDate 并转换为当天的开始时间戳
        DateTime dateTime = formatter.parseDateTime(currentDay).withTimeAtStartOfDay();
        return dateTime.getMillis();
    }


    //转换为下一天的开始时间戳 ms
    public static long getNextDayTimestamp(String currentDay) {
        // 定义日期格式
        DateTimeFormatter formatter = DateTimeFormat.forPattern("yyyy-MM-dd");

        // 解析 startDate 并转换为当天的开始时间戳
        DateTime dateTime = formatter.parseDateTime(currentDay).withTimeAtStartOfDay().plusDays(1);
        return dateTime.getMillis();
    }



    public static void handleMinutesAndHours(DateTime start, DateTime end, int granularity, Set<String> categories) {
        DateTime alignedStart = alignStart(start, granularity);
        DateTime alignedEnd = alignEnd(end, granularity);

        if (alignedStart.isAfter(alignedEnd)) {
            return;
        }

        DateTimeFormatter formatter = (granularity == 5)
                ? DateTimeFormat.forPattern("yyyy-MM-dd HH:mm")
                : DateTimeFormat.forPattern("yyyy-MM-dd HH:00");

        DateTime current = alignedStart;
        while (!current.isAfter(alignedEnd)) {
            categories.add(current.toString(formatter));
            current = current.plusMinutes(granularity);
        }
    }

    public static void handleDays(DateTime start, DateTime end, Set<String> categories) {
        DateTimeFormatter formatter = DateTimeFormat.forPattern("yyyy-MM-dd");
        DateTime currentDay = start.withTimeAtStartOfDay(); // 直接截断到当天零点
        DateTime endDay = end.withTimeAtStartOfDay();

        while (!currentDay.isAfter(endDay)) {
            categories.add(currentDay.toString(formatter));
            currentDay = currentDay.plusDays(1);
        }
    }

    public static void handleDays(DateTime start, DateTime end, Set<String> categories, DateTimeFormatter formatter) {
        DateTime current = start;
        while (!current.isAfter(end)) {
            categories.add(formatter.print(current));
            current = current.plusDays(1);
        }
    }

    /**
     * 处理周粒度的时间
     */
    public static void handleWeeks(DateTime start, DateTime end, Set<String> categories, DateTimeFormatter formatter) {
        DateTime current = start;
        while (!current.isAfter(end)) {
            categories.add(formatter.print(current));
            current = current.plusWeeks(1);
        }
    }

    /**
     * 处理月粒度的时间
     */
    public static void handleMonths(DateTime start, DateTime end, Set<String> categories, DateTimeFormatter formatter) {
        DateTime current = start;
        while (!current.isAfter(end)) {
            categories.add(formatter.print(current));
            // 移动到下个月的第一天
            current = current.plusMonths(1).withDayOfMonth(1);
        }
    }


    private static DateTime alignStart(DateTime time, int granularity) {
        if (granularity == 5) {
            // 向下取整到最近的5分钟整数倍
            int minute = time.getMinuteOfHour();
            int adjust = minute % 5;  // 直接取余数，不需要5 - (minute %5)
            return time.minusMinutes(adjust)  // 减去余数实现向下取整
                    .withSecondOfMinute(0)
                    .withMillisOfSecond(0);
        } else if (granularity == 60) {
            // 小时粒度向下取整到整点
            return time.withMinuteOfHour(0)
                    .withSecondOfMinute(0)
                    .withMillisOfSecond(0);
        }
        return time;
    }

    private static DateTime alignEnd(DateTime time, int granularity) {
        if (granularity == 5) {
            int minute = time.getMinuteOfHour();
            return time.withMinuteOfHour(minute - (minute % 5)).withSecondOfMinute(0).withMillisOfSecond(0);
        } else {
            return time.withMinuteOfHour(0).withMinuteOfHour(0).withMillisOfSecond(0);
        }
    }


}
