package com.mars.tools;

import java.util.HashMap;
import java.util.Map;

import com.mars.util.MarsUtil;
import com.qiniu.common.QiniuException;
import com.qiniu.http.Response;
import com.qiniu.sms.SmsManager;
import com.qiniu.util.Auth;

public class SendMessageTool {

	public static void main(String[] args) throws QiniuException {
		sendMessage("hello", "15558ccccccs070375");
	}

	public static String sendMessage(String message, String phone) throws QiniuException {
		Auth auth = Auth.create(MarsUtil.getPropertiesValue("params.SendMessageTool.ak"),
				MarsUtil.getPropertiesValue("params.SendMessageTool.sk"));

		SmsManager smsManager = new SmsManager(auth);
		Map<String, String> map = new HashMap<String, String>();
		map.put("code", message);
		Response r = smsManager.sendMessage(MarsUtil.getPropertiesValue("params.SendMessageTool.templateid"),
				new String[] { phone }, map);
		return r.bodyString();
	}
}
