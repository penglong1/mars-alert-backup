package com.mars.tools.qqrobot;

import com.forte.qqrobot.anno.Listen;
import com.forte.qqrobot.anno.depend.Beans;
import com.forte.qqrobot.beans.messages.msgget.GroupMsg;
import com.forte.qqrobot.beans.messages.msgget.PrivateMsg;
import com.forte.qqrobot.beans.messages.types.MsgGetTypes;
import com.forte.qqrobot.sender.MsgSender;

@Beans
public class Mylistener {
	 @Listen(MsgGetTypes.privateMsg)
	    public void testListen1(PrivateMsg msg, MsgSender sender) {
//		   System.out.println("私聊消息: " +msg.getQQ() + "----------" + msg.getMsg());
	        // 以下三种方法均可
//	        sender.SENDER.sendPrivateMsg("2837415033", "私聊消息: " +msg.getQQ() + "\n\r" + msg.getMsg());
//	        sender.SENDER.sendPrivateMsg(msg.getQQ(), msg.getMsg());
//	        sender.SENDER.sendPrivateMsg(msg.getQQCode(), msg.getMsg());
	    }
	 
	 
	 
	 @Listen(MsgGetTypes.groupMsg)
	    public void testListen1(GroupMsg msg, MsgSender sender) {
	        System.out.println("群聊消息: " +msg.getGroup() + "----------" + msg.getMsg());
//	        sender.SENDER.sendPrivateMsg("2837415033", "群聊消息: " +msg.getGroup() + "\n\r" + msg.getMsg());
	        // 以下三种方法均可
	        //sender.SENDER.sendGroupMsg(msg.getGroup(), msg.getMsg());
//	        sender.SENDER.sendPrivateMsg(msg.getQQ(), msg.getMsg());
//	        sender.SENDER.sendPrivateMsg(msg.getQQCode(), msg.getMsg());
	    }
}
