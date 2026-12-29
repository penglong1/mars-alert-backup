package com.mars.sub2api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * sub2api 对话质量监控定时任务
 * 每 15 秒执行一次，调用大模型对话接口检查响应是否正常
 * 如果响应异常则通过企业微信群机器人告警
 * 并发控制为 5（通过内部线程池限制）
 */
@Component
@EnableAsync
public class Sub2ApiChatMonitorCronJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private Sub2ApiChatMonitorService sub2ApiChatMonitorService;

    /**
     * 每 15 秒执行一次对话质量检测
     */
//    @Async
//    @Scheduled(cron = "0/15 * * * * *")
    public void monitorChatQuality() {
        logger.info("[sub2api对话监控] 开始定时任务...");
        long startTime = System.currentTimeMillis();
        try {
            sub2ApiChatMonitorService.executeCheck();
        } catch (Exception e) {
            logger.error("[sub2api对话监控] 定时任务执行异常: {}", e.getMessage(), e);
        }
        long elapsed = System.currentTimeMillis() - startTime;
        logger.info("[sub2api对话监控] 定时任务触发完毕，提交耗时: {}ms", elapsed);
    }
}