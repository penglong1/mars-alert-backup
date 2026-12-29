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

import com.mars.alert.dao.UserDao;
import com.mars.alert.entity.User;
import com.mars.util.IDUtils;

import net.sf.json.JSONArray;
import net.sf.json.JSONObject;

@RestController
public class UserController {
	protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

	@Autowired
	private UserDao userDao;

	/**
	 * @param cmd
	 * @param body
	 * @param request
	 * @param response
	 * @return
	 */
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/user/getTableData", produces = "application/json;charset=UTF-8")
	public String loadUsers(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/user/getTableData] in");
		logger.info("[api/user/getTableData] body:" + body);
		JSONObject bodyJson = null;
		List<User> users = new ArrayList<User>();
		int usersCount = 0;
		int page = 0;
		String userKey="";
		String username="";
		String starttime = "1970-03-26 09:52:01";
		String endtime = "3030-03-26 09:52:01";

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
				logger.error("[api/user/getTableData] page number err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get query value
			// get query value
			String filterType = bodyJson.getString("filterType");
			String filterValue = bodyJson.getString("filterValue");
			if ("userKey".equalsIgnoreCase(filterType)) {
				userKey = filterValue;
			} else if ("username".equalsIgnoreCase(filterType)) {
				username = filterValue;
			} else if ("createdate".equalsIgnoreCase(filterType)) {
				String createdate[] = filterValue.split(",");
				starttime = createdate[0];
				endtime = createdate[1];
			} 

			users = userDao.getUsers((page - 1) * 15,userKey,username, starttime,endtime);
			usersCount = userDao.getUsersCount(userKey,username, starttime,endtime);
		} catch (Exception e) {
			logger.error("[api/user/getTableData] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		JSONArray usersArray = JSONArray.fromObject(users);

		JSONObject ret = new JSONObject();
		ret.put("data", usersArray);
		ret.put("total", usersCount);
		return ret.toString();
	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/user/getUserByUsername", produces = "application/json;charset=UTF-8")
	public String loadUserByUsername(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/user/getUserByUsername] in");
		logger.info("[api/user/getUserByUsername] body:" + body);
		JSONObject bodyJson = null;
		String username = "";
		User user = null;
		try {
			bodyJson = JSONObject.fromObject(body);
			username = bodyJson.getString("username");
			if (bodyJson == null) {
				logger.error("[api/alert/getUserByUsername] err");
				return JSONObject.fromObject("{msg:'err'}").toString();
			}
			// get page
			user = userDao.getUserByUsername(username);

		} catch (Exception e) {
			logger.error("[api/user/getUserByUsername] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}
		// 防止转json的时候出现死循环

		JSONObject userObj = JSONObject.fromObject("{roles:'" + user.getRolesStr() + "'}");

		JSONObject ret = new JSONObject();
		ret.put("data", userObj);
		return ret.toString();
	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/user/createuser", produces = "application/json;charset=UTF-8")
	public String createuser(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/user/createuser] in");
		logger.info("[api/user/createuser] body:" + body);

		JSONObject bodyJson = null;
		String username = "";
		User user = new User();
		SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
		try {
			bodyJson = JSONObject.fromObject(body);
			username = bodyJson.getString("username");
			user = userDao.getUserByUsername(username);
			if (user.getId() != null) {
				return JSONObject.fromObject("{msg:'existed'}").toString();
			}
			JSONArray roles = bodyJson.getJSONArray("roles");
			User saveUser = new User();
			saveUser.setUsername(username);
			saveUser.setCreatedate(sdf.format(new Date()));
			saveUser.setId(IDUtils.createID("USER"));
			userDao.createOneUser(saveUser.getId(), saveUser.getUsername(), roles);

		} catch (Exception e) {
			logger.error("[api/user/createuser] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/user/updateuser", produces = "application/json;charset=UTF-8")
	public String updateuser(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/user/updateuser] in");
		logger.info("[api/user/updateuser] body:" + body);
		JSONObject bodyJson = null;
		String username = "";
		String userid = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			username = bodyJson.getString("username");
			userid = bodyJson.getString("id");
			JSONArray roles = bodyJson.getJSONArray("roles");

			userDao.updateUser(username, userid, roles);

		} catch (Exception e) {
			logger.error("[api/user/updateuser] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}

	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/user/deleteUser", produces = "application/json;charset=UTF-8")
	public String deleteuser(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/user/deleteUser] in");
		logger.info("[api/user/deleteUser] body:" + body);
		JSONObject bodyJson = null;
		String userid = "";
		try {
			bodyJson = JSONObject.fromObject(body);
			userid = bodyJson.getString("id");
			userDao.deleteUser(userid);

		} catch (Exception e) {
			logger.error("[api/user/deleteUser] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}

		return JSONObject.fromObject("{msg:'success'}").toString();

	}
	
	@CrossOrigin
	@RequestMapping(value = "api/mars_alert/user/getEmps", produces = "application/json;charset=UTF-8")
	public String getEmps(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
			HttpServletResponse response) {
		logger.info("[api/user/getEmps] in");
		logger.info("[api/user/getEmps] body:" + body);
		JSONObject bodyJson = null;
		String userid = "";
		
		List<String> emps = new ArrayList<String>();
		try {
			bodyJson = JSONObject.fromObject(body);
			userid = bodyJson.getString("name");
			emps = userDao.getEmpsByName(userid);
			

		} catch (Exception e) {
			logger.error("[api/user/getEmps] err");
			e.printStackTrace();
			return JSONObject.fromObject("{msg:'err'}").toString();
		}
		JSONObject ret = new JSONObject();
		ret.put("data", JSONArray.fromObject(emps));
		return ret.toString();

	}

}
