package com.mars.qq.schedule;

import com.mars.qq.dao.QqDao;
import com.mars.qq.entity.QqGroupProposal;
import com.mars.ticket.controller.TicketController;
import net.sf.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class QqProposalSchedule {

    private Logger logger = LoggerFactory.getLogger(QqProposalSchedule.class);

    @Autowired
    private QqDao qqDao;

    @Async
    @Scheduled(cron = "0 10 15 * * *")
    public void checkProposalAccessTime() {
        logger.info("[checkProposalAccessTime] in");
        try {
            List<QqGroupProposal> proposals = qqDao.getProposalsWithNullAccessTime();
            logger.info("[checkProposalAccessTime] found " + proposals.size() + " proposals to check");
            for (QqGroupProposal p : proposals) {
                try {
                    String currentLevel = TicketController.getCurrentLevel(p.getUid());
                    logger.info("[checkProposalAccessTime] uid=" + p.getUid() + ", level=" + currentLevel);
                    if (TicketController.isLevelQualified(currentLevel)) {
                        qqDao.updateAccessTime(p.getId());
                        logger.info("[checkProposalAccessTime] updated access_time for id=" + p.getId() + ", uid=" + p.getUid());
                    }
                } catch (Exception e) {
                    logger.error("[checkProposalAccessTime] error checking uid=" + p.getUid(), e);
                }
            }
        } catch (Exception e) {
            logger.error("[checkProposalAccessTime] err", e);
        }
        logger.info("[checkProposalAccessTime] out");
    }
}