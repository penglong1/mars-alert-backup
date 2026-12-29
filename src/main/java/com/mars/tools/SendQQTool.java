package com.mars.tools;

import com.mars.tools.qqrobot.MyRobot;

public class SendQQTool {

	public static void sendGroupMessage(String message, String groupcode) {
		MyRobot.msgSender.SENDER.sendGroupMsg(groupcode, message);
	}
	
	
	
}
