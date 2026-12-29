package com.mars.tools;

import java.net.MalformedURLException;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import javax.activation.DataHandler;
import javax.mail.Authenticator;
import javax.mail.Message;
import javax.mail.MessagingException;
import javax.mail.PasswordAuthentication;
import javax.mail.Session;
import javax.mail.Transport;
import javax.mail.internet.AddressException;
import javax.mail.internet.InternetAddress;
import javax.mail.internet.MimeBodyPart;
import javax.mail.internet.MimeMessage;
import javax.mail.internet.MimeMessage.RecipientType;
import javax.mail.internet.MimeMultipart;

import com.mars.util.IDUtils;
import com.mars.util.MarsUtil;

public class SendmailTool {

	public static void main(String[] args) throws AddressException, MessagingException, MalformedURLException {
		List<String> urls = new ArrayList<String>();
//		urls.add("http://pa034bcb0.bkt.clouddn.com/QQ20200423-205804.png");
//		urls.add("http://pa034bcb0.bkt.clouddn.com/QQ20200423-205804.png");
//		urls.add("http://pa034bcb0.bkt.clouddn.com/QQ20200423-205804.png");
//		urls.add("http://pa034bcb0.bkt.clouddn.com/QQ20200423-205804.png");
		sendEmail("gebo@qiniu.com", "1111", "<h1>111111</h1>", urls);
		// sendPicEmail();
	}

	public static void sendEmail(String emailTo, String title, String emailMsg, List<String> imgUrls)
			throws AddressException, MessagingException, MalformedURLException {
		// 1.创建一个程序与邮件服务器会话对象 Session

		Properties props = new Properties();
		// 设置发送的协议
		props.setProperty("mail.transport.protocol", "SMTP");

		// 设置发送邮件的服务器
		props.setProperty("mail.host", MarsUtil.getPropertiesValue("params.SendmailTool.myEmailSMTPHost"));
		props.setProperty("mail.smtp.auth", "true");// 指定验证为true
		props.setProperty("mail.smtp.port", "587");
		// 创建验证器
		Authenticator auth = new Authenticator() {
			public PasswordAuthentication getPasswordAuthentication() {
				// 设置发送人的帐号和密码

				return new PasswordAuthentication(MarsUtil.getPropertiesValue("params.SendmailTool.myEmailAccount"),
						MarsUtil.getPropertiesValue("params.SendmailTool.myEmailPassword"));

			}
		};

		Session session = Session.getInstance(props, auth);

		// 2.创建一个Message，它相当于是邮件内容
		Message message = new MimeMessage(session);

		// 设置发送者
		message.setFrom(new InternetAddress(MarsUtil.getPropertiesValue("params.SendmailTool.myEmailAccount")));

		// 设置发送方式与接收者
		message.setRecipient(RecipientType.TO, new InternetAddress(emailTo));

		// 设置邮件主题
		message.setSubject(title);

		if (imgUrls.size() > 0) {
			// 正文
			String textForPic = "";

			// 描述数据关系
			MimeMultipart mm = new MimeMultipart();
			for (String imgUrl : imgUrls) {
				MimeBodyPart img = new MimeBodyPart();
				DataHandler dh = new DataHandler(new URL(imgUrl));// 图片路径
				img.setDataHandler(dh);
				String picUniqID = IDUtils.createID("IMG");
				textForPic = textForPic + "<img src='cid:" + picUniqID + "'>";
				img.setContentID(picUniqID);
				mm.addBodyPart(img);
			}
			mm.setSubType("related");
			MimeBodyPart text = new MimeBodyPart();
			text.setContent(textForPic + "<br/>" + emailMsg, "text/html;charset=utf-8"); // 注意编码问题
			mm.addBodyPart(text);
			message.setContent(mm);
		} else {
			message.setContent(emailMsg, "text/html;charset=utf-8");
		}
		// 3.创建 Transport用于将邮件发送
		Transport.send(message);

	}

}
