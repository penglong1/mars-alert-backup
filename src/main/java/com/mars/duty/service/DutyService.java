package com.mars.duty.service;

import com.mars.duty.dao.DutyDao;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import net.sourceforge.pinyin4j.PinyinHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;

import java.text.SimpleDateFormat;
import java.util.*;

@Service
public class DutyService {
    private static final Logger logger = LoggerFactory.getLogger(DutyService.class);
    @Autowired
    private DutyDao dao;

    private static final TimeZone CHINA = TimeZone.getTimeZone("Asia/Shanghai");

    private static Date parseDate(String value) throws Exception {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
        format.setTimeZone(CHINA);
        format.setLenient(false);
        return format.parse(value);
    }

    private static String formatDate(Date value) {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd");
        format.setTimeZone(CHINA);
        return format.format(value);
    }

    private static String todayInChina() {
        return formatDate(new Date());
    }

    private static String nowDateTime() {
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        format.setTimeZone(CHINA);
        return format.format(new Date());
    }

    public JSONArray groups() throws Exception {
        logger.info("duty groups start");
        JSONArray groups = dao.queryJson("select group_code,group_name,enabled,sort_no from duty_group order by sort_no, id", null);
        for (Object value : groups) {
            JSONObject group = (JSONObject) value;
            String code = group.optString("group_code");
            group.put("id", code);
            JSONArray state = new JSONArray();
            try {
                state = dao.queryJson("select rotation_key,next_date,next_people_json from duty_rotation_state where group_code=? order by rotation_key", new Object[]{code});
            } catch (Exception e) {
                logger.warn("failed to load duty rotation state for group " + code, e);
            }
            group.put("rotationState", state);
        }
        return groups;
    }

    public long createGroup(JSONObject body) throws Exception {
        String groupCode = nextGroupCode();
        logger.info("duty createGroup start, groupCode={}, groupName={}", groupCode, body.optString("groupName"));
        return dao.insert("insert into duty_group(group_code,group_name,enabled,sort_no) values(?,?,?,?)", new Object[]{groupCode, body.optString("groupName"), body.optInt("enabled", 1), body.optInt("sortNo", 0)});
    }

    private String nextGroupCode() throws Exception {
        JSONArray rows = dao.queryJson("select group_code from duty_group where group_code regexp '^g[0-9]+$' order by cast(substring(group_code, 2) as unsigned) desc limit 1", null);
        if (rows.isEmpty()) return "g1";
        String currentCode = ((JSONObject) rows.get(0)).optString("group_code");
        try {
            return "g" + (Integer.parseInt(currentCode.substring(1)) + 1);
        } catch (Exception e) {
            return "g1";
        }
    }

    public void deleteGroup(String groupCode) throws Exception {
        logger.info("duty deleteGroup start, groupCode={}", groupCode);
        dao.execute("delete from duty_group where group_code=?", new Object[]{groupCode});
    }

    public JSONArray people(String groupCode) throws Exception {
        logger.info("duty people start, groupCode={}", groupCode);
        if (groupCode == null || groupCode.trim().isEmpty()) {
            return dao.queryJson("select * from duty_person order by id", null);
        }
        return dao.queryJson("select * from duty_person where group_code=? order by id", new Object[]{groupCode});
    }

    public long createPerson(JSONObject body) throws Exception {
        logger.info("duty createPerson start, groupCode={}, personName={}", body.optString("groupCode"), body.optString("personName"));
        return dao.insert("insert into duty_person(group_code,person_name,enabled,sort_no,remark) values(?,?,?,?,?)",
                new Object[]{body.optString("groupCode"), body.optString("personName"), body.optInt("enabled", 1), 0, body.optString("remark")});
    }

    public void updatePerson(long id, JSONObject body) throws Exception {
        logger.info("duty updatePerson start, id={}, groupCode={}, personName={}", id, body.optString("groupCode"), body.optString("personName"));
        dao.execute("update duty_person set group_code=?,person_name=?,enabled=?,remark=? where id=?",
                new Object[]{body.optString("groupCode"), body.optString("personName"), body.optInt("enabled", 1), body.optString("remark"), id});
    }

    public void deletePerson(long id) throws Exception {
        logger.info("duty deletePerson start, id={}", id);
        dao.execute("delete from duty_person where id=?", new Object[]{id});
    }

    public JSONObject rules(String groupCode) throws Exception {
        logger.info("duty rules start, groupCode={}", groupCode);
        JSONArray rows = dao.queryJson("select * from duty_rule where group_code=?", new Object[]{groupCode});
        return rows.isEmpty() ? new JSONObject() : (JSONObject) rows.get(0);
    }

    public void updateRules(JSONObject body) throws Exception {
        logger.info("duty updateRules start, groupCode={}", body.optString("groupCode"));
        String groupCode = body.optString("groupCode");
        dao.execute("insert into duty_rule(group_code,workday_count,holiday_count,legal_triple_count,continuous_limit_enabled,avoid_next_day_after_duty) values(?,?,?,?,?,?) on duplicate key update workday_count=values(workday_count),holiday_count=values(holiday_count),legal_triple_count=values(legal_triple_count),continuous_limit_enabled=values(continuous_limit_enabled),avoid_next_day_after_duty=values(avoid_next_day_after_duty)", new Object[]{
                groupCode, body.optInt("workdayCount", 1), body.optInt("holidayCount", 1), body.optInt("legalTripleCount", 2), body.optInt("continuousLimitEnabled", 1), body.optInt("avoidNextDayAfterDuty", 1)});
    }

    public JSONArray holidays() throws Exception {
        logger.info("duty holidays start");
        return dao.queryJson("select id,holiday_date,holiday_type,is_triple,year_no,remark from duty_holiday order by holiday_date", null);
    }

    public void replaceHoliday(JSONObject body) throws Exception {
        logger.info("duty replaceHoliday start, holidayType={}, dateCount={}", body.optString("holidayType"), body.optJSONArray("dates") == null ? 0 : body.optJSONArray("dates").size());
        String type = body.optString("holidayType");
        JSONArray dates = body.optJSONArray("dates");
        if (dates == null) dates = new JSONArray();
        for (Object date : dates) {
            String day = String.valueOf(date);
            int triple = body.optInt("isTriple", 0);
            dao.execute("insert into duty_holiday(holiday_date,holiday_type,is_triple,year_no,remark) values(?,?,?,?,?) on duplicate key update holiday_type=values(holiday_type),is_triple=values(is_triple),year_no=values(year_no),remark=values(remark)", new Object[]{day, type, triple, Integer.parseInt(day.substring(0, 4)), body.optString("remark")});
        }
    }

    public JSONArray schedule(String start, String end, String groupCode) throws Exception {
        logger.info("duty schedule start, start={}, end={}, groupCode={}", start, end, groupCode);
        String sql = "select * from duty_schedule where duty_date between ? and ?";
        List<Object> params = new ArrayList<Object>();
        params.add(start); params.add(end);
        if (groupCode != null && !groupCode.trim().isEmpty()) { sql += " and group_code=?"; params.add(groupCode); }
        sql += " order by duty_date,group_code";
        return dao.queryJson(sql, params.toArray());
    }

    public String[] getTodayOnDuty() throws Exception {
        String today = todayInChina();
        logger.info("duty getTodayOnDuty start, date={}, groupCode=g2", today);
        JSONArray rows = dao.queryJson("select actual_people_json,planned_people_json from duty_schedule where duty_date=? and group_code='g2'", new Object[]{today});
        JSONArray people = new JSONArray();
        if (!rows.isEmpty()) {
            JSONObject row = (JSONObject) rows.get(0);
            people = parsePeople(row.optString("actual_people_json", "[]"));
            if (people.isEmpty()) people = parsePeople(row.optString("planned_people_json", "[]"));
        }
        String[] result = new String[]{"", ""};
        for (int i = 0; i < people.size() && i < result.length; i++) {
            result[i] = toPinyin(String.valueOf(people.get(i)));
        }
        logger.info("duty getTodayOnDuty success, date={}, people={}, pinyinPeople={}", today, people, java.util.Arrays.toString(result));
        return result;
    }

    private JSONArray parsePeople(String value) {
        if (value == null || value.trim().isEmpty()) return new JSONArray();
        try {
            return JSONArray.fromObject(value);
        } catch (Exception e) {
            logger.warn("duty parse people failed, value={}", value, e);
            return new JSONArray();
        }
    }

    private String toPinyin(String chinese) {
        StringBuilder pinyin = new StringBuilder();
        for (char character : chinese.toCharArray()) {
            String[] pinyinArray = PinyinHelper.toHanyuPinyinStringArray(character);
            if (pinyinArray != null && pinyinArray.length > 0) {
                pinyin.append(pinyinArray[0].replaceAll("[0-5]", ""));
            } else {
                pinyin.append(character);
            }
        }
        return pinyin.toString();
    }

    public JSONArray generate(JSONObject body, boolean regenerate) throws Exception {
        logger.info("duty generate start, regenerate={}, groupCode={}, startDate={}, days={}", regenerate, body.optString("groupCode"), body.optString("startDate"), body.optInt("days", 1));
        String groupCode = body.optString("groupCode");
        String startText = body.optString("startDate");
        int days = Math.min(Math.max(body.optInt("days", 1), 1), 40);
        Date start = parseDate(startText);
        List<String> groupCodes = new ArrayList<String>();
        if (groupCode == null || groupCode.trim().isEmpty()) {
            JSONArray groupRows = dao.queryJson("select group_code from duty_group where enabled=1 order by sort_no,id", null);
            for (Object value : groupRows) groupCodes.add(((JSONObject) value).optString("group_code"));
        } else {
            groupCodes.add(groupCode);
        }
        if (regenerate) {
            for (String code : groupCodes) {
                dao.execute("delete from duty_schedule where group_code=? and duty_date>=?", new Object[]{code, startText});
            }
        }
        JSONArray result = new JSONArray();
        for (String code : groupCodes) {
            for (int i = 0; i < days; i++) {
                Calendar calendar = Calendar.getInstance();
                calendar.setTime(start);
                calendar.add(Calendar.DATE, i);
                Date day = calendar.getTime();
                JSONObject row = generateOne(code, day);
                if (row != null) result.add(row);
            }
        }
        return result;
    }

    private JSONObject generateOne(String groupCode, Date day) throws Exception {
        JSONObject rule = rules(groupCode);
        if (rule.isEmpty()) return null;
        String dayType = dayType(day);
        String rotationKey = "workday".equals(dayType) ? "workday" : ("legal_triple".equals(dayType) ? "legal_triple" : "holiday");
        int count = "workday".equals(dayType) ? rule.optInt("workday_count", 1) : ("legal_triple".equals(dayType) ? rule.optInt("legal_triple_count", 2) : rule.optInt("holiday_count", 1));
        JSONArray persons = people(groupCode);
        if (persons.isEmpty()) return null;
        JSONArray stateRows = dao.queryJson("select next_people_json from duty_rotation_state where group_code=? and rotation_key=?", new Object[]{groupCode, rotationKey});
        String current = stateRows.isEmpty() ? "" : ((JSONObject) stateRows.get(0)).optString("next_people_json");
        List<String> names = new ArrayList<String>();
        for (Object value : persons) names.add(((JSONObject) value).optString("person_name"));
        int start = 0;
        if (current != null && current.trim().length() > 0) {
            JSONArray currentPeople = JSONArray.fromObject(current);
            if (!currentPeople.isEmpty()) start = Math.max(0, names.indexOf(String.valueOf(currentPeople.get(0))));
        }
        JSONArray selected = new JSONArray();
        JSONArray next = new JSONArray();
        for (int i = 0; i < count; i++) selected.add(names.get((start + i) % names.size()));
        selected = randomizeLargeCustomerPeople(groupCode, selected);
        for (int i = 0; i < count; i++) next.add(names.get((start + count + i) % names.size()));
        String now = nowDateTime();
        String date = formatDate(day);
        JSONObject row = new JSONObject();
        row.put("date", date); row.put("groupId", groupCode); row.put("dayType", dayType);
        row.put("plannedPeople", selected); row.put("actualPeople", selected); row.put("swapFlag", 0); row.put("isChanged", 0); row.put("changeId", ""); row.put("remark", ""); row.put("generatedAt", now);
        dao.execute("insert into duty_schedule(duty_date,group_code,day_type,planned_people_json,actual_people_json,swap_flag,is_changed,change_id,remark,generated_at,updated_at) values(?,?,?,?,?,?,?,?,?,?,?) on duplicate key update day_type=values(day_type),planned_people_json=values(planned_people_json),actual_people_json=values(actual_people_json),generated_at=values(generated_at),updated_at=values(updated_at)", new Object[]{date, groupCode, dayType, selected.toString(), selected.toString(), 0, 0, "", "", now, now});
        dao.execute("insert into duty_rotation_state(group_code,rotation_key,next_date,next_people_json,seed_at) values(?,?,?,?,?) on duplicate key update next_date=values(next_date),next_people_json=values(next_people_json),updated_at=current_timestamp", new Object[]{groupCode, rotationKey, date, next.toString(), now});
        return row;
    }

    public int importSchedule(JSONObject body) throws Exception {
        String groupCode = body.optString("groupCode");
        JSONArray records = body.optJSONArray("records");
        if (groupCode == null || groupCode.trim().length() == 0) throw new IllegalArgumentException("groupCode is required");
        if (records == null) throw new IllegalArgumentException("records is required");
        logger.info("duty importSchedule start, groupCode={}, recordCount={}", groupCode, records.size());
        int count = 0;
        String now = nowDateTime();
        for (Object value : records) {
            JSONObject record = JSONObject.fromObject(value);
            String date = record.optString("date");
            JSONArray sourcePeople = record.optJSONArray("people");
            if (sourcePeople == null) sourcePeople = record.optJSONArray("actualPeople");
            if (date == null || date.trim().length() == 0 || sourcePeople == null) throw new IllegalArgumentException("date and people are required");
            JSONArray people = new JSONArray();
            for (Object person : sourcePeople) {
                String name = String.valueOf(person).replaceAll("[（(].*$", "").trim();
                if (name.length() > 0) people.add(name);
            }
            people = randomizeLargeCustomerPeople(groupCode, people);
            String peopleJson = people.toString();
            String dayType = dayType(parseDate(date));
            dao.execute("insert into duty_schedule(duty_date,group_code,day_type,planned_people_json,actual_people_json,swap_flag,is_changed,change_id,remark,generated_at,updated_at) values(?,?,?,?,?,?,?,?,?,?,?) on duplicate key update day_type=values(day_type),planned_people_json=values(planned_people_json),actual_people_json=values(actual_people_json),swap_flag=1,is_changed=0,change_id='',remark=values(remark),updated_at=values(updated_at)", new Object[]{date, groupCode, dayType, peopleJson, peopleJson, 1, 0, "", "imported from external schedule", now, now});
            count++;
        }
        logger.info("duty importSchedule completed, groupCode={}, importedCount={}", groupCode, count);
        return count;
    }
    private String dayType(Date day) throws Exception {
        JSONArray rows = dao.queryJson("select holiday_type,is_triple from duty_holiday where holiday_date=?", new Object[]{formatDate(day)});
        if (!rows.isEmpty()) {
            JSONObject row = (JSONObject) rows.get(0);
            if ("workday".equals(row.optString("holiday_type"))) return "workday";
            if (row.optInt("is_triple", 0) == 1) return "legal_triple";
            return "legal_single";
        }
        Calendar calendar = Calendar.getInstance(CHINA);
        calendar.setTime(day);
        int dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK);
        return dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY ? "non_legal" : "workday";
    }

    public void updateActual(String day, JSONObject body, String operator) throws Exception {
        logger.info("duty updateActual start, day={}, groupCode={}, operator={}", day, body.optString("groupId"), operator);
        String groupCode = body.optString("groupId");
        JSONArray actual = body.optJSONArray("actualPeople");
        if (actual == null) actual = new JSONArray();
        JSONArray oldRows = dao.queryJson("select actual_people_json,day_type from duty_schedule where duty_date=? and group_code=?", new Object[]{day, groupCode});
        JSONObject old = oldRows.isEmpty() ? new JSONObject() : (JSONObject) oldRows.get(0);
        if (!oldRows.isEmpty() && samePeopleInOrder(parsePeople(old.optString("actual_people_json", "[]")), actual)) {
            logger.info("duty updateActual skipped unchanged people, day={}, groupCode={}, people={}", day, groupCode, actual);
            return;
        }
        if (oldRows.isEmpty()) {
            String dayType = dayType(parseDate(day));
            old.put("day_type", dayType);
            old.put("actual_people_json", "[]");
        }
        String changeId = "chg_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String now = nowDateTime();
        if (oldRows.isEmpty()) {
            dao.execute("insert into duty_schedule(duty_date,group_code,day_type,planned_people_json,actual_people_json,swap_flag,is_changed,change_id,remark,generated_at,updated_at) values(?,?,?,?,?,?,?,?,?,?,?)", new Object[]{day, groupCode, old.optString("day_type"), "[]", actual.toString(), 1, 1, changeId, "manual modify", now, now});
        } else {
            dao.execute("update duty_schedule set actual_people_json=?,swap_flag=1,is_changed=1,change_id=?,updated_at=? where duty_date=? and group_code=?", new Object[]{actual.toString(), changeId, now, day, groupCode});
        }
        dao.execute("insert into duty_change_log(change_id,duty_date,group_code,day_type,change_time,original_people_json,changed_people_json,change_source,operator,remark) values(?,?,?,?,?,?,?,?,?,?)", new Object[]{changeId, day, groupCode, old.optString("day_type"), now, old.optString("actual_people_json"), actual.toString(), "manual", operator == null ? "ui" : operator, "manual modify"});
    }

    public void swapActual(JSONObject body, String operator) throws Exception {
        String sourceDate = body.optString("sourceDate");
        String targetDate = body.optString("targetDate");
        String groupCode = body.optString("groupId");
        logger.info("duty swapActual start, sourceDate={}, targetDate={}, groupCode={}, operator={}", sourceDate, targetDate, groupCode, operator);
        if (sourceDate.length() == 0 || targetDate.length() == 0 || groupCode.length() == 0) {
            throw new IllegalArgumentException("sourceDate, targetDate and groupId are required");
        }
        if (sourceDate.equals(targetDate)) return;
        JSONArray sourceRows = dao.queryJson("select actual_people_json from duty_schedule where duty_date=? and group_code=?", new Object[]{sourceDate, groupCode});
        if (sourceRows.isEmpty()) throw new IllegalArgumentException("source schedule not found");
        JSONArray targetRows = dao.queryJson("select actual_people_json from duty_schedule where duty_date=? and group_code=?", new Object[]{targetDate, groupCode});
        JSONArray sourcePeople = JSONArray.fromObject(((JSONObject) sourceRows.get(0)).optString("actual_people_json", "[]"));
        JSONArray targetPeople = targetRows.isEmpty() ? new JSONArray() : JSONArray.fromObject(((JSONObject) targetRows.get(0)).optString("actual_people_json", "[]"));
        JSONObject sourceUpdate = new JSONObject();
        sourceUpdate.put("groupId", groupCode);
        sourceUpdate.put("actualPeople", targetPeople);
        JSONObject targetUpdate = new JSONObject();
        targetUpdate.put("groupId", groupCode);
        targetUpdate.put("actualPeople", sourcePeople);
        updateActual(sourceDate, sourceUpdate, operator);
        updateActual(targetDate, targetUpdate, operator);
        logger.info("duty swapActual success, sourceDate={}, targetDate={}, groupCode={}, sourcePeople={}, targetPeople={}", sourceDate, targetDate, groupCode, sourcePeople, targetPeople);
    }
    private JSONArray randomizeLargeCustomerPeople(String groupCode, JSONArray people) {
        if (!"g2".equals(groupCode) || people == null || people.size() != 2) return people;
        List<String> names = new ArrayList<String>();
        for (Object person : people) names.add(String.valueOf(person));
        Collections.shuffle(names);
        JSONArray randomized = new JSONArray();
        randomized.addAll(names);
        logger.info("duty large customer people randomized, groupCode={}, people={}", groupCode, randomized);
        return randomized;
    }
    static boolean samePeopleInOrder(JSONArray left, JSONArray right) {
        if (left == right) return true;
        if (left == null || right == null || left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) {
            if (!String.valueOf(left.get(i)).equals(String.valueOf(right.get(i)))) return false;
        }
        return true;
    }
    public JSONArray changes(String day, String groupCode) throws Exception {
        logger.info("duty changes start, day={}, groupCode={}", day, groupCode);
        return dao.queryJson("select * from duty_change_log where duty_date=? and (?='' or group_code=?) order by id desc", new Object[]{day, groupCode == null ? "" : groupCode, groupCode == null ? "" : groupCode});
    }

    public void updateGroup(String groupCode, JSONObject body) throws Exception {
        logger.info("duty updateGroup start, groupCode={}, groupName={}", groupCode, body.optString("groupName"));
        dao.execute("update duty_group set group_name=?,enabled=?,sort_no=?,config_updated_at=current_timestamp where group_code=?", new Object[]{body.optString("groupName"), body.optInt("enabled", 1), body.optInt("sortNo", 0), groupCode});
    }

    public JSONObject notification() throws Exception {
        logger.info("duty notification start");
        JSONArray rows = dao.queryJson("select * from duty_notification_config where config_key='default'", null);
        return rows.isEmpty() ? new JSONObject() : (JSONObject) rows.get(0);
    }

    public void updateNotification(JSONObject body) throws Exception {
        logger.info("duty updateNotification start, enabled={}", body.optInt("enabled", 0));
        dao.execute("insert into duty_notification_config(config_key,enabled,webhook_url) values('default',?,?) on duplicate key update enabled=values(enabled),webhook_url=values(webhook_url)", new Object[]{body.optInt("enabled", 0), body.optString("webhookUrl")});
    }

    public void testNotification() throws Exception {
        logger.info("duty testNotification start");
        sendDutyNotification(false);
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "Asia/Shanghai")
    public void dailyNotification() {
        logger.info("duty dailyNotification triggered, timezone=Asia/Shanghai");
        try {
            sendDutyNotification(true);
        } catch (Exception e) {
            logger.error("duty dailyNotification failed", e);
        }
    }

    private void sendDutyNotification(boolean requireEnabled) throws Exception {
        JSONObject config = notification();
        if (requireEnabled && config.optInt("enabled", 0) != 1) {
            logger.info("duty dailyNotification skipped, notification disabled");
            return;
        }
        String webhook = config.optString("webhook_url");
        if (webhook == null || webhook.trim().isEmpty()) throw new IllegalArgumentException("webhookUrl is required");
        String today = todayInChina();
        JSONArray rows = schedule(today, today, null);
        JSONArray groupRows = dao.queryJson("select group_code,group_name from duty_group order by sort_no,id", null);
        Map<String, String> groupNames = new HashMap<String, String>();
        for (Object value : groupRows) {
            JSONObject group = (JSONObject) value;
            groupNames.put(group.optString("group_code"), group.optString("group_name"));
        }
        StringBuilder content = new StringBuilder("\u503c\u73ed\u901a\u77e5\n\n");
        content.append(today).append("\u503c\u73ed\u5982\u4e0b:\n");
        for (Object value : rows) {
            JSONObject row = (JSONObject) value;
            JSONArray people = JSONArray.fromObject(row.optString("actual_people_json", "[]"));
            if (people.isEmpty()) continue;
            String groupCode = row.optString("group_code");
            String groupName = groupNames.get(groupCode);
            if (groupName == null || groupName.trim().isEmpty()) groupName = groupCode;
            if ("\u5927\u5ba2\u6237\u7ec4".equals(groupName)) groupName = "\u5927\u5ba2\u6237";
            else if ("\u5de5\u5355\u7ec4".equals(groupName)) groupName = "\u5de5\u5355";
            StringBuilder peopleText = new StringBuilder();
            for (Object person : people) {
                if (peopleText.length() > 0) peopleText.append("/");
                peopleText.append(String.valueOf(person));
            }
            content.append(groupName).append(": ").append(peopleText).append("\n");
        }
        logger.info("duty notification content, today={}, content={}", today, content);
        com.mars.tools.WechatTool.sendWechatMessageToGroup(content.toString(), webhook);
    }
    public void deleteHoliday(String date) throws Exception {
        logger.info("duty deleteHoliday start, date={}", date);
        dao.execute("delete from duty_holiday where holiday_date=?", new Object[]{date});
    }
    public JSONArray monthStats(String month, String groupCode) throws Exception {
        logger.info("duty monthStats start, month={}, groupCode={}", month, groupCode);
        String start = month + "-01";
        Calendar calendar = Calendar.getInstance();
        calendar.setTime(parseDate(start));
        calendar.add(Calendar.MONTH, 1);
        calendar.add(Calendar.DATE, -1);
        return calculateStats(start, formatDate(calendar.getTime()), groupCode, false);
    }

    public JSONArray yearStats(String year, String groupCode) throws Exception {
        logger.info("duty yearStats start, year={}, groupCode={}", year, groupCode);
        return calculateStats(year + "-01-01", year + "-12-31", groupCode, true);
    }

    private JSONArray calculateStats(String start, String end, String groupCode, boolean tripleOnly) throws Exception {
        logger.info("duty stats calculate start, start={}, end={}, groupCode={}, tripleOnly={}", start, end, groupCode, tripleOnly);
        JSONArray rows = schedule(start, end, groupCode);
        logger.info("duty stats schedule rows={}, start={}, end={}, groupCode={}, tripleOnly={}", rows.size(), start, end, groupCode, tripleOnly);
        Map<String, JSONObject> stats = new TreeMap<String, JSONObject>();
        for (Object value : rows) {
            JSONObject row = (JSONObject) value;
            String type = row.optString("day_type");
            logger.info("duty stats row, rowIndex={}, rowId={}, dutyDate={}, groupCode={}, dayType={}, actualPeopleRaw={}", rows.indexOf(value), row.optString("id"), row.optString("duty_date"), row.optString("group_code"), type, row.optString("actual_people_json"));
            if ("leave".equals(row.optString("group_code"))) continue;
            if (tripleOnly && !"legal_triple".equals(type)) continue;
            if (!tripleOnly && "workday".equals(type)) continue;
            JSONArray people = JSONArray.fromObject(row.optString("actual_people_json", "[]"));
            int dutyCount = people.size() == 1 ? 2 : 1;
            logger.info("duty stats row accepted, rowIndex={}, dutyDate={}, groupCode={}, dayType={}, peopleCount={}, dutyCount={}", rows.indexOf(value), statDate(row), row.optString("group_code"), type, people.size(), dutyCount);
            for (Object person : people) {
                String name = String.valueOf(person);
                String group = row.optString("group_code");
                String key = group + "|" + name;
                JSONObject stat = stats.get(key);
                if (stat == null) {
                    stat = new JSONObject();
                    stat.put("name", name);
                    stat.put("groupCode", group);
                    if (tripleOnly) stat.put("tripleCount", 0);
                    else {
                        stat.put("weekendCount", 0);
                        stat.put("holidayCount", 0);
                        stat.put("tripleCount", 0);
                    }
                    stats.put(key, stat);
                }
                String dutyDate = statDate(row);
                logger.info("duty stats person, dutyDate={}, groupCode={}, name={}, dayType={}, dutyCount={}, tripleOnly={}", dutyDate, group, name, type, dutyCount, tripleOnly);
                if (tripleOnly || "legal_triple".equals(type)) {
                    stat.put("tripleCount", stat.optInt("tripleCount") + dutyCount);
                    appendStatDate(stat, "tripleDates", dutyDate, dutyCount);
                } else if ("non_legal".equals(type)) {
                    stat.put("weekendCount", stat.optInt("weekendCount") + dutyCount);
                    appendStatDate(stat, "weekendDates", dutyDate, dutyCount);
                } else if ("legal_single".equals(type)) {
                    stat.put("holidayCount", stat.optInt("holidayCount") + dutyCount);
                    appendStatDate(stat, "holidayDates", dutyDate, dutyCount);
                }
            }
        }
        JSONArray result = new JSONArray();
        result.addAll(stats.values());
        return result;
    }

    private String statDate(JSONObject row) {
        Object value = row.get("duty_date");
        if (value == null || String.valueOf(value).length() == 0) value = row.get("date");
        if (value == null || String.valueOf(value).length() == 0) value = row.get("dutyDate");
        String date = value == null ? "" : String.valueOf(value);
        logger.info("duty stats date resolved, dutyDate={}, date={}, dutyDateCamel={}, resolved={}", row.optString("duty_date"), row.optString("date"), row.optString("dutyDate"), date);
        return date;
    }

    private void appendStatDate(JSONObject stat, String field, String date, int dutyCount) {
        if (date == null || date.length() == 0) {
            logger.warn("duty stats date append skipped, field={}, dutyCount={}, date={}", field, dutyCount, date);
            return;
        }
        JSONArray dates = stat.optJSONArray(field);
        if (dates == null) dates = new JSONArray();
        String displayDate = dutyCount == 2 ? date + " x2" : date;
        dates.add(displayDate);
        stat.put(field, dates);
        logger.info("duty stats date appended, field={}, date={}, dutyCount={}, dates={}, statDates={}", field, displayDate, dutyCount, dates, stat.optJSONArray(field));
    }
}
