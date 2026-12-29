package com.mars.alert.controller;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mars.alert.dao.AlertDao;
import com.mars.alert.entity.Alert;
import com.mars.alert.entity.Signature;
import com.mars.tools.WechatTool;
import com.mars.util.IDUtils;
import com.mars.util.MarsUtil;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@RestController
public class AlertController {
	protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

	@Autowired
	private AlertDao alertDao;
	

	/**
	 * @param cmd
	 * @param body
	 * @param request
	 * @param response
	 * @return
	 */
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/alert/getTableData", produces = "application/json;charset=UTF-8")
	public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/alert/getTableData] in");
		logger.info("[api/alert/getTableData] body:" + body);
		JSONObject bodyJson = null;
		List<Alert> alerts = new ArrayList<Alert>();
		int page = 1;
		String alertkey = "";
		String content = "";
		String starttime = "1970-03-26 09:52:01";
		String endtime = "3030-03-26 09:52:01";
		int alertCount = 0;
		String createdby = "";
		String signatureContent = "";

		try {
			bodyJson = JSONObject.fromObject(body);
			if (bodyJson == null) {
				logger.error("[api/alert/getTableData] err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get page
			page = bodyJson.getInt("page");
			// vefiry page
			if (page <= 0) {
				logger.error("[api/alert/getTableData] page number err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get query value
			String filterType = bodyJson.getString("filterType");
			String filterValue = bodyJson.getString("filterValue");
			if ("alertkey".equalsIgnoreCase(filterType)) {
				alertkey = filterValue;
			} else if ("content".equalsIgnoreCase(filterType)) {
				content = filterValue;
			} else if ("createdate".equalsIgnoreCase(filterType)) {
				String createdate[] = filterValue.split(",");
				starttime =createdate[0];
				endtime = createdate[1];
			} else if ("createdby".equalsIgnoreCase(filterType)) {
				createdby = filterValue;
			} else if ("signaturecontent".equalsIgnoreCase(filterType)) {
				signatureContent = filterValue;
			}

			alerts = alertDao.getAlerts((page - 1) * 15, alertkey, content, starttime, endtime, createdby,
					signatureContent);
			alertCount = alertDao.getAlertsCount(alertkey, content, starttime, endtime, createdby, signatureContent);
		} catch (Exception e) {
			logger.error("[api/alert/getTableData] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}
		
		JSONArray alertsArray = JSONArray.fromObject(alerts);

		JSONObject ret = new JSONObject();
		ret.put("data", alertsArray);
		ret.put("total", alertCount);
		return ret.toString();
	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/alert/createalert", produces = "application/json;charset=UTF-8")
	public String createalert(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/alert/createalert] in");
		logger.info("[api/alert/createalert] body:" + body);
		JSONObject bodyJson = null;
		String content = "";
		String createdby = "";
		String signatureid = "";
		// String signatureContent = "";
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
		List<String> hrefs = null;
		String finalJobDetailsHrefCombos = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			content = bodyJson.getString("content");
			createdby = bodyJson.getString("createdby");
			signatureid = bodyJson.getJSONObject("signature").getString("id");
			// signatureContent = bodyJson.getJSONObject("signature").getString("content");
			JSONArray assigners = bodyJson.getJSONArray("assigners");
			Signature signature = new Signature();
			signature.setId(signatureid);
			//get hrefs
			hrefs = MarsUtil.getImgSrc(content);
			for(String href :hrefs) {
				String mediaid = WechatTool.getMediaIdFromUrl(href,"image",false);
				if(mediaid !=null && !"".equals(mediaid)) {
					finalJobDetailsHrefCombos = finalJobDetailsHrefCombos+href+"@@@@"+mediaid+"----";
				}
			}
			content = MarsUtil.formatHtml(content);
			Alert alert = new Alert();
			alert.setSignature(signature);
			alert.setContent(content);
			alert.setCreatedby(createdby);
			alert.setCreatedate(sdf.format(new Date()));
			alert.setStatus("等待审核");
			alert.setId(IDUtils.createID("ALERT"));
			alertDao.createOneAlert(alert.getContent(), alert.getSignature().getId(), alert.getCreatedby(),
					alert.getId(), alert.getStatus(),assigners,finalJobDetailsHrefCombos);
		} catch (Exception e) {
			logger.error("[api/alert/createalert] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/alert/updateAlertStatus", produces = "application/json;charset=UTF-8")
	public String deleteGroup(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/alert/updateAlertStatus] in");
		logger.info("[api/alert/updateAlertStatus] body:" + body);
		JSONObject bodyJson = null;
		String content = "";
		String signatureContent = "";
		String alertid = "";
		String status = "";

		try {
			bodyJson = JSONObject.fromObject(body);
			alertid = bodyJson.getString("id");
			status = bodyJson.getString("status");
			content = bodyJson.getString("content");
			signatureContent = bodyJson.getJSONObject("signature").getString("content");
			JSONArray assigners = bodyJson.getJSONArray("assigners");
			alertDao.updateAlertStatus(alertid, status,assigners,content,signatureContent);

		} catch (Exception e) {
			logger.error("[api/alert/updateAlertStatus] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();
	}

}
