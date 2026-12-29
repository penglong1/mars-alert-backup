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

import com.mars.alert.dao.TemplateDao;
import com.mars.alert.entity.Signature;
import com.mars.alert.entity.Template;
import com.mars.util.IDUtils;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@RestController
public class TemplateController {
	protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

	@Autowired
	private TemplateDao templateDao;


	/**
	 * @param cmd
	 * @param body
	 * @param request
	 * @param response
	 * @return
	 */
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/template/getTableData", produces = "application/json;charset=UTF-8")
	public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
 		logger.info("[api/template/getTableData] in");
		logger.info("[api/template/getTableData] body:" + body);
		JSONObject bodyJson = null;
		List<Template> templates = new ArrayList<Template>();
		int page = 1;
		String templatekey = "";
		String content = "";
		String name = "";
		String starttime = "1970-03-26 09:52:01";
		String endtime = "3030-03-26 09:52:01";
		int templateCount = 0;
		String createdby="";
		String signature ="";

		try {
			bodyJson = JSONObject.fromObject(body);
			if (bodyJson == null) {
				logger.error("[api/template/getTableData] err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get page
			page = bodyJson.getInt("page");
			// vefiry page
			if (page <= 0) {
				logger.error("[api/template/getTableData] page number err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get query value
			String filterType = bodyJson.getString("filterType");
			String filterValue = bodyJson.getString("filterValue");
			if ("templatekey".equalsIgnoreCase(filterType)) {
				templatekey = filterValue;
			} else if ("content".equalsIgnoreCase(filterType)) {
				content = filterValue;
			} else if ("createdate".equalsIgnoreCase(filterType)) {
				String createdate[] = filterValue.split(",");
				starttime = createdate[0];
				endtime = createdate[1];
			}else if("createdby".equalsIgnoreCase(filterType)){
				createdby = filterValue;
			}else if("signature".equalsIgnoreCase(filterType)){
				signature = filterValue;
			}else if("name".equalsIgnoreCase(filterType)){
				name = filterValue;
			}
			templates = templateDao.getTemplates((page - 1) * 15, templatekey, content, starttime, endtime, createdby,signature,name);
			templateCount = templateDao.getTemplatesCount(templatekey, content, starttime, endtime, createdby,signature,name);
		
		} catch (Exception e) {
			logger.error("[api/template/getTableData] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}
		
		JSONArray templatesArray = JSONArray.fromObject(templates);
		
		JSONObject ret = new JSONObject();
		ret.put("data", templatesArray);
		ret.put("total", templateCount);
		return ret.toString();
	}
	
	
	
	
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/template/createtemplate", produces = "application/json;charset=UTF-8")
	public String createtemplate(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/template/createtemplate] in");
		logger.info("[api/template/createtemplate] body:" + body);
		JSONObject bodyJson = null;
		String content ="";
		String createdby ="";
		String signatureid ="";
		String name = "";
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
		try {
			bodyJson = JSONObject.fromObject(body);
			content = bodyJson.getString("content");
			createdby = bodyJson.getString("createdby");
			name = bodyJson.getString("name");
			signatureid = bodyJson.getJSONObject("signature").getString("id");
			JSONArray assigners = bodyJson.getJSONArray("assigners");
			Signature signature = new Signature();
			signature.setId(signatureid);
			Template template = new Template();
			template.setSignature(signature);
			template.setContent(content);
			template.setName(name);
			template.setCreatedby(createdby);
			template.setActivefl("Y");
			template.setCreatedate(sdf.format(new Date()));
			template.setId(IDUtils.createID("TEMPLATE"));
			templateDao.createOneTemplate(template.getContent(), template.getSignature().getId(), template.getCreatedby(), template.getId(),template.getName(),assigners);
		}
		catch (Exception e) {
			logger.error("[api/template/createtemplate] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}
	
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/template/updatetemplate", produces = "application/json;charset=UTF-8")
	public String updateGroup(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/template/updatetemplate] in");
		logger.info("[api/template/updatetemplate] body:" + body);
		JSONObject bodyJson = null;
		String content ="";
		String signatureid ="";
		String name = "";
		String id = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			content = bodyJson.getString("content");
			name = bodyJson.getString("name");
			id = bodyJson.getString("id");
			signatureid = bodyJson.getJSONObject("signature").getString("id");
			JSONArray assigners = bodyJson.getJSONArray("assigners");
			templateDao.updateTemplate(id, content, signatureid, name,assigners);
			
		}
		catch (Exception e) {
			logger.error("[api/template/updatetemplate] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}
	
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/template/deleteonetemplate", produces = "application/json;charset=UTF-8")
	public String deleteTemplate(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/template/deleteonetemplate] in");
		logger.info("[api/template/deleteonetemplate] body:" + body);
		JSONObject bodyJson = null;
		String id = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			id = bodyJson.getString("id");
			templateDao.deleteOneTemplate(id);
		} catch (Exception e) {
			// TODO: handle exception

			logger.error("[api/template/deleteonetemplate] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

		
	}
	
	
}
