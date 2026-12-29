package com.mars.dutyandholiday;

import com.mars.tools.WechatTool;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import net.sourceforge.pinyin4j.PinyinHelper;
import org.apache.http.HttpResponse;
import org.apache.http.client.HttpClient;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.DefaultHttpClient;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class DutyRobot {


    private Logger logger = LoggerFactory.getLogger(DutyRobot.class);
    private static final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd");



    @Async
    //@Scheduled(cron = "0 5 0 * * *")
    public static void everyday() {
        doEveryday();
    }



    private static void doEveryday() {
        //logger.info("everyday in");
        try {
            SimpleDateFormat simpleDateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");//注意月份是MM
            publish(false);
            SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
            List<String> qingjias = Search.search(df.format(new Date()));
            String finalZhibanStr = df.format(new Date()) + "值班如下:\n";
            String finalQingjiaStr = df.format(new Date()) + "请假如下:\n";
            for (String qingjia : qingjias) {
                String qingjiaArr[] = qingjia.split("----");
                if ("值班".equals(qingjiaArr[4])) {
                    if (qingjiaArr[2].indexOf("工单") < 0 && qingjiaArr[2].indexOf("400-") < 0) {
                        finalZhibanStr += "大客户: " + qingjiaArr[2] + "\n";
                    } else {
                        finalZhibanStr += qingjiaArr[2] + "\n";
                    }

                } else {
                    finalQingjiaStr += "姓名: " + qingjiaArr[2] + " 请假时间段: " + qingjiaArr[5] + " 缺席方式:" + qingjiaArr[4] + "\n";
                }

            }

            if (qingjias.size() > 0) {
                WechatTool.sendWechatMessageToGroup(finalZhibanStr + finalQingjiaStr, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=50e1b43f-19ef-4bde-9efe-f14a32d1111e");
            }

        } catch (Exception e) {
            e.printStackTrace();
        }

        //logger.info("everyday out");
    }


    public static String toPinyin(String chinese) {
        StringBuilder pinyin = new StringBuilder();
        for (char c : chinese.toCharArray()) {
            String[] pinyinArray = PinyinHelper.toHanyuPinyinStringArray(c);
            if (pinyinArray != null && pinyinArray.length > 0) {
                pinyin.append(pinyinArray[0].replaceAll("[0-5]", "")); // 去除声调数字
            } else {
                pinyin.append(c);  // 非中文字符保留原样
            }
        }
        return pinyin.toString();
    }


    private static String[] legacyTodayOnDuty() {
        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
        List<String> qingjias = Search.search(df.format(new Date()));
        String finalZhibanStr ="";
        for (String qingjia : qingjias) {
            String qingjiaArr[] = qingjia.split("----");
            if ("值班".equals(qingjiaArr[4])) {
                if (!(qingjiaArr[2].indexOf("工单") >= 0) && !(qingjiaArr[2].indexOf("400-") >= 0)) {
                    finalZhibanStr += qingjiaArr[2];
                }
            }

        }
        System.out.println("值班:" + finalZhibanStr);
        return extractNames(toPinyin(finalZhibanStr));

    }

    public static void main(String[] args) {
        everyday();
    }


    public static void parseJson(String json) {
        JSONObject obj = JSONObject.fromObject(json);
        JSONArray events = obj.getJSONArray("events");
        for (Object eventObj : events) {
            JSONObject event = (JSONObject) eventObj;
            //String name, String start, String end, String type, String duration
            String name = event.getString("title");
            String start = event.getString("confluenceFormattedStartDate");
            String end = event.getString("confluenceFormattedStartDate");
            String duration = name.indexOf("早") >= 0 ? "上午" : (name.indexOf("晚") >= 0 ? "下午" : "全天");
            add(name, start, end, "值班", duration);
        }

    }

    public static boolean isDate(String date) {
        String rexp = "^((\\d{2}(([02468][048])|([13579][26]))[\\-\\/\\s]?((((0?[13578])|(1[02]))[\\-\\/\\s]?((0?[1-9])|([1-2][0-9])|(3[01])))|(((0?[469])|(11))[\\-\\/\\s]?((0?[1-9])|([1-2][0-9])|(30)))|(0?2[\\-\\/\\s]?((0?[1-9])|([1-2][0-9])))))|(\\d{2}(([02468][1235679])|([13579][01345789]))[\\-\\/\\s]?((((0?[13578])|(1[02]))[\\-\\/\\s]?((0?[1-9])|([1-2][0-9])|(3[01])))|(((0?[469])|(11))[\\-\\/\\s]?((0?[1-9])|([1-2][0-9])|(30)))|(0?2[\\-\\/\\s]?((0?[1-9])|(1[0-9])|(2[0-8]))))))";
        Pattern pat = Pattern.compile(rexp);
        Matcher mat = pat.matcher(date);
        boolean dateType = mat.matches();
        return dateType;


    }

    public static List<String> splitDateList(Date startDate, Date endDate) {
        List<String> listDate = new ArrayList<String>();
        try {
            Calendar calendar = Calendar.getInstance();
            calendar.setTime(startDate);
            while (calendar.getTime().before(endDate) || calendar.getTime().equals(endDate)) {
                listDate.add(dateFormat.format(calendar.getTime()));
                calendar.add(Calendar.DAY_OF_MONTH, 1);
            }
            return listDate;
        } catch (Exception e) {
            e.printStackTrace();
        }
        return listDate;
    }


    public static boolean add(String name, String start, String end, String type, String duration) {
        boolean returnValue = true;
        try {
            List<String> dates = splitDateList(dateFormat.parse(start), dateFormat.parse(end));
            for (String date : dates) {
                Search.add(name + "----" + date + "----" + type + "----" + duration);
            }
        } catch (ParseException e) {
            returnValue = false;
        } finally {
            return returnValue;
        }


    }

    public static void parseJson1(String json) {
        if ("{\"success\":true}".equals(json)) {
            return;
        }
        JSONObject obj = JSONObject.fromObject(json);
        JSONArray events = obj.getJSONArray("events");
        for (Object eventObj : events) {
            JSONObject event = (JSONObject) eventObj;
            //String name, String start, String end, String type, String duration
            String name = event.getString("title");
            String start = event.getString("confluenceFormattedStartDate");
            String end = event.getString("confluenceFormattedStartDate");
            String title = event.getString("title");
            JSONArray humans = event.getJSONArray("invitees");
            JSONObject human = (JSONObject) humans.get(0);
            String duration = title.indexOf("上午") >= 0 ? "上午" : (title.indexOf("下午") >= 0 ? "下午" : "全天");
            if ("travel".equals(event.getString("className"))) {
                add(human.getString("displayName"), start, end, "远程", duration);
            } else {
                add(human.getString("displayName"), start, end, "休假", duration);
            }

        }

    }

    public static void publish(boolean send) {
        SimpleDateFormat df1 = new SimpleDateFormat("yyyy-MM");
        List<String> zhibans = Search.search(df1.format(new Date()));
        for (String zhiban : zhibans) {
            String zhibanArr[] = zhiban.split("----");
            if ("值班".equals(zhibanArr[4])) {
                Search.delete(Integer.parseInt(zhibanArr[1]));
            }
        }

        //String[] calendars= {"a825902e-17da-4196-a6a2-465ac6c9440f","49631bdc-da2e-48b5-b900-8e9f7cda0f6f","568479a2-076f-42be-acca-6a1d2e771501","e307cc51-bc01-4f18-a999-ea37f9e32224","8b3280cf-20b6-4f4c-b613-7ec380f8dd14","9a67ce22-c165-4b93-ad60-a3b672e0bfa6","d0dda8ea-f41d-4a9d-b008-e0a4443a0c86","65e2c682-c933-44fc-b037-65f84e26811d","9a67ce22-c165-4b93-ad60-a3b672e0bfa6","aae0fec4-1b3d-4937-bf4b-55cc9dd20555","a825902e-17da-4196-a6a2-465ac6c9440f"};


        /*
        周末工单晚班 "7b46816c-d6b2-49d2-80f8-988afc015f0c"
        周末工单早班 "f089f24c-82f0-47ff-8116-f850d3b5c2dc"
        400电话 "be3c46b1-d6e8-4439-a750-941db2b13560"
        大客户工作日晚班（调整） "8302f9e5-fa2a-4296-88a8-79dd40fcb982"
        大客户周末班（调整） "9af9c419-5350-42ad-acc3-c0f7639e076b"
        节假日值班 "f0f179b3-4521-4f1f-a1ef-cad628ef8698"
         */
        String[] calendars = {"7b46816c-d6b2-49d2-80f8-988afc015f0c", "f089f24c-82f0-47ff-8116-f850d3b5c2dc", "8302f9e5-fa2a-4296-88a8-79dd40fcb982", "9af9c419-5350-42ad-acc3-c0f7639e076b", "f0f179b3-4521-4f1f-a1ef-cad628ef8698", "be3c46b1-d6e8-4439-a750-941db2b13560"};
        String[] calendars1 = {"298b49e7-ca9f-4f33-86ca-37e62d2460ab", "1385662e-8bf2-456f-8494-5571a418f3c8"};
        //获取日历数据
        String url = "https://cf.qiniu.io/dologin.action";
        HttpPost httpPost = new HttpPost(url);
        httpPost.addHeader("Content-Type", "application/x-www-form-urlencoded");
        StringEntity entity = new StringEntity("os_username=gebo&os_password=601487790bo&login=%E7%99%BB%E5%BD%95&os_destination=%2Fspaces%2Fviewspace.action%3Fkey%3DTS", "UTF-8");// 解决中文乱码问题
        httpPost.setEntity(entity);
        try {
            HttpClient httpClient = new DefaultHttpClient();
            HttpResponse r = httpClient.execute(httpPost);
            System.out.println(r.getStatusLine().getStatusCode());
            String server = r.getFirstHeader("set-cookie").getValue();
            //  System.out.println(server);
            Calendar cal = Calendar.getInstance();
            cal.setTime(new Date());
            cal.add(Calendar.MONTH, -1);                  // 上个月
            cal.set(Calendar.DAY_OF_MONTH, 1);            // 上个月1号
            String fdOfMon = new SimpleDateFormat("yyyy-MM-dd").format(cal.getTime());
            cal.add(Calendar.MONTH, 2);                   // 下个月
            cal.set(Calendar.DAY_OF_MONTH, 1);            // 下个月1号
            String ldOfMon = new SimpleDateFormat("yyyy-MM-dd").format(cal.getTime());
            for (String calendar : calendars) {
                HttpClient httpClient1 = new DefaultHttpClient();
                HttpGet get1 = new HttpGet("https://cf.qiniu.io/rest/calendar-services/1.0/calendar/events.json?subCalendarId=" + calendar + "&userTimeZoneId=Asia/Shanghai&start=" + fdOfMon + "T00:00:00Z&end=" + ldOfMon + "T00:00:00Z");
                System.out.println(get1.getURI());
                get1.setHeader("Cookie", server);
                HttpResponse r1 = httpClient1.execute(get1);

                String result = EntityUtils.toString(r1.getEntity(), "UTF-8");
                 System.out.println(result);
                parseJson(result);
            }

            for (String calendar : calendars1) {
                HttpClient httpClient1 = new DefaultHttpClient();
                HttpGet get1 = new HttpGet("https://cf.qiniu.io/rest/calendar-services/1.0/calendar/events.json?subCalendarId=" + calendar + "&userTimeZoneId=Asia/Shanghai&start=" + fdOfMon + "T00:00:00Z&end=" + ldOfMon + "T00:00:00Z");
                get1.setHeader("Cookie", server);
                HttpResponse r1 = httpClient1.execute(get1);
                String result = EntityUtils.toString(r1.getEntity(), "UTF-8");
                // System.out.println(result);
                parseJson1(result);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }


        SimpleDateFormat df = new SimpleDateFormat("yyyy-MM-dd");
        List<String> qingjias = Search.search(df.format(new Date()));
        String finalZhibanStr = df.format(new Date()) + "值班如下:\n";
        String finalQingjiaStr = df.format(new Date()) + "请假如下:\n";
        for (String qingjia : qingjias) {
            String qingjiaArr[] = qingjia.split("----");
            if ("值班".equals(qingjiaArr[4])) {
                if (!(qingjiaArr[2].indexOf("工单") >= 0) && !(qingjiaArr[2].indexOf("400-") >= 0)) {
                    finalZhibanStr += "大客户: " + qingjiaArr[2] + "\n";
                } else {
                    finalZhibanStr += qingjiaArr[2] + "\n";
                }
            } else {
                finalQingjiaStr += "姓名: " + qingjiaArr[2] + " 请假时间段: " + qingjiaArr[5] + " 缺席方式:" + qingjiaArr[4] + "\n";
            }

        }
        try {
            if (qingjias.size() > 0 && send) {
                WechatTool.sendWechatMessageToGroup(finalZhibanStr + finalQingjiaStr, "https://qyapi.weixin.qq.com/cgi-bin/webhook/send?key=50e1b43f-19ef-4bde-9efe-f14a32d1111e");
            }

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public static String[] extractNames(String input) {
        // 1. 按第一个"/"分割字符串
        String[] parts = input.split("/",  2);
        String name1 = parts[0].trim();
        String name2 = parts[1].trim();

        // 2. 处理两个名字中的括号内容
        String processedName1 = name1.replaceAll("\\(.*?\\)",  "")
                .replaceAll("（.*?）", "")
                .trim();
        String processedName2 = name2.replaceAll("\\(.*?\\)",  "")
                .replaceAll("（.*?）", "")
                .trim();

        return new String[]{processedName1, processedName2};
    }


}
