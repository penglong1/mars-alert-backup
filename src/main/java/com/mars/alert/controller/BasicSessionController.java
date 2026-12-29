package com.mars.alert.controller;

import java.util.ArrayList;
import java.util.List;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.mars.alert.dao.BasicSessionDao;
import com.mars.alert.entity.BasicSession;
import com.mars.util.IDUtils;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@RestController
public class BasicSessionController {
	protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

	@Autowired
	private BasicSessionDao basicSessionDao;
	
	

	/**
	 * @param cmd
	 * @param body
	 * @param request
	 * @param response
	 * @return
	 */
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/basicsession/getTableData", produces = "application/json;charset=UTF-8")
	public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/basicsession/getTableData] in");
		logger.info("[api/basicsession/getTableData] body:" + body);
		JSONObject bodyJson = null;
		List<BasicSession> basicSessions = new ArrayList<BasicSession>();
		int page = 1;
		String basicsessionkey = "";
		String type = "";
		String destination = "";
		String name = "";
		String starttime = "1970-03-26 09:52:01";
		String endtime = "3030-03-26 09:52:01";
		String createdby="";
		String origin ="";
		int sessionCount = 0;

		try {
			bodyJson = JSONObject.fromObject(body);
			if (bodyJson == null) {
				logger.error("[api/basicsession/getTableData] err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get page
			page = bodyJson.getInt("page");
			// vefiry page
			if (page <= 0) {
				logger.error("[api/basicsession/getTableData] page number err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get query value
			String filterType = bodyJson.getString("filterType");
			String filterValue = bodyJson.getString("filterValue");
			if ("basicsessionkey".equalsIgnoreCase(filterType)) {
				basicsessionkey = filterValue;
			} else if ("type".equalsIgnoreCase(filterType)) {
				type = filterValue;
			} else if ("destination".equalsIgnoreCase(filterType)) {
				destination = filterValue;
				if(bodyJson.getString("origin") != null && bodyJson.getString("origin") .equals("fromtickets")){
					type = "企业微信个人";
				}
			} else if ("name".equalsIgnoreCase(filterType)) {
				name = filterValue;
			} else if ("createdate".equalsIgnoreCase(filterType)) {
				String createdate[] = filterValue.split(",");
				starttime = createdate[0];
				endtime = createdate[1];
			}else if("createdby".equalsIgnoreCase(filterType)){
				createdby = filterValue;
			}


			basicSessions = basicSessionDao.getSessions((page - 1) * 15, basicsessionkey, type, destination, name, starttime,
					endtime,createdby);
			sessionCount = basicSessionDao.getSessionsCount(basicsessionkey, type, destination, name, starttime,
					endtime,createdby);

		} catch (Exception e) {
			logger.error("[api/basicsession/getTableData] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		
		JSONArray basicSessionArray = JSONArray.fromObject(basicSessions);
		JSONObject ret = new JSONObject();
		ret.put("data", basicSessionArray);
		ret.put("total", sessionCount);
		return ret.toString();
	}
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/basicsession/getTableDataByIDs", produces = "application/json;charset=UTF-8")
	public String loadSessionsByIDs(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/basicsession/getTableDataByIDs] in");
		logger.info("[api/basicsession/getTableDataByIDs] body:" + body);
		JSONObject bodyJson = null;
		List<BasicSession> basicSessions = new ArrayList<BasicSession>();
		JSONArray params = null;
		List<String> ids = new ArrayList<String>();;
		try {
			bodyJson = JSONObject.fromObject(body);
			if (bodyJson == null) {
				logger.error("[api/basicsession/getTableDataByIDs] err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			params = bodyJson.getJSONArray("basicsessions");
			for(Object session:params) {
				JSONObject obj = (JSONObject) session;
				String id = obj.getString("id");
				ids.add(id);
			}
			basicSessions = basicSessionDao.getSessionsByIDs(ids);

		} catch (Exception e) {
			logger.error("[api/basicsession/getTableDataByIDs] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}
		
		JSONArray basicSessionArray = JSONArray.fromObject(basicSessions);
		JSONObject ret = new JSONObject();
		ret.put("data", basicSessionArray);
		return ret.toString();
	}
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/basicsession/deleteSession", produces = "application/json;charset=UTF-8")
	public String deleteSession(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/basicsession/deleteSession] in");
		logger.info("[api/basicsession/deleteSession] body:" + body);
		JSONObject bodyJson = null;
		String id ="";
		try {
			bodyJson = JSONObject.fromObject(body);
			id = bodyJson.getString("id");
			basicSessionDao.deleteOneSession(id);
		}
		catch (Exception e) {
			// TODO: handle exception
			
			logger.error("[api/basicsession/deleteSession] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}
	
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/basicsession/createSession", produces = "application/json;charset=UTF-8")
	public String createSession(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/basicsession/createSession] in");
		logger.info("[api/basicsession/createSession] body:" + body);
		JSONObject bodyJson = null;
		String type = "";
		String destination = "";
		String name = "";
		String createdby = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			name = bodyJson.getString("name");
			type = bodyJson.getString("type");
			destination = bodyJson.getString("destination");
			createdby = bodyJson.getString("createdby");
			basicSessionDao.createOneSession(name,type,destination,createdby,IDUtils.createID("SESSION"));
		}
		catch (Exception e) {
			logger.error("[api/basicsession/createSession] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();
		
	}
	@CrossOrigin
	@RequestMapping(value = "/api/mars_alert/basicsession/editSession", produces = "application/json;charset=UTF-8")
	public String editSession(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/basicsession/editSession] in");
		logger.info("[api/basicsession/editSession] body:" + body);
		JSONObject bodyJson = null;
		String id ="";
		String type = "";
		String destination = "";
		String name = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			id = bodyJson.getString("id");
			name = bodyJson.getString("name");
			type = bodyJson.getString("type");
			destination = bodyJson.getString("destination");
			basicSessionDao.updateSession(id,name,type,destination);
		}
		catch (Exception e) {
			// TODO: handle exception
			
			logger.error("[api/basicsession/editSession] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}
	

}
