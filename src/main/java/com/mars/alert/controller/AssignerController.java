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

import com.mars.alert.dao.AlertDao;
import com.mars.alert.entity.Assigner;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@RestController
public class AssignerController {
	protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

	
	@Autowired
	private AlertDao alertDao;
	

	
	
	
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/assigner/getassignersbyname", produces = "application/json;charset=UTF-8")
	public String getAssignersByName(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/assigner/getassignersbyname] in");
		logger.info("[api/assigner/getassignersbyname] body:" + body);
		JSONObject bodyJson = null;
		String name ="";
		List<Assigner> assigners = new ArrayList<Assigner>();
		
		try {
			bodyJson = JSONObject.fromObject(body);
			name = bodyJson.getString("name");
			assigners = alertDao.getAssignersByName(name);
		}
		catch (Exception e) {
			logger.error("[api/assigner/getassignersbyname] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		JSONArray groupsArray = JSONArray.fromObject(assigners);

		JSONObject ret = new JSONObject();
		ret.put("data", groupsArray);
		return ret.toString();

	}

}
