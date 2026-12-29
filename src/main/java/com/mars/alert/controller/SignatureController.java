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

import com.mars.alert.dao.SignatureDao;
import com.mars.alert.entity.Signature;
import com.mars.util.IDUtils;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@RestController
public class SignatureController {
	protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

	@Autowired
	private SignatureDao signatureDao;

	/**
	 * @param cmd
	 * @param body
	 * @param request
	 * @param response
	 * @return
	 */
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/signature/getTableData", produces = "application/json;charset=UTF-8")
	public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/signature/getTableData] in");
		logger.info("[api/signature/getTableData] body:" + body);
		JSONObject bodyJson = null;
		List<Signature> signatures = new ArrayList<Signature>();
		int page = 1;
		String signaturekey = "";
		String content = "";
		String starttime = "1970-03-26 09:52:01";
		String endtime = "3030-03-26 09:52:01";
		String createdby = "";
		int signatureCount = 0;

		try {
			bodyJson = JSONObject.fromObject(body);
			if (bodyJson == null) {
				logger.error("[api/signature/getTableData] err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get page
			page = bodyJson.getInt("page");
			// vefiry page
			if (page <= 0) {
				logger.error("[api/signature/getTableData] page number err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get query value
			String filterType = bodyJson.getString("filterType");
			String filterValue = bodyJson.getString("filterValue");
			if ("signaturekey".equalsIgnoreCase(filterType)) {
				signaturekey = filterValue;
			} else if ("type".equalsIgnoreCase(filterType)) {
				content = filterValue;
			} else if ("createdate".equalsIgnoreCase(filterType)) {
				String createdate[] = filterValue.split(",");
				starttime = createdate[0];
				endtime = createdate[1];
			} else if ("createdby".equalsIgnoreCase(filterType)) {
				createdby = filterValue;
			} else if ("content".equalsIgnoreCase(filterType)) {
				content = filterValue;
			}

			signatures = signatureDao.getSignatures((page - 1) * 15, signaturekey, content, starttime, endtime, createdby);
			signatureCount = signatureDao.getSignaturesCount(signaturekey, content, starttime, endtime, createdby);
		} catch (Exception e) {
			logger.error("[api/signature/getTableData] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		JSONArray basicSessionArray = JSONArray.fromObject(signatures);
		JSONObject ret = new JSONObject();
		ret.put("data", basicSessionArray);
		ret.put("total", signatureCount);
		return ret.toString();
	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/signature/getsignaturebyid", produces = "application/json;charset=UTF-8")
	public String getSignatureByID(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/signature/getsignaturebyid] in");
		logger.info("[api/signature/getsignaturebyid] body:" + body);
		JSONObject bodyJson = null;
		String id = "";
		Signature signature = new Signature();
		List<Signature> signatures = new ArrayList<Signature>();
		try {
			bodyJson = JSONObject.fromObject(body);
			if (bodyJson == null) {
				logger.error("[api/signature/getsignaturebyid] err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			id = bodyJson.getString("id");

			signature = signatureDao.getSignatureByID(id);
			signatures.add(signature);
		} catch (Exception e) {
			logger.error("[api/signature/getsignaturebyid] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		JSONArray signaturesArray = JSONArray.fromObject(signatures);
		JSONObject ret = new JSONObject();
		ret.put("data", signaturesArray);
		return ret.toString();
	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/signature/deleteSignature", produces = "application/json;charset=UTF-8")
	public String deleteSession(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/signature/deleteSignature] in");
		logger.info("[api/signature/deleteSignature] body:" + body);
		JSONObject bodyJson = null;
		String id = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			id = bodyJson.getString("id");
			signatureDao.deleteOneSignature(id);
		} catch (Exception e) {
			// TODO: handle exception

			logger.error("[api/signature/deleteSignature] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/signature/createSignature", produces = "application/json;charset=UTF-8")
	public String createSession(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/signature/createSignature] in");
		logger.info("[api/signature/createSignature] body:" + body);
		JSONObject bodyJson = null;
		String content = "";
		String createdby = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			content = bodyJson.getString("content");
			createdby = bodyJson.getString("createdby");
			signatureDao.createOneSignature(content, createdby, IDUtils.createID("SIGNATURE"));
		} catch (Exception e) {
			logger.error("[api/signature/createSignature] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();
	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/signature/editSignature", produces = "application/json;charset=UTF-8")
	public String editSession(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/signature/editSignature] in");
		logger.info("[api/signature/editSignature] body:" + body);
		JSONObject bodyJson = null;
		String id = "";
		String content = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			id = bodyJson.getString("id");
			content = bodyJson.getString("content");
			signatureDao.updateSignatrue(id, content);
		} catch (Exception e) {
			// TODO: handle exception

			logger.error("[api/signature/editSignature] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}

}
