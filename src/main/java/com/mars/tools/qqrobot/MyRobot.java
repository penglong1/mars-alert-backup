package com.mars.tools.qqrobot;

import com.forte.component.forcoolqhttpapi.CoolQHttpApp;
import com.forte.component.forcoolqhttpapi.CoolQHttpConfiguration;
import com.forte.qqrobot.sender.MsgSender;
import com.forte.qqrobot.utils.CQCodeUtil;
import com.mars.util.MarsUtil;

public class MyRobot implements CoolQHttpApp{

	public static MsgSender msgSender;
	public void before(CoolQHttpConfiguration configuration) {
		configuration.setJavaPort(Integer.parseInt(MarsUtil.getPropertiesValue("params.MyRobot.localPort")));
		configuration.setIp(MarsUtil.getPropertiesValue("params.MyRobot.serverAddress"));
		configuration.setServerPort(Integer.parseInt(MarsUtil.getPropertiesValue("params.MyRobot.serverPort")));
		// 默认为一个斜杠"/"
		configuration.setServerPath(MarsUtil.getPropertiesValue("params.MyRobot.serverPath"));
	}

	public void after(CQCodeUtil cqCodeUtil, MsgSender sender) {
		msgSender = sender;
	}

	
	
	
	

	
}
