package com.mars.util;

import com.mars.test.Test;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class MarsUtil {

	private static final Logger logger = LoggerFactory.getLogger(MarsUtil.class);

	public static void main(String[] args) {
		//System.out.println(removeImg("<p><img src=\"http://q9e96lkde.bkt.clouddn.com/FkN1w3k5b5smVK0Yqyn7Wh0_GxVr\"></p><p><img src=\"http://q9e96lkde.bkt.clouddn.com/FgQEbZW0AWBjVjRPS36vlFQs7mwR\"></p><p><br></p><p>1234&amp;nbsp;&amp;nbsp;&amp;nbsp;&amp;nbsp;&amp;nbsp;&amp;nbsp;&amp;nbsp;&amp;nbsp;5678</p><p><img src=\"http://q9e96lkde.bkt.clouddn.com/FhVvlBDd5NRSp1bnE0hwHkcOhQix\"></p>"));

//		JSONObject aaa = JSONObject.fromObject("{aaa:true}");
//		System.out.println(aaa);
	}

	public static List<String> getImgSrc(String strs) {
		List<String> al = new ArrayList<String>();
		Pattern p = Pattern.compile("<img\\s+src\\s*=\\s*(\"|\')?(.*?)[\"|\'|>]", Pattern.CASE_INSENSITIVE);
		Matcher m = p.matcher(strs);
		while (m.find()) {
			String link = m.group(2).trim();
			al.add(link);
		}
		return al;
	}

	public static String formatHtml(String strs) {
		strs = strs.replace("<ol>", "").replace("</ol>", "").replace("<li>", "").replace("</li>", "<br>").replaceAll("<p><img([\\s\\S]*?)></p>", "").replaceAll("&amp;", "").replaceAll("&nbsp;", "").replaceAll("nbsp;", "").replaceAll("amp;", "");
		logger.info("[formatHtml]" + strs);
		return strs;
	}

	public static JSONObject getBodyKeyValue(String body) throws Exception {
		if (body == null) {
			return null;
		}
		String finalStr = "";
		String[] body1 = body.split("&");
		for (String e : body1) {
			String[] body2 = e.split("=");
			if (body2.length == 1) {
				finalStr = finalStr + "'" + body2[0] + "'" + ":" + "'',";
			} else {
				finalStr = finalStr + "'" + body2[0] + "'" + ":" + "'" + body2[1] + "',";
			}

		}

		JSONObject json = JSONObject.fromObject("{" + finalStr + "}");
		return json;

	}

	public static String getTimeStr2() {
		Date date = new Date();
		SimpleDateFormat sf = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
		String timeStr2 = sf.format(date);
		return timeStr2;
	}

	// 获取配置文件的值
	public static String getPropertiesValue(String key) {
		Properties properties = new Properties();
		InputStream input = null;

		try {
			input = getPropertiesInputStream();
			if (input != null) {
				properties.load(new InputStreamReader(input, "UTF-8"));
			}
			return properties.getProperty(key);
		} catch (IOException e) {
			e.printStackTrace();
		} finally {
			if (input != null) {
				try {
					input.close();
				} catch (IOException e) {
					e.printStackTrace();
				}
			}
		}

		return "";
	}

	private static InputStream getPropertiesInputStream() throws IOException {
		if (System.getenv("mars_alert_env") != null) {
			return Test.class.getClassLoader().getResourceAsStream("env.properties");
		} else {
			return new FileInputStream("/home/qboxserver/mars-alert/_package/env.properties");
		}
	}

	// 工具方法：将 List<String> 转换为 JSON 字符串
	public static String listToJson(List<String> list) {
		JSONArray jsonArray = new JSONArray();
		for (String item : list) {
			jsonArray.add(item);
		}
		return jsonArray.toString();
	}

	// 工具方法：将 JSON 字符串转换为 List<String>
	public static List<String> jsonToList(String jsonString) {
		if("".equalsIgnoreCase(jsonString)) return new ArrayList<String>();
		JSONArray jsonArray =JSONArray.fromObject(jsonString);
		List<String> list = new ArrayList<String>();
		for (int i = 0; i < jsonArray.size(); i++) {
			list.add(jsonArray.getString(i));
		}
		return list;
	}

}
