package com.mars.sub2api;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * sub2api 账号受限自动恢复定时任务
 * 每 15 秒执行一次，检测两个平台的账号临时受限状态
 * 如果发现受限账号且测试可用，则自动调用 recover-state 恢复
 */
@Component
@EnableAsync
public class Sub2ApiAccountRecoveryCronJob {

    private final Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private Sub2ApiAccountRecoveryService sub2ApiAccountRecoveryService;

    /**
     * 每 15 秒执行一次账号恢复检测
     */
    @Async
    @Scheduled(cron = "0/15 * * * * *")
    public void recoverSub2ApiAccounts() {
        logger.info("[sub2api账号恢复] 开始定时任务...");
        long startTime = System.currentTimeMillis();
        try {
            sub2ApiAccountRecoveryService.recoverAllPlatforms();
        } catch (Exception e) {
            logger.error("[sub2api账号恢复] 定时任务执行异常: {}", e.getMessage(), e);
        }
        long elapsed = System.currentTimeMillis() - startTime;
        logger.info("[sub2api账号恢复] 定时任务执行完毕，耗时: {}ms", elapsed);
    }
}