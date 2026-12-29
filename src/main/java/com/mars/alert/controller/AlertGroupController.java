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

import com.mars.alert.dao.AlertGroupDao;
import com.mars.alert.entity.AlertGroup;
import com.mars.util.IDUtils;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@RestController
public class AlertGroupController {
	protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

	@Autowired
	private AlertGroupDao alertGroupDao;

	/**
	 * @param cmd
	 * @param body
	 * @param request
	 * @param response
	 * @return
	 */
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/alertgroup/getTableData", produces = "application/json;charset=UTF-8")
	public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/alertgroup/getTableData] in");
		logger.info("[api/alertgroup/getTableData] body:" + body);
		JSONObject bodyJson = null;
		List<AlertGroup> groups = new ArrayList<AlertGroup>();
		int page = 1;
		String alertgroupkey = "";
		String name = "";
		String starttime = "1970-03-26 09:52:01";
		String endtime = "3030-03-26 09:52:01";
		int groupCount = 0;
		String createdby = "";

		try {
			bodyJson = JSONObject.fromObject(body);
			if (bodyJson == null) {
				logger.error("[api/alertgroup/getTableData] err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get page
			page = bodyJson.getInt("page");
			// vefiry page
			if (page <= 0) {
				logger.error("[api/alertgroup/getTableData] page number err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get query value
			String filterType = bodyJson.getString("filterType");
			String filterValue = bodyJson.getString("filterValue");
			if ("alertgroupkey".equalsIgnoreCase(filterType)) {
				alertgroupkey = filterValue;
			} else if ("name".equalsIgnoreCase(filterType)) {
				name = filterValue;
			} else if ("createdate".equalsIgnoreCase(filterType)) {
				String createdate[] = filterValue.split(",");
				starttime = createdate[0];
				endtime = createdate[1];
			} else if ("createdby".equalsIgnoreCase(filterType)) {
				createdby = filterValue;
			}

			groups = alertGroupDao.getAlertGroups((page - 1) * 15, alertgroupkey, name, starttime, endtime, createdby);
			groupCount = alertGroupDao.getGroupsCount(alertgroupkey, name, starttime, endtime, createdby);
		} catch (Exception e) {
			logger.error("[api/alertgroup/getTableData] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}
		
		JSONArray groupsArray = JSONArray.fromObject(groups);

		JSONObject ret = new JSONObject();
		ret.put("data", groupsArray);
		ret.put("total", groupCount);
		return ret.toString();
	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/alertgroup/deleteGroup", produces = "application/json;charset=UTF-8")
	public String deleteGroup(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/alertgroup/deleteGroup] in");
		logger.info("[api/alertgroup/deleteGroup] body:" + body);
		JSONObject bodyJson = null;
		String id = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			id = bodyJson.getString("id");
			alertGroupDao.deleteOneGroup(id);
		} catch (Exception e) {
			logger.error("[api/alertgroup/deleteGroup] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/alertgroup/creategroup", produces = "application/json;charset=UTF-8")
	public String createGroup(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/alertgroup/creategroup] in");
		logger.info("[api/alertgroup/creategroup] body:" + body);
		JSONObject bodyJson = null;
		String name = "";
		String createdby = "";
		JSONArray alertGroupBasicSessionArr = null;
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
		try {
			bodyJson = JSONObject.fromObject(body);
			name = bodyJson.getString("name");
			alertGroupBasicSessionArr = bodyJson.getJSONArray("alertGroupBasicSessionArr");
			createdby = bodyJson.getString("createdby");
			AlertGroup alertgroup = new AlertGroup();
			alertgroup.setName(name);
			alertgroup.setCreatedby(createdby);
			alertgroup.setCreatedate(sdf.format(new Date()));
			alertgroup.setId(IDUtils.createID("GROUP"));
			alertGroupDao.createOneGroup(alertgroup.getName(), alertgroup.getCreatedby(), alertgroup.getId(),alertGroupBasicSessionArr);
			
		} catch (Exception e) {
			logger.error("[api/alertgroup/creategroup] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/alertgroup/updategroup", produces = "application/json;charset=UTF-8")
	public String updateGroup(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/alertgroup/updategroup] in");
		logger.info("[api/alertgroup/updategroup] body:" + body);
		JSONObject bodyJson = null;
		String groupid = "";
		String name = "";
		JSONArray alertGroupBasicSessionArr = null;
		try {
			bodyJson = JSONObject.fromObject(body);
			groupid = bodyJson.getString("id");
			name = bodyJson.getString("name");
			alertGroupBasicSessionArr = bodyJson.getJSONArray("basicSessionList");
			alertGroupDao.updateGroup(name,groupid,alertGroupBasicSessionArr);
			
		} catch (Exception e) {
			logger.error("[api/alertgroup/updategroup] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}
}
