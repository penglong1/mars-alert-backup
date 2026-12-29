package com.mars.sub2api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableAsync
public class Sub2ApiRequestErrorRateCronJob {

    private static final Logger logger = LoggerFactory.getLogger(Sub2ApiRequestErrorRateCronJob.class);

    @Autowired
    private Sub2ApiRequestErrorRateService sub2ApiRequestErrorRateService;

    @Async
    @Scheduled(cron = "0 */5 * * * *")
    public void checkRequestErrorRate() {
        logger.info("[sub2api请求错误率] 开始定时任务...");
        long startTime = System.currentTimeMillis();
        try {
            sub2ApiRequestErrorRateService.checkAllPlatforms();
        } catch (Exception e) {
            logger.error("[sub2api请求错误率] 定时任务执行异常: {}", e.getMessage(), e);
        }
        logger.info("[sub2api请求错误率] 定时任务执行完毕，耗时: {}ms",
                System.currentTimeMillis() - startTime);
    }
}
