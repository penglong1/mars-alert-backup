package com.mars.alert.controller;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mars.tools.WechatTool;
import com.mars.util.MarsUtil;
import com.qiniu.util.Auth;
import com.qiniu.util.StringMap;

import net.sf.json.JSONObject;

@RestController
public class QiniuController {
	protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

	@CrossOrigin
	@RequestMapping(value = "/api/user/overview", produces = "application/json;charset=UTF-8")
	public String loadAllAlerts(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {

		JSONObject obj = JSONObject.fromObject(
				"{\"id\":3241,\"created_at\":\"2017-10-31T14:35:35+08:00\",\"updated_at\":\"2020-04-20T16:59:23.170546842+08:00\",\"username\":\"gebo\",\"status\":\"活动\",\"email\":\"gebo@qiniu.com\",\"is_admin\":true,\"fullname\":\"葛波\",\"nickname\":\"葛波\",\"staff_id\":\"0120\",\"phone\":\"15558070375\",\"title\":\"平台工具组负责人\",\"qqs\":\"123956384\",\"parent_staff_id\":\"0024\",\"division\":\"富媒体\",\"division_id\":\"030027\",\"department\":\"视频云\",\"department_id\":\"040051\",\"hire_date\":\"2014-08-26T08:00:00+08:00\",\"location\":\"上海\",\"sf_sales_id\":\"00528000005v3U7AAI\",\"sf_sales_role\":\"技术支持\",\"sf_role_id\":\"00E28000000dVLHEA2\",\"last_active_ip\":\"127.0.0.1\",\"last_active_at\":\"2020-04-20T16:59:23.162020263+08:00\",\"rolables\":{\"acss\":\"*\",\"approvals\":\"*\",\"articles\":\"*\",\"developer_events\":\"*\",\"developers\":\"*\",\"fusionstats\":\"*\",\"issues\":\"*\",\"messaging\":\"*\",\"official\":\"*\",\"pilistats\":\"*\",\"qq\":\"*\",\"sdk_customers\":\"*\",\"stalker\":\"*\",\"status\":\"*\",\"tickets\":\"*\",\"tools\":\"*\"}}");
		return obj.toString();
	}

	@CrossOrigin
	@RequestMapping(value = "/api/mars_alert/uploader/token", produces = "application/json;charset=UTF-8")
	public String getUpToken(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/uploader/token] in");
		logger.info("[api/uploader/token] body:" + body);
		Auth auth = Auth.create(MarsUtil.getPropertiesValue("params.SendMessageTool.ak"),
				MarsUtil.getPropertiesValue("params.SendMessageTool.sk"));
		StringMap putPolicy = new StringMap();
		putPolicy.put("returnBody", "{\"mimeType\": $(mimeType),\"key\":$(key)}");
		String upToken = auth.uploadToken("qiniualert", null, 3600000, putPolicy);
		JSONObject obj = null;
		try {
			obj = JSONObject.fromObject("{domain:\"" + MarsUtil.getPropertiesValue("params.Temp.domain")
					+ "\",qiniutoken:\"" + upToken + "\",wechattoken:\"" + WechatTool.getWechatToken() + "\"}");
		} catch (Exception e) {
			logger.error("[api/alert/createalert] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return obj.toString();
	}

}
