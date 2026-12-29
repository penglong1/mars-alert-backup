package com.mars.mvm.schedule;

import com.mars.mvm.dao.MvmReportConfigDao;
import com.mars.mvm.entity.MvmReportConfig;
import com.mars.mvm.service.MvmReportService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

@Component
public class MvmReportSchedule {
    private static final Logger logger = LoggerFactory.getLogger(MvmReportSchedule.class);
    private static final ZoneId CHINA = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    @Autowired
    private MvmReportConfigDao configDao;

    @Autowired
    private MvmReportService reportService;

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Shanghai")
    public void sendScheduledReport() {
        try {
            ZonedDateTime now = ZonedDateTime.now(CHINA);
            sendDueReports(now);
        } catch (Exception e) {
            logger.error("MVM定时报告任务失败", e);
        }
    }

    void sendDueReports(ZonedDateTime now) throws Exception {
        ZonedDateTime chinaNow = now.withZoneSameInstant(CHINA);
        String currentTime = chinaNow.format(TIME);
        LocalDate reportDate = chinaNow.toLocalDate().minusDays(1);
        for (MvmReportConfig config : configDao.listDue(currentTime)) {
            try {
                logger.info("report-{} 到达发送时间，开始执行，reportId={}, scheduledTime={}", config.getUid(), config.getId(), currentTime);
                // Claim and running record are created atomically inside send().
                reportService.send(config, reportDate);
            } catch (Exception e) {
                logger.error("report-{} MVM报告发送失败，reportId={}", config.getUid(), config.getId(), e);
            }
        }
    }
}
