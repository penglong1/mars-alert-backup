package com.mars.sub2api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * sub2api 错误监控定时任务
 * 每 1 分钟执行一次，检查两个平台的 error_count_total
 * 如果 error_count_total > 0 则通过企业微信群机器人告警
 */
@Component
@EnableAsync
public class Sub2ApiMonitorCronJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private Sub2ApiMonitorService sub2ApiMonitorService;

    /**
     * 每 30 秒执行一次 sub2api 错误监控
     */
    @Async
    @Scheduled(cron = "0/30 * * * * *")
    public void monitorSub2ApiError() {
        logger.info("[sub2api监控] 开始定时任务...");
        long startTime = System.currentTimeMillis();
        try {
            sub2ApiMonitorService.monitorAllPlatforms();
        } catch (Exception e) {
            logger.error("[sub2api监控] 定时任务执行异常: {}", e.getMessage(), e);
        }
        long elapsed = System.currentTimeMillis() - startTime;
        logger.info("[sub2api监控] 定时任务执行完毕，耗时: {}ms", elapsed);
    }
}