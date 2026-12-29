package com.mars.sub2api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * sub2api 容量充足账号数量统计定时任务
 * 每 5 分钟执行一次，统计两个平台中容量足够的账号数量
 * 容量足够判定：five_hour 和 seven_day 的 utilization 均在 95% 及以下
 */
@Component
@EnableAsync
public class Sub2ApiCapacityCountCronJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private Sub2ApiCapacityCountService sub2ApiCapacityCountService;

    /**
     * 每 5 分钟执行一次容量统计
     */
    @Async
    @Scheduled(cron = "0 */5 * * * *")
    public void countCapacity() {
        logger.info("[sub2api容量统计] 开始定时任务...");
        long startTime = System.currentTimeMillis();
        try {
            sub2ApiCapacityCountService.countAllPlatforms();
        } catch (Exception e) {
            logger.error("[sub2api容量统计] 定时任务执行异常: {}", e.getMessage(), e);
        }
        long elapsed = System.currentTimeMillis() - startTime;
        logger.info("[sub2api容量统计] 定时任务执行完毕，耗时: {}ms", elapsed);
    }
}