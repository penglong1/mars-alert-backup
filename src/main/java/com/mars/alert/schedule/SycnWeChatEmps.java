package com.mars.alert.schedule;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import org.apache.http.client.ClientProtocolException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.mars.alert.dao.BasicSessionDao;
import com.mars.alert.entity.BasicSession;
import com.mars.util.IDUtils;
import com.mars.util.MarsUtil;
import com.mars.tools.*;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@Component
public class SycnWeChatEmps {

	@Autowired
	BasicSessionDao basicSessionDao;

	//@Scheduled(cron = "* 0/3 * ? * *")
	@Scheduled(cron = "0 30 08 ? * *")
	public void sycnQQGroups() throws ClientProtocolException, IOException {

		try {
			if ("on".equalsIgnoreCase(MarsUtil.getPropertiesValue("params.MyRobot.switch"))) {
				List<BasicSession> basicsessionsForWechat = new ArrayList<BasicSession>();
				List<BasicSession> basicsessionsForPhone = new ArrayList<BasicSession>();
				List<BasicSession> basicsessionsForEmail = new ArrayList<BasicSession>();
				String[] depts = MarsUtil.getPropertiesValue("params.SycnWeChatEmps.departments").split(",");

				for (String dept : depts) {
					JSONArray emps = WechatTool.getAllEmployeesByDepartment(dept);
					for (Object obj : emps) {
						JSONObject emp = (JSONObject) obj;
						JSONObject userdetails = WechatTool.getUserInfoByUser(emp.getString("userid").trim());
						basicsessionsForWechat = basicSessionDao.getWechatEmps("企业微信个人",emp.getString("userid").trim());
						basicsessionsForPhone = basicSessionDao.getWechatEmps("短信",userdetails.getString("mobile"));
						basicsessionsForEmail = basicSessionDao.getWechatEmps("邮箱",userdetails.getString("email"));
						//sycn wechat
						if (basicsessionsForWechat.size() > 0) {
							BasicSession session = basicsessionsForWechat.get(0);
							basicSessionDao.updateSession(session.getId(), emp.getString("name").trim(),
									session.getType(), emp.getString("userid").trim());
						} else {
							basicSessionDao.createOneSession(emp.getString("name").trim(), "企业微信个人",
									emp.getString("userid").trim(), "WECHATROBOT", IDUtils.createID("USER"));
						}
						//sycn phone
						if (basicsessionsForPhone.size() > 0) {
							BasicSession session = basicsessionsForPhone.get(0);
							basicSessionDao.updateSession(session.getId(), emp.getString("name").trim(),
									session.getType(), userdetails.getString("mobile"));
						} else {
							if(!"".equalsIgnoreCase(userdetails.getString("mobile").trim())) {
								basicSessionDao.createOneSession(emp.getString("name").trim(), "短信",
										 userdetails.getString("mobile"), "WECHATROBOT", IDUtils.createID("USER"));
							}
						}
						//sycn email
						if (basicsessionsForEmail.size() > 0) {
							BasicSession session = basicsessionsForEmail.get(0);
							basicSessionDao.updateSession(session.getId(), emp.getString("name").trim(),
									session.getType(), userdetails.getString("email"));
						} else {
							if(!"".equalsIgnoreCase(userdetails.getString("email").trim())) {
							basicSessionDao.createOneSession(emp.getString("name").trim(), "邮箱",
									userdetails.getString("email"), "WECHATROBOT", IDUtils.createID("USER"));
							}
						}
					}
				}
			}
		} catch (Exception e) {
			System.out.println("sycnQQGroups err:" + e.getMessage());
		}

	}
}
