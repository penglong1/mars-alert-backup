package com.mars.domaintest.controller;

import com.mars.alert.dao.UserDao;
import com.mars.complain.entity.Complain;
import com.mars.domaintest.dao.DomainTestDao;
import com.mars.domaintest.entity.DomainTest;
import com.mars.tools.WechatTool;
import com.mars.util.ConstValues;
import com.mars.util.IDUtils;
import com.mars.util.MarsUtil;
import com.qiniu.cdn.CdnManager;
import com.qiniu.cdn.CdnResult;
import com.qiniu.common.QiniuException;
import com.qiniu.util.Auth;
import com.qiniu.util.Md5;
import jdk.nashorn.internal.parser.JSONParser;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.apache.http.Header;
import org.apache.http.HttpConnection;
import org.apache.http.HttpEntity;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.protocol.HttpClientContext;
import org.apache.http.conn.DnsResolver;
import org.apache.http.conn.ManagedHttpClientConnection;
import org.apache.http.conn.routing.HttpRoute;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.impl.conn.SystemDefaultDnsResolver;
import org.apache.http.util.EntityUtils;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.InputStream;
import java.net.*;
import java.text.DecimalFormat;
import java.util.*;

@RestController
public class DomainTestController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    public static String publicPath = "https://ts.qiniu.io";
    //public static String publicPath = "https://mars-local.qiniu.io:9080";

    public ConstValues constValues = new ConstValues();

    @Autowired
    private DomainTestDao domainTestDao;

    private static final DecimalFormat df = new DecimalFormat("#.##");

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/domaintest/saveDomainTest", produces = "application/json;charset=UTF-8")
    public String save(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {

        logger.info("[api/mars_alert/domaintest/saveDomainTest] in");
        logger.info("[api/mars_alert/domaintest/saveDomainTest] body:" + body);
        JSONObject obj = JSONObject.fromObject(body);

        String url = "";
        String createdBy = "";
        String name = "";
        try{
            createdBy = obj.getString("createdby");
            name = obj.getString("name");
            if(domainTestDao.createDomainTest(IDUtils.createID("DOMAINTEST"),obj.toString(),createdBy)!= -1){
                return JSONObject.fromObject("{msg:'ok'}").toString();
            }else{
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
        } catch (Exception e) {
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/domaintest/getTableData", produces = "application/json;charset=UTF-8")
    public String load(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                         HttpServletResponse response) {

        logger.info("[api/mars_alert/domaintest/getTableData] in");
        logger.info("[api/mars_alert/domaintest/getTableData] body:" + body);


        JSONObject bodyJson = null;
        List<DomainTest> domaintests = new ArrayList<DomainTest>();
        int page = 1;
        int domaintestsCount = 0;
        String domaintest_id = "";
        String url = "";
        String name = "";
        try {
            bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                logger.error("[api/complain/getTableData] err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            // get page
            page = bodyJson.getInt("page");
            // vefiry page
            if (page <= 0) {
                logger.error("[api/complain/getTableData] page number err");
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            JSONArray filters = bodyJson.getJSONArray("filters");

            for (Object filterObj : filters) {
                JSONObject filter = (JSONObject) filterObj;
                String filterType = filter.getString("filterType");
                String filterValue = filter.getString("filterValue");
                if ("domaintest_id".equalsIgnoreCase(filterType)) {
                    domaintest_id = filterValue;
                } else if ("url".equalsIgnoreCase(filterType)) {
                    url = filterValue;
                }else if ("name".equalsIgnoreCase(filterType)) {
                    name = filterValue;
                }

            }


            domaintests = domainTestDao.getDomainTests((page - 1) * 15, domaintest_id, url, name);
            domaintestsCount = domainTestDao.getDomainTestsCounts(domaintest_id, url,name);
        } catch (Exception e) {
            logger.error("[api/complain/getTableData] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

        JSONArray ticketsArray = JSONArray.fromObject(domaintests);

        JSONObject ret = new JSONObject();
        ret.put("data", domaintests);
        ret.put("total", domaintestsCount);
        return ret.toString();
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/domaintest/deleteDomainTest", produces = "application/json;charset=UTF-8")
    public String delete(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                       HttpServletResponse response) {

        logger.info("[api/mars_alert/domaintest/deleteDomainTest] in");
        logger.info("[api/mars_alert/domaintest/deleteDomainTest] body:" + body);
        JSONObject obj = JSONObject.fromObject(body);
        try{
            String domaintest_id = obj.getString("domaintest_id");
            int result = domainTestDao.delete(domaintest_id);
            if(result == -1){
                return JSONObject.fromObject("{msg:'ok'}").toString();
            }else{
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

        } catch (Exception e) {
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }

    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/domaintest/updateDomainTest", produces = "application/json;charset=UTF-8")
    public String update(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                         HttpServletResponse response) {

        logger.info("[api/mars_alert/domaintest/updateDomainTest] in");
        logger.info("[api/mars_alert/domaintest/updateDomainTest] body:" + body);
        JSONObject obj = JSONObject.fromObject(body);


        try{
            String domaintest_id = obj.getString("domaintest_id");
            String template = obj.getString("template");
            int result = domainTestDao.updateDomainTest(domaintest_id,template);
            if(result == -1){
                return JSONObject.fromObject("{msg:'ok'}").toString();
            }else{
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

        } catch (Exception e) {
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/domaintest/getLineCnames", produces = "application/json;charset=UTF-8")
    public String getLineCnames(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/domaintest/getLineCnames] in");
        logger.info("[api/mars_alert/domaintest/getLineCnames] body:" + body);
        JSONObject obj = JSONObject.fromObject(body);
        String domain = "";
        JSONObject ret  = new JSONObject();
        try{

            domain = obj.getString("domain");
            logger.info("[api/mars_alert/domaintest/getLineCnames] domain "+ domain);
            String line = getDomainInfo(domain);
            logger.info("[api/mars_alert/domaintest/getLineCnames] line "+ line);
            JSONArray arr = getLineInfo(line);
            logger.info("[api/mars_alert/domaintest/getLineCnames] arr "+ arr.toString());

            ret.put("cdnCnames",arr);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }finally {
            return ret.toString();
        }

    }



    // 第一个请求：获取line信息
    public  JSONArray getLineInfo(String lineId) throws IOException {
        JSONArray arr = new JSONArray();
        // 创建HttpClient实例
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            // 构建请求URL
            String url = "http://fusionlinev2.fusion.internal.qiniu.io/v4/line/" + lineId;
            HttpGet httpGet = new HttpGet(url);

            // 执行请求
            try (CloseableHttpResponse response = httpClient.execute(httpGet)) {
                // 获取响应实体
                HttpEntity entity = response.getEntity();
                if (entity != null) {

                    // 转换为字符串并解析为JSONObject
                    String result = EntityUtils.toString(entity);
                    JSONObject lines =  JSONObject.fromObject(result).getJSONObject("subLineInfos");
                    logger.info("[api/mars_alert/domaintest/getLineCnames] entity "+ lines.toString());
                    Set<String> allkeys = lines.keySet();
                    logger.info("[api/mars_alert/domaintest/getLineCnames] allkeys "+ allkeys);
                    for(String key :allkeys){
                        logger.info("[api/mars_alert/domaintest/getLineCnames] lines.getJSONObject(key) "+ lines.getJSONObject(key).toString());
                        JSONObject newObj = new JSONObject();
                        newObj.put("provider", constValues.getNamesFromProviderMap(lines.getJSONObject(key).getString("cdnProvider")));
                        newObj.put("cname",lines.getJSONObject(key).getString("cname"));
                        arr.add(newObj);
                    }
                }
            } catch (Exception e) {
                throw new RuntimeException(e);
            }finally {
                return arr;
            }
        }
    }

    // 第二个请求：获取domain信息（带user头）
    public  String  getDomainInfo(String domain) throws IOException {
        String lineId ="";
        try (CloseableHttpClient httpClient = HttpClients.createDefault()) {
            String url = "http://fusiondomain_query.fusion.internal.qiniu.io/v1/domains/" + domain;
            HttpGet httpGet = new HttpGet(url);

            // 设置user请求头
            httpGet.setHeader("user", "{\"isAdmin\": true,\"account\":\"ts@qiniu.com\"}");

            // 执行请求
            try (CloseableHttpResponse response = httpClient.execute(httpGet)) {
                HttpEntity entity = response.getEntity();
                if (entity != null) {
                    String result = EntityUtils.toString(entity);
                    lineId =  JSONObject.fromObject(result).getString("lineId");
                }
            }
        } catch (IOException e) {
            throw new RuntimeException(e);
        }finally {
            return lineId;
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/domaintest/createDomainTest", produces = "application/json;charset=UTF-8")
    public String loadSessions(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/domaintest/createDomainTest] in");
        logger.info("[api/mars_alert/domaintest/createDomainTest] body:" + body);
        JSONObject obj = JSONObject.fromObject(body);

        String baseInfo = "";
        String duanyanInfo = "";
        duanyanInfo+=("📊  断言信息:\n");
        duanyanInfo+=("------------------------------\n");
        String url = "";
        String proxy = "";
        String fangdaolian = "";
        String fangdaolianAk = "";
        String fangdaolianSk = "";
        JSONArray requestHeaders = null;
        JSONArray responseHeaders = null;
        String responseCode = "";
        JSONArray speed = null;
        String domain = "";
        try{
            url = obj.getString("url");
            proxy = obj.getString("proxy");
            fangdaolian = obj.getString("fangdaolian");
            fangdaolianAk = obj.getString("fangdaolianAk");
            fangdaolianSk = obj.getString("fangdaolianSk");
            url = obj.getString("url");
            requestHeaders = obj.getJSONArray("requestHeaders");
            responseHeaders = obj.getJSONArray("responseHeaders");
            responseCode = obj.getString("responseCode");
            speed = obj.getJSONArray("speed");


            //根据防盗链生成url
            url = generateUrl(url,fangdaolian,fangdaolianAk,fangdaolianSk);
            domain = extractHost(url);
            //根据是否有proxy来生成httpclient
            CloseableHttpClient httpClient = null;
            if("".equalsIgnoreCase(proxy.trim())){
                httpClient =
                        HttpClients.custom()
                                .build();
            }else{
                final String finalDomain = domain;
                final String finalProxy = proxy;
                DnsResolver customDnsResolver = new SystemDefaultDnsResolver() {
                    @Override
                    public InetAddress[] resolve(String host) throws UnknownHostException {
                        if (finalDomain.equalsIgnoreCase(host))  {
                            return new InetAddress[]{
                                    InetAddress.getByName(finalProxy)
                            };
                        }
                        return super.resolve(host);
                    }
                };
                httpClient =
                        HttpClients.custom()
                                .setDnsResolver(customDnsResolver)
                                .build();
            }

            HttpGet httpGet = new HttpGet(url);
            //增加请求头
            for(Object requestHeaderObj :requestHeaders){
                JSONObject requestHeader = (JSONObject)requestHeaderObj;
                httpGet.addHeader(requestHeader.getString("key"),requestHeader.getString("value"));
            }





            baseInfo +=("🚀  开始请求: " + url+"\n");
            HttpClientContext context = HttpClientContext.create();
            HttpResponse httpResponse = httpClient.execute(httpGet,context);

            int statusCode = httpResponse.getStatusLine().getStatusCode();
            baseInfo +=("📌  状态码: " + statusCode+"\n");





            HttpConnection connection = context.getConnection();
            if (connection instanceof ManagedHttpClientConnection) {
                ManagedHttpClientConnection managedConn = (ManagedHttpClientConnection) connection;
                Socket socket = managedConn.getSocket();
                InetSocketAddress remoteAddress = (InetSocketAddress) socket.getRemoteSocketAddress();
                InetAddress remoteIp = remoteAddress.getAddress();
                int remotePort = remoteAddress.getPort();
                baseInfo +=("📌 实际连接的服务端IP: " + remoteIp.getHostAddress()  + "，端口: " + remotePort +"\n");
            }
            // ✅ 打印所有请求头
            baseInfo +=("📋  请求头详情:"+"\n");
            baseInfo +=("------------------------"+"\n");
            for (Header header : httpGet.getAllHeaders())  {
                baseInfo +=(header.getName()+":" + header.getValue()+"\n");
            }
            baseInfo +=("------------------------"+"\n");

            // ✅ 打印所有响应头
            baseInfo +=("📋  响应头详情:"+"\n");
            baseInfo +=("------------------------"+"\n");
            for (Header header : httpResponse.getAllHeaders())  {
                baseInfo +=(header.getName()+":" + header.getValue()+"\n");
            }
            baseInfo +=("------------------------"+"\n");




            //断言判断
            boolean statusCodeduanyan = true;
            //状态码断言
            if(!"".equalsIgnoreCase(responseCode.trim())){
                if(!String.valueOf(statusCode).equalsIgnoreCase(responseCode)){
                    duanyanInfo += ("状态码断言("+responseCode.trim()+"):未通过❌\n");
                    statusCodeduanyan = false;
                }else{
                    duanyanInfo += ("状态码断言("+responseCode.trim()+"):通过✅\n");
                }
            }
            //响应头断言
            //responseHeaders
            //httpResponse.getAllHeaders()
            boolean responseduanyan = true;
            for(Object responseHeaderObj : responseHeaders){
                JSONObject responseHeader = (JSONObject)responseHeaderObj;
                boolean hasKey = false;
                for (Header header : httpResponse.getAllHeaders())  {
                    //baseInfo +=(header.getName()+":" + header.getValue()+"\n");
                    if(responseHeader.getString("key").equalsIgnoreCase(header.getName())){
                        hasKey = true;
                        if("等于".equalsIgnoreCase(responseHeader.getString("ifValue"))){
                            if(header.getValue().toUpperCase().equalsIgnoreCase(responseHeader.getString("value").toUpperCase())){
                                duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:通过✅\n");
                            }else{
                                responseduanyan = false;
                                duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:未通过❌\n");
                            }
                        } else if ("不等于".equalsIgnoreCase(responseHeader.getString("ifValue"))) {
                            if(!header.getValue().toUpperCase().equalsIgnoreCase(responseHeader.getString("value").toUpperCase())){
                                duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:通过✅\n");
                            }else{
                                responseduanyan = false;
                                duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:未通过❌\n");
                            }
                        } else if ("包含".equalsIgnoreCase(responseHeader.getString("ifValue"))) {
                            if(header.getValue().toUpperCase().indexOf(responseHeader.getString("value").toUpperCase())>=0){
                                duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:通过✅\n");
                            }else{
                                responseduanyan = false;
                                duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:未通过❌\n");
                            }
                        } else if ("不包含".equalsIgnoreCase(responseHeader.getString("ifValue"))) {
                            if(header.getValue().toUpperCase().indexOf(responseHeader.getString("value").toUpperCase())<0){
                                duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:通过✅\n");
                            }else{
                                responseduanyan = false;
                                duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:未通过❌\n");
                            }
                        }else{
                            responseduanyan = false;
                            duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:未通过❌\n");
                        }
                    }
                }
                if(!hasKey){
                    responseduanyan = false;
                    duanyanInfo += ("响应头断言（"+responseHeader.getString("key")+responseHeader.getString("ifValue")+responseHeader.getString("value")+"）:未通过❌\n");
                }

            }
            //下载速度断言
            /*
            valueForEndRange
            valueForMaxSpeed
            valueForMinSpeed
            valueForStartRange
             */
            boolean speedDuanyan = true;
            long valueForMaxSpeed = 0;
            long valueForMinSpeed = 0;
            for(Object speedobj:speed){
                JSONObject singleSpeed = (JSONObject) speedobj;
                valueForMaxSpeed = singleSpeed.getLong("valueForMaxSpeed");
                valueForMinSpeed = singleSpeed.getLong("valueForMinSpeed");
                long startOffset = 0;
                long endOffset = 0;
                if("全局速度校验".equalsIgnoreCase(singleSpeed.getString("key"))){
                    startOffset = 0;
                     endOffset   = 100000000000000L;
                } else if ("分段速度校验".equalsIgnoreCase(singleSpeed.getString("key"))) {
                     startOffset = singleSpeed.getLong("valueForStartRange");;
                     endOffset   = singleSpeed.getLong("valueForEndRange");
                }
                // 获取实体内容并跳过起始偏移
                try (InputStream inputStream = httpResponse.getEntity().getContent())  {
                    long skippedBytes = 0;
                    while (skippedBytes < startOffset) {
                        long skipped = inputStream.skip(startOffset  - skippedBytes);
                        if (skipped <= 0) break;
                        skippedBytes += skipped;
                    }
                    if (skippedBytes < startOffset) {
                        throw new Exception("无法跳过指定偏移量（流提前结束或不支持 seek）");
                    }

                    byte[] buffer = new byte[8192];
                    int bytesRead;
                    long totalBytesRead = 0;
                    long targetBytes = endOffset - startOffset;
                    long startTime = System.currentTimeMillis();

                    while ((bytesRead = inputStream.read(buffer))  != -1) {
                        long remainingBytes = targetBytes - totalBytesRead;
                        if (remainingBytes <= 0) break;

                        int bytesToRead = (bytesRead > remainingBytes) ? (int) remainingBytes : bytesRead;
                        totalBytesRead += bytesToRead;
                    }



                    long endTime = System.currentTimeMillis();
                    long durationMs = endTime - startTime;
                    double durationSec = durationMs / 1000.0;
                    double mbTransferred = totalBytesRead / (1024.0 * 1024.0);
                    double speedKBps = mbTransferred / durationSec*1000;

                    baseInfo+=("📊  下载性能统计:\n");
                    baseInfo+=("------------------------------\n");
                    baseInfo+=(" 实际读取范围     : " + startOffset + " - " + (startOffset + totalBytesRead) + "\n");
                    baseInfo+=(" 下载数据量         : " + df.format(mbTransferred)  + " MB\n");
                    baseInfo+=(" 耗时               : " + df.format(durationSec)  + " 秒\n");
                    baseInfo+=(" 平均速度 (MB/s)    : " + df.format(speedKBps)  + " KB/s\n");
                    baseInfo+=("------------------------------\n");


                    if(speedKBps>=valueForMinSpeed&&speedKBps<=valueForMaxSpeed){
                        duanyanInfo += ("速度断言:通过✅\n");
                    }else{
                        speedDuanyan = false;
                        duanyanInfo += ("速度断言:未通过❌\n");
                    }
                    duanyanInfo+=("------------------------------\n");

                }

            }

            System.out.println(baseInfo);
            System.out.println(duanyanInfo);
            JSONObject ret = new JSONObject();
            ret.put("baseInfo",baseInfo);
            ret.put("duanyanInfo",duanyanInfo);

            if(responseduanyan&&statusCodeduanyan&&speedDuanyan){
                ret.put("final",true);
            }else{
                ret.put("final",false);
            }


            return ret.toString();
        }catch(Exception e){
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    private String generateUrl(String url, String fangdaolian, String fangdaolianAk, String fangdaolianSk) throws QiniuException, MalformedURLException {
        if(fangdaolian.equalsIgnoreCase("七牛时间戳防盗链")){
            URL urlobj = new URL(url);
            return CdnManager.createTimestampAntiLeechUrl(urlobj,fangdaolianAk,System.currentTimeMillis()/1000+1000000);
        } else if (fangdaolian.equalsIgnoreCase("字节时间戳防盗链")) {
            return zijie_普通域名边缘签算(url);
        }else {
            return url;
        }
    }



    public  String zijie_普通域名边缘签算(String url) {
        String param0 = url.split("com")[0] + "com";
        String path ="";

        if(url.contains("dashv2")){
            path =  url.split("com")[1].substring(0, url.split("com")[1].lastIndexOf("/")) + "/";

        }else if(url.contains("dash")){

        }else{

            path =  url.split("com")[1];
        }

        String secret = "2c5313dddcb64f4c81f14f7c5418870";
        String outtime = Long.toHexString(System.currentTimeMillis() / 1000 + 10*3600);
        String sign = Md5.md5((secret + path + outtime).getBytes());
        return (param0 + "/" + sign + "/" + outtime + path);
    }

    public  String extractHost(String url) throws Exception {
        URI uri = new URI(url);
        return uri.getHost();  // 自动处理端口、特殊字符等
    }

}
