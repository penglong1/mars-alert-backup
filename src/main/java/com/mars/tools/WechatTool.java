package com.mars.tools;

import com.mars.util.MarsUtil;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.ClientProtocolException;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.DefaultHttpClient;
import org.apache.http.util.EntityUtils;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

public class WechatTool {

    public static void main(String[] args) throws ClientProtocolException, IOException {
         //sendWechatMessageToPerson("111<br>111","gebo");
        // sendWechatMessageToGroup("test for
        // group","https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=dc329542-1d8a-4011-be45-90eb2acffa2a");

//		JSONArray users = 		getAllEmployeesByDepartment("1");
//		for (Object obj : users) {
//			JSONObject user = (JSONObject) obj;
//			System.out.println(user.toString());
//		}
        // sendWechatPictureToPerson(aaa,"gebo");
        //getUserInfoByUser("gebo");
        //sendWechatPictureToGroupByBase64("https://cdn.poger.xyz/2.png","https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=3e1707fc-cc7e-4ba2-b314-f190c2da836c");
        //新工单
        //sendMarkDownToPerson("**<font color=\"warning\">来新单啦！</font>** \n >类型：需求 \n > 工单号：[TICKET-e44c98b-41b3-4e](http://work.weixin.qq.com/api/doc) \n > uid：1317097424 \n > 描述：文件缓存刷新了，但是请求链接还是老的文件是什么情况 \n > 创建时间：2022-12-07 11:40:53 \n > 跟进人：葛波","gebo");
        //历史未完成工单
        //sendMarkDownToPerson("**<font color=\"warning\">2022-12-07历史未完成工单</font>** \n  > 工单号：[TICKET-e44c98b-41b3-4e](http://work.weixin.qq.com/api/doc)  创建时间：2022-12-07 11:40:53 群名：人人视频&七牛云 描述：文件缓存刷新了 ","gebo");
        //交接工单
        //sendMarkDownToPerson("**<font color=\"warning\">2022-12-07交接工单</font>** \n  > **工单号：**[TICKET-e44c98b-41b3-4e](http://work.weixin.qq.com/api/doc)  **创建时间：**2022-12-07 11:40:53 **群名：**人人视频&七牛云 **描述：**文件缓存刷新了 ","gebo");
        //sendBtnInteraction("gebo");
        //System.out.println(getWechatToken());
        //String[] userids = {"gebo","zhangwei04","tsbot"};
        //createGroup(userids,"test","gebo");
        //sendMarkDownAfterCreateGroup("wrnElIDAAA79il53LmAR5ZDLv-v-RNYA","1111<@zhangwei04>");
        String message = "**<font color='warning'>测试！！</font>** \n";
        message += " > **uid：**" + 1 + "\n";
        message += " > **群名：**" + 1 + "\n";
        message += " > **主负责人**" + 1 + "\n";
        message += " > **备负责人**" + 1 + "\n";
        message += " > **超时时间**" + 1 + "分\n";
        message += "<@gebo>";
       // sendMarkDownToPerson(message,"gebo");
        sendMarkdownMessageToGroup(message,"https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=c0199e0b-8e3b-4981-9611-2a9b2a0bbe6b");
        //sendWechatMessageToGroup("hello","https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=aca72a3a-f47a-448a-8c27-6f3592a80221");
    }
    public static void  sendMarkDownAfterCreateGroup(String chatid,String markDown)  throws ClientProtocolException, IOException{
        HttpClient httpClient = new DefaultHttpClient();
        String url = "https://qyapi.weixin.qq.com/cgi-bin/appchat/send?access_token=" + getWechatToken();
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        JSONObject sendMessage = new JSONObject();
        sendMessage.put("content", markDown);
        jsonParam.put("chatid", chatid);
        jsonParam.put("msgtype", "markdown");
        jsonParam.put("markdown", sendMessage);
        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
    }

    public static void  sendPicAfterCreateGroup(String chatid,String picurl)  throws Exception{
        HttpClient httpClient = new DefaultHttpClient();
        String url = "https://qyapi.weixin.qq.com/cgi-bin/appchat/send?access_token=" + getWechatToken();
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        JSONObject sendMessage = new JSONObject();
        sendMessage.put("media_id",getMediaIdFromUrl(picurl,"image",false));
        jsonParam.put("chatid", chatid);
        jsonParam.put("msgtype", "image");
        jsonParam.put("image", sendMessage);
        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
    }



    public static String  createGroup(Set<String> userids,String name, String owner)  throws ClientProtocolException, IOException{
        HttpClient httpClient = new DefaultHttpClient();
        String url = "https://qyapi.weixin.qq.com/cgi-bin/appchat/create?access_token=" + getWechatToken();
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        jsonParam.put("name", name);
        jsonParam.put("owner", owner);
        JSONArray useridsArr = new JSONArray();
        for(String userid:userids){
            useridsArr.add(userid);
        }
        jsonParam.put("userlist", useridsArr);
        System.out.println(jsonParam);

        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
        return obj.getString("chatid");
    }

    public static String[] imageChangeBase64(String imagePath,boolean isLocal) {
        ByteArrayOutputStream outPut = new ByteArrayOutputStream();
        byte[] data = new byte[1024];
        try {
            InputStream inStream = null;
            if(isLocal){
                inStream = new FileInputStream(new File(imagePath));
            }else{
                HttpClient httpClient = new DefaultHttpClient();
                HttpGet get = new HttpGet(imagePath);
                HttpResponse response = httpClient.execute(get);
                HttpEntity entity = response.getEntity();

                inStream = entity.getContent();
            }

            int len = -1;
            while ((len = inStream.read(data)) != -1) {
                outPut.write(data, 0, len);
            }
            inStream.close();
        } catch (IOException e) {
            e.printStackTrace();
        }
        // 对字节数组Base64编码

        String md5 = new String(DigestUtils.md5Hex(outPut.toByteArray()));
        String[] params = {md5, Base64.getEncoder().encodeToString(outPut.toByteArray())};
        return params;

    }

    public static String getWechatToken() throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        HttpPost httpPost = new HttpPost(
                "https://qyapi.weixin.qq.com/cgi-bin/gettoken?corpid=" + MarsUtil.getPropertiesValue("params.WechatTool.corpid") + "&corpsecret=" + MarsUtil.getPropertiesValue("params.WechatTool.corpsecret"));
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
        return obj.get("access_token").toString();
    }

    public static void sendWechatPictureToPerson(String mediaId, String userid)
            throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        String url = "https://qyapi.weixin.qq.com/cgi-bin/message/send?access_token=" + getWechatToken();
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        JSONObject sendMessage = new JSONObject();
        sendMessage.put("media_id", mediaId);
        jsonParam.put("touser", userid);
        jsonParam.put("msgtype", "image");
        jsonParam.put("agentid", MarsUtil.getPropertiesValue("params.WechatTool.agentid"));
        jsonParam.put("image", sendMessage);
        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
    }


    public static void sendWechatPictureToGroupByBase64(String pathOrUrl, String webhookUrl,boolean isLocal)
            throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        String[] params = imageChangeBase64(pathOrUrl,isLocal);
        HttpPost httpPost = new HttpPost(webhookUrl);
        JSONObject jsonParam = new JSONObject();
        JSONObject sendMessage = new JSONObject();
        sendMessage.put("base64", params[1]);
        sendMessage.put("md5", params[0]);
        jsonParam.put("msgtype", "image");
        jsonParam.put("image", sendMessage);
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
    }

    public static void sendWechatMessageToPerson(String message, String userid)
            throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        String url = "https://qyapi.weixin.qq.com/cgi-bin/message/send?access_token=" + getWechatToken();
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        JSONObject sendMessage = new JSONObject();
        sendMessage.put("content", message);
        jsonParam.put("touser", userid);
        jsonParam.put("msgtype", "text");
        jsonParam.put("agentid", MarsUtil.getPropertiesValue("params.WechatTool.agentid"));
        jsonParam.put("text", sendMessage);
        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
        // System.out.println(obj.toString());
    }

    public static void sendWechatMessageToGroup(String message, String webhookUrl)
            throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        String url = webhookUrl;
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        JSONObject sendMessage = new JSONObject();
        sendMessage.put("content", message);
        jsonParam.put("msgtype", "text");
        jsonParam.put("text", sendMessage);
        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
    }

    public static void sendMarkdownMessageToGroup(String msg, String webhookUrl)
            throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        String url = webhookUrl;
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        JSONObject message = new JSONObject();
        message.put("content", msg);
        jsonParam.put("msgtype", "markdown");
        jsonParam.put("markdown", message);
        JSONArray arr = new JSONArray();
        arr.add("songfei");
        arr.add("@all");
        jsonParam.put("mentioned_list",arr);
         System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
    }
    public static void sendWechatFileToGroup(String pathOrUrl, String webhookUrl,String webhookkey,boolean isLocal)
            throws Exception {
        HttpClient httpClient = new DefaultHttpClient();
        String media_id = getMediaIdFromUrl(pathOrUrl,"file",isLocal,webhookkey);
        HttpPost httpPost = new HttpPost(webhookUrl);
        JSONObject jsonParam = new JSONObject();
        JSONObject file = new JSONObject();
        jsonParam.put("msgtype", "file");
        file.put("media_id", media_id);
        jsonParam.put("file", file);
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
    }

    public static void sendMarkdownMessageToGroup(String msg,String webhookUrl,String aite)   throws ClientProtocolException, IOException{
        String aiteArr[] = aite.split(",");
        for(String str:aiteArr) {
            msg += "@<" + str + ">";
        }
        sendMarkdownMessageToGroup(msg,webhookUrl);
    }

    public static void sendBtnInteraction(String userid) throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        String url = "https://qyapi.weixin.qq.com/cgi-bin/message/send?access_token=" + getWechatToken();
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        jsonParam.put("touser", userid);
        jsonParam.put("msgtype", "template_card");
        jsonParam.put("agentid", MarsUtil.getPropertiesValue("params.WechatTool.agentid"));



        //构建card
        JSONObject template_card = new JSONObject();
        template_card.put("card_type", "button_interaction");

        template_card.put("sub_title_text", "下载企业微信还能抢红包！");
        template_card.put("enable_id_trans", 0);
        template_card.put("enable_duplicate_check", 0);
        template_card.put("duplicate_check_interval", 1800);

        JSONObject source = new JSONObject();
        source.put("icon_url", "");
        source.put("desc", "来新单了！");
        source.put("desc_color", 1);

        JSONObject action_menu = new JSONObject();
        action_menu.put("desc", "卡片副交互辅助文本说明");
        JSONArray action_list = new JSONArray();
        JSONObject action1 = new JSONObject();
        action1.put("text", "接受推送");
        action1.put("key", "A");
        action_list.add(action1);
        action_menu.put("action_list",action_list);


        JSONObject main_title = new JSONObject();
        main_title.put( "title" , "欢迎使用企业微信");
        main_title.put("desc" , "您的好友正在邀请您加入企业微信");


        JSONObject quote_area = new JSONObject();
        quote_area.put("type",1);
        quote_area.put("url", "https://work.weixin.qq.com");
        quote_area.put("title", "企业微信的引用样式");
        quote_area.put("quote_text", "企业微信真好用呀真好用");

        JSONArray horizontal_content_list = new JSONArray();
        JSONObject content1 = new JSONObject();
        content1.put("keyname", "邀请人");
        content1.put("value", "张三");
        JSONObject content2 = new JSONObject();
        content2.put("type",1);
        content2.put("keyname", "企业微信官网");
        content2.put("value", "点击访问");
        content2.put("url", "https://work.weixin.qq.com");
        horizontal_content_list.add(content1);
        horizontal_content_list.add(content2);


        JSONArray button_list = new JSONArray();
        JSONObject btn1 = new JSONObject();
        btn1.put("text", "按钮1");
        btn1.put("style", 1);
        btn1.put("key", "button_key_1");
        JSONObject btn2 = new JSONObject();
        btn2.put("text", "按钮2");
        btn2.put("style", 2);
        btn2.put("key", "button_key_2");


        jsonParam.put("template_card",template_card);
        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
    }

    public static void sendMarkDownToPerson(String message, String userid)
            throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        String url = "https://qyapi.weixin.qq.com/cgi-bin/message/send?access_token=" + getWechatToken();
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        JSONObject sendMessage = new JSONObject();
        sendMessage.put("content", message);
        jsonParam.put("touser", userid);
        jsonParam.put("msgtype", "markdown");
        jsonParam.put("agentid", MarsUtil.getPropertiesValue("params.WechatTool.agentid"));
        jsonParam.put("markdown", sendMessage);
        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
        // System.out.println(obj.toString());
    }

    public static JSONObject getUserInfoByUser(String user) throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        String url = "https://qyapi.weixin.qq.com/cgi-bin/user/get?access_token=" + getWechatToken() + "&userid="
                + user;
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        JSONObject sendMessage = new JSONObject();
        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
        return obj;
    }

    public static JSONArray getAllEmployeesByDepartment(String department) throws ClientProtocolException, IOException {
        HttpClient httpClient = new DefaultHttpClient();
        String url = "https://qyapi.weixin.qq.com/cgi-bin/user/simplelist?access_token=" + getWechatToken()
                + "&department_id=" + department + "&fetch_child=FETCH_CHILD";
        HttpPost httpPost = new HttpPost(url);
        JSONObject jsonParam = new JSONObject();
        JSONObject sendMessage = new JSONObject();
        // System.out.println(jsonParam.toString());
        StringEntity entity = new StringEntity(jsonParam.toString(), "utf-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        HttpResponse r = httpClient.execute(httpPost);
        JSONObject obj = JSONObject.fromObject(EntityUtils.toString(r.getEntity(), "UTF-8"));
        return obj.getJSONArray("userlist");

    }

    public static void scanAllDept() throws ClientProtocolException, IOException {
        Set<String> dept = new HashSet<String>();
        Set<String> names = new HashSet<String>();
        for (int i = 0; i < 400; i++) {
            JSONArray users = getAllEmployeesByDepartment("" + i);
            for (Object obj : users) {
                JSONObject user = (JSONObject) obj;
                names.add(user.getString("userid"));
                dept.add(user.getString("department"));
            }
        }

        System.out.println(names.size());
        for (String depeStr : dept) {
            System.out.println(depeStr);
        }
    }

    /**
     * 图片上传到微信服务器
     *
     * @param urlPath 图片路径
     * @return JSONObject
     * @throws Exception
     */
    public static String getMediaIdFromUrl(String urlPath, String fileType,boolean isLocal) throws Exception {
        String result = null;
        String url = "httpS://qyapi.weixin.qq.com/cgi-bin/media/upload?access_token=" + getWechatToken() + "&type=" + fileType
                + "";
        String fileName = urlPath.substring(urlPath.lastIndexOf("/") + 1);
        InputStream imageInput = null;
        HttpURLConnection meidaConn = null;
        if(!isLocal){
            // 获取网络图片
            URL mediaUrl = new URL(urlPath);
            meidaConn = (HttpURLConnection) mediaUrl.openConnection();
            meidaConn.setDoOutput(true);
            meidaConn.setRequestMethod("GET");
            imageInput =  meidaConn.getInputStream();
        }else{
            imageInput = new FileInputStream(new File(urlPath));
        }


        /**
         * 第一部分
         */
        URL urlObj = new URL(url);
        HttpURLConnection con = (HttpURLConnection) urlObj.openConnection();
        con.setRequestMethod("POST"); // 以Post方式提交表单，默认get方式
        con.setDoInput(true);
        con.setDoOutput(true);
        con.setUseCaches(false); // post方式不能使用缓存
        // 设置请求头信息
        con.setRequestProperty("Connection", "Keep-Alive");
        con.setRequestProperty("Charset", "UTF-8");
        // 设置边界
        String BOUNDARY = "----------" + System.currentTimeMillis();
        con.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + BOUNDARY);
        // 请求正文信息
        // 第一部分：
        StringBuilder sb = new StringBuilder();
        sb.append("--"); // 必须多两道线
        sb.append(BOUNDARY);
        sb.append("\r\n");
        sb.append("Content-Disposition: form-data;name=\"media\";filename=\"" + fileName + "\"\r\n");
        sb.append("Content-Type:application/octet-stream\r\n\r\n");
        byte[] head = sb.toString().getBytes("utf-8");
        // 获得输出流
        OutputStream out = new DataOutputStream(con.getOutputStream());
        // 输出表头
        out.write(head);
        // 文件正文部分
        // 把文件已流文件的方式 推入到url中
        DataInputStream in = new DataInputStream(imageInput);
        int bytes = 0;
        byte[] bufferOut = new byte[1024];
        while ((bytes = in.read(bufferOut)) != -1) {
            out.write(bufferOut, 0, bytes);
        }
        in.close();
        // 结尾部分
        byte[] foot = ("\r\n--" + BOUNDARY + "--\r\n").getBytes("utf-8");// 定义最后数据分隔线
        out.write(foot);
        out.flush();
        out.close();
        if(!isLocal){
            meidaConn.disconnect();
        }
        StringBuffer buffer = new StringBuffer();
        BufferedReader reader = null;
        try {
            // 定义BufferedReader输入流来读取URL的响应
            reader = new BufferedReader(new InputStreamReader(con.getInputStream()));
            String line = null;
            while ((line = reader.readLine()) != null) {
                buffer.append(line);
            }
            if (result == null) {
                result = buffer.toString();
            }
        } catch (IOException e) {
            e.printStackTrace();
            throw new IOException("数据读取异常");
        } finally {
            if (reader != null) {
                reader.close();
            }
        }
        JSONObject jsonObj = JSONObject.fromObject(result);
        if (jsonObj.containsKey("media_id")) {
            return jsonObj.getString("media_id");
        } else {
            throw new Error(jsonObj.toString());
        }
    }

    /**
     * 核心方法：上传文件到群机器人，获取 media_id（适配群机器人接口）
     * @param urlPath 文件路径：本地文件路径（如D:/test.pdf）或网络文件URL（如https://xxx.com/test.png）
     * @param fileType 群机器人支持的文件类型：file（普通文件）、voice（语音）
     * @param isLocal true=本地文件，false=网络文件
     * @param webhookKey 群机器人webhook中的key（从webhook地址中提取，如 https://xxx?key=XXX 中的 XXX）
     * @return 群机器人返回的 media_id（3天内有效，仅该机器人可使用）
     * @throws Exception 入参错误、网络异常、文件上传失败等
     */
    public static String getMediaIdFromUrl(String urlPath, String fileType, boolean isLocal, String webhookKey) throws Exception {
        // 1. 校验核心参数
        validateParams(urlPath, fileType, webhookKey);

        // 2. 构建群机器人文件上传完整URL（无需access_token，用webhook的key）
        String uploadUrl = String.format(
                "%s?key=%s&type=%s",
                "https://qyapi.weixin.qq.com/cgi-bin/webhook/upload_media", webhookKey, fileType
        );

        // 3. 获取文件输入流（本地/网络文件）
        InputStream fileInput = null;
        HttpURLConnection networkConn = null;
        try {
            if (!isLocal) {
                // 网络文件：下载文件流
                URL networkFileUrl = new URL(urlPath);
                networkConn = (HttpURLConnection) networkFileUrl.openConnection();
                networkConn.setRequestMethod("GET");
                networkConn.setConnectTimeout(5000); // 连接超时5秒
                networkConn.setReadTimeout(10000);  // 读取超时10秒

                // 校验网络文件响应状态
                if (networkConn.getResponseCode() != HttpURLConnection.HTTP_OK) {
                    throw new IOException("网络文件获取失败，响应码：" + networkConn.getResponseCode() + "，URL：" + urlPath);
                }
                fileInput = networkConn.getInputStream();
            } else {
                // 本地文件：校验并读取
                File localFile = new File(urlPath);
                if (!localFile.exists()) {
                    throw new FileNotFoundException("本地文件不存在：" + urlPath);
                }
                if (!localFile.canRead()) {
                    throw new IOException("本地文件不可读：" + urlPath);
                }
                // 校验文件大小（群机器人要求>5字节，file≤20M，voice≤2M）
                validateFileSize(localFile.length(), fileType);
                fileInput = new FileInputStream(localFile);
            }

            // 4. 构建 multipart/form-data 请求，上传文件到群机器人
            String response = uploadFileToRobot(uploadUrl, fileInput, getFileName(urlPath, isLocal));

            // 5. 解析响应，返回 media_id
            JSONObject jsonObj =  JSONObject.fromObject(response);
            if (jsonObj.getInt("errcode") == 0 && jsonObj.has("media_id")) {
                return jsonObj.getString("media_id");
            } else {
                throw new RuntimeException("文件上传失败：errcode=" + jsonObj.getInt("errcode") +
                        ", errmsg=" + jsonObj.getString("errmsg"));
            }

        } finally {
            // 关闭资源，避免泄漏
            if (fileInput != null) {
                try {
                    fileInput.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
            if (networkConn != null) {
                networkConn.disconnect();
            }
        }
    }

    /**
     * 辅助方法：校验入参合法性
     */
    private static void validateParams(String urlPath, String fileType, String webhookKey) throws Exception {
        if (urlPath == null || urlPath.trim().isEmpty()) {
            throw new Exception("文件路径/URL不能为空");
        }
        if (webhookKey == null || webhookKey.trim().isEmpty()) {
            throw new Exception("群机器人webhook的key不能为空（从webhook地址中提取）");
        }
        // 群机器人仅支持 file/voice 两种文件类型
        if (!"file".equals(fileType) && !"voice".equals(fileType)) {
            throw new Exception("文件类型不合法，群机器人仅支持file（普通文件）、voice（语音）");
        }
    }

    /**
     * 辅助方法：校验文件大小（符合群机器人接口限制）
     */
    private static void validateFileSize(long fileSize, String fileType) throws Exception {
        if (fileSize <= 5) {
            throw new Exception("文件大小不合法，需大于5字节");
        }
        // 普通文件≤20M，语音≤2M
        long maxSize = "voice".equals(fileType) ? 2 * 1024 * 1024 : 20 * 1024 * 1024;
        if (fileSize > maxSize) {
            throw new Exception(String.format("文件大小超过限制：%s类型最大支持%dMB，当前文件%.2fMB",
                    fileType, maxSize / 1024 / 1024, (double) fileSize / 1024 / 1024));
        }
    }

    /**
     * 辅助方法：获取文件名（兼容本地/网络文件，适配Windows/Linux路径）
     */
    private static String getFileName(String urlPath, boolean isLocal) {
        if (isLocal) {
            // 本地文件：用File.getName()自动兼容路径分隔符
            return new File(urlPath).getName();
        } else {
            // 网络文件：截取URL中最后一个/后的内容作为文件名
            int lastSlashIndex = urlPath.lastIndexOf("/");
            if (lastSlashIndex != -1 && lastSlashIndex < urlPath.length() - 1) {
                return urlPath.substring(lastSlashIndex + 1);
            }
            // 兜底：无文件名时用默认名
            return "robot_upload_file_" + System.currentTimeMillis();
        }
    }

    /**
     * 核心辅助方法：向群机器人接口上传文件（multipart/form-data格式）
     */
    private static String uploadFileToRobot(String uploadUrl, InputStream fileInput, String fileName) throws Exception {
        HttpURLConnection conn = null;
        OutputStream out = null;
        BufferedReader reader = null;
        try {
            // 构建HTTP连接
            URL url = new URL(uploadUrl);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setDoInput(true);
            conn.setDoOutput(true);
            conn.setUseCaches(false);
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(15000); // 上传超时15秒

            // 设置请求头（multipart/form-data格式，带边界）
            String boundary = "----------" + System.currentTimeMillis();
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            conn.setRequestProperty("Connection", "Keep-Alive");
            conn.setRequestProperty("Charset", StandardCharsets.UTF_8.name());

            // 构建请求体（符合群机器人接口要求：文件标识名为"media"）
            out = new DataOutputStream(conn.getOutputStream());

            // 1. 写入请求头（包含文件名、文件类型）
            StringBuilder headerSb = new StringBuilder();
            headerSb.append("--").append(boundary).append("\r\n");
            headerSb.append("Content-Disposition: form-data; name=\"media\"; filename=\"").append(fileName).append("\"\r\n");
            headerSb.append("Content-Type: application/octet-stream\r\n\r\n");
            out.write(headerSb.toString().getBytes(StandardCharsets.UTF_8));

            // 2. 写入文件内容
            byte[] buffer = new byte[1024 * 4]; // 4KB缓冲区
            int bytesRead;
            while ((bytesRead = fileInput.read(buffer)) != -1) {
                out.write(buffer, 0, bytesRead);
            }

            // 3. 写入请求尾（结束边界）
            byte[] footer = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
            out.write(footer);
            out.flush();

            // 校验响应状态码
            int responseCode = conn.getResponseCode();
            if (responseCode != HttpURLConnection.HTTP_OK) {

                throw new IOException("上传请求失败，响应码：" + responseCode );
            }

            // 读取成功响应
            reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            StringBuffer responseSb = new StringBuffer();
            String line;
            while ((line = reader.readLine()) != null) {
                responseSb.append(line);
            }
            return responseSb.toString();

        } finally {
            // 关闭资源
            if (out != null) {
                try {
                    out.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

}
