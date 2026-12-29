package com.mars.alert.jobDetailhandler;

import com.mars.alert.dao.AlertDao;
import com.mars.alert.dao.BasicSessionDao;
import com.mars.alert.entity.BasicSession;
import com.mars.tools.*;

import com.mars.util.MarsUtil;

import java.util.ArrayList;
import java.util.List;

public class JobDetalsHandlerThread implements Runnable {

	public String alertid;

	public String basicsessionid;

	public AlertDao alertDao;

	public BasicSessionDao basicSessionDao;

	public String content;

	public String signature;

	public String getAlertid() {
		return alertid;
	}

	public void setAlertid(String alertid) {
		this.alertid = alertid;
	}

	public String getBasicsessionid() {
		return basicsessionid;
	}

	public void setBasicsessionid(String basicsessionid) {
		this.basicsessionid = basicsessionid;
	}

	public String getContent() {
		return content;
	}

	public void setContent(String content) {
		this.content = content;
	}

	public String getSignature() {
		return signature;
	}

	public void setSignature(String signature) {
		this.signature = signature;
	}

	public AlertDao getAlertDao() {
		return alertDao;
	}

	public void setAlertDao(AlertDao alertDao) {
		this.alertDao = alertDao;
	}

	public BasicSessionDao getBasicSessionDao() {
		return basicSessionDao;
	}

	public void setBasicSessionDao(BasicSessionDao basicSessionDao) {
		this.basicSessionDao = basicSessionDao;
	}

	@Override
	public void run() {
		String picurls = "";
		try {
			picurls = alertDao.getpicUrlsByAlertId(this.alertid);
			List<BasicSession> basicSessions = basicSessionDao.getSessionsById(basicsessionid);
			if (basicSessions.size() >= 0) {
				BasicSession session = basicSessions.get(0);
				if (session.getType().equalsIgnoreCase("对外qq群")) {
					if ("on".equalsIgnoreCase(MarsUtil.getPropertiesValue("params.MyRobot.switch"))) {
						SendQQTool.sendGroupMessage(
								"【" + this.signature + "】" + "\n"
										+ this.content.
										 replace("</p>", "</p>\n").replaceAll("<[.[^<]]*>", ""),
								session.getDestination());
						alertDao.updateJobDetails(alertid, basicsessionid, "1",
								"destination:" + session.getDestination());
					} else {
						alertDao.updateJobDetails(alertid, basicsessionid, "2", "机器人目前是关闭状态");
					}
				} else if (session.getType().equalsIgnoreCase("对外微信群")) {
					alertDao.updateJobDetails(alertid, basicsessionid, "2", "暂时不支持此类基础会话类型");
				} else if (session.getType().equalsIgnoreCase("企业微信个人")) {
					// send words
					WechatTool
							.sendWechatMessageToPerson(
									"【" + this.signature + "】" + "<br>"
											+ this.content.replace("</p>", "</p><br>")
													.replaceAll("<(?!\\/?br\\/?.+?>)[^<>]*>", ""),
									session.getDestination());

					// send pics
					String[] pics = picurls.split("----");
					for (String pic : pics) {
						if (!"".equals(pic)) {
							String[] picMediaIds = pic.split("@@@@");
							if (!"".equals(picMediaIds[1])) {
								WechatTool.sendWechatPictureToPerson(picMediaIds[1], session.getDestination());
							}

						}
					}
					alertDao.updateJobDetails(alertid, basicsessionid, "1", "destination:" + session.getDestination());
				} else if (session.getType().equalsIgnoreCase("企业微信群")) {
					WechatTool.sendWechatMessageToGroup(
							"【" + this.signature + "】" + "\n"
									+ this.content.replace("</p>", "</p>\n").replaceAll("<[.[^<]]*>", ""),
							session.getDestination());
					// send pics
					String[] pics = picurls.split("----");
					for (String pic : pics) {
						if (!"".equals(pic)) {
							String[] picMediaIds = pic.split("@@@@");
							if (!"".equals(picMediaIds[1])) {
								WechatTool.sendWechatPictureToGroupByBase64(picMediaIds[0], session.getDestination(),false);
							}
						}
					}
					alertDao.updateJobDetails(alertid, basicsessionid, "1", "destination:" + session.getDestination());
				} else if (session.getType().equalsIgnoreCase("邮箱")) {
					// send pics
					List<String> qiniuUrls = new ArrayList<String>();
					String[] pics = picurls.split("----");
					for (String pic : pics) {
						if (!"".equals(pic)) {
							String[] picMediaIds = pic.split("@@@@");
							if (!"".equals(picMediaIds[0])) {
								qiniuUrls.add(picMediaIds[0]);
							}
						}
					}

					SendmailTool.sendEmail(session.getDestination(),
							"【" + this.signature + "】"
									+ (this.content.replaceAll("<[.[^<]]*>", "").length() > 10
											? this.content.replaceAll("<[.[^<]]*>", "").substring(0, 10) + "..."
											: this.content.replaceAll("<[.[^<]]*>", "")),
							this.content, qiniuUrls);
					alertDao.updateJobDetails(alertid, basicsessionid, "1", "destination:" + session.getDestination());
				} else if (session.getType().equalsIgnoreCase("短信")) {
					String ret = SendMessageTool.sendMessage("【" + this.signature + "】" + "\n"
							+ (this.content.replace("</p>", "</p>\n").replaceAll("<[.[^<]]*>", "").length() > 100
									? this.content.replace("</p>", "</p>\n").replaceAll("<[.[^<]]*>", "").substring(0,
											100) + "..."
									: this.content.replace("</p>", "</p>\n").replaceAll("<[.[^<]]*>", "")),
							session.getDestination());
					alertDao.updateJobDetails(alertid, basicsessionid, "1",
							"destination:" + session.getDestination() + "---" + ret);
				}
			} else {
				alertDao.updateJobDetails(alertid, basicsessionid, "2", "此基础会话消失了");
			}

		} catch (Exception e) {
			// TODO: handle exception
			e.printStackTrace();
			try {
				alertDao.updateJobDetails(alertid, basicsessionid, "2", "报错了:" + e.getMessage());
			} catch (Exception e1) {
				// TODO Auto-generated catch block
				e1.printStackTrace();
			}
		}

	}

}
