package com.mars.alert.schedule;

import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.forte.qqrobot.beans.messages.result.GroupList;
import com.forte.qqrobot.beans.messages.result.inner.Group;
import com.mars.alert.dao.BasicSessionDao;
import com.mars.alert.entity.BasicSession;
import com.mars.tools.qqrobot.MyRobot;
import com.mars.util.IDUtils;
import com.mars.util.MarsUtil;

@Component
public class SycnQQGroups {

	@Autowired
	BasicSessionDao basicSessionDao;

	@Scheduled(cron = "0 00 09 ? * *")
	//@Scheduled(cron = "0/40 * * ? * *")
	public void sycnQQGroups() {
		try {
			if ("on".equalsIgnoreCase(MarsUtil.getPropertiesValue("params.MyRobot.switch"))) {
				GroupList groups = MyRobot.msgSender.GETTER.getGroupList();
				List<BasicSession> basicsessions = new ArrayList<BasicSession>();
				for (Group group : groups) {
					basicsessions = basicSessionDao.getQQSessions(group.getCode().trim());
					if (basicsessions.size() > 0) {
						BasicSession session = basicsessions.get(0);
						basicSessionDao.updateSession(session.getId(), group.getName(), session.getType(),
								session.getDestination());
					} else {
						basicSessionDao.createOneSession(group.getName(), "对外qq群", group.getCode(), "QQROBOT",
								IDUtils.createID("USER"));
					}
				}
			}
		} catch (Exception e) {
			System.out.println("sycnQQGroups err:" + e.getMessage());
		}
		

	}
}
