package com.mars.duty.controller;

import com.mars.duty.service.DutyService;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;

@RestController
public class DutyController {
    private static final Logger logger = LoggerFactory.getLogger(DutyController.class);

    @Autowired
    private DutyService service;

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/groups", produces = "application/json;charset=UTF-8")
    public String groups() {
        logger.info("duty api groups request");
        try { return service.groups().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/group/create", produces = "application/json;charset=UTF-8")
    public String createGroup(@RequestBody String body) {
        logger.info("duty api createGroup request");
        try { JSONObject result = ok(); result.put("id", service.createGroup(JSONObject.fromObject(body))); return result.toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/group/delete", produces = "application/json;charset=UTF-8")
    public String deleteGroup(String groupCode) {
        logger.info("duty api deleteGroup request, groupCode={}", groupCode);
        try { service.deleteGroup(groupCode); return ok().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/group/update", produces = "application/json;charset=UTF-8")
    public String updateGroup(String groupCode, @RequestBody String body) {
        logger.info("duty api updateGroup request, groupCode={}", groupCode);
        try { service.updateGroup(groupCode, JSONObject.fromObject(body)); return ok().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/people", produces = "application/json;charset=UTF-8")
    public String people(String groupCode) {
        logger.info("duty api people request, groupCode={}", groupCode);
        try { return service.people(groupCode).toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/person/create", produces = "application/json;charset=UTF-8")
    public String createPerson(@RequestBody String body) {
        logger.info("duty api createPerson request");
        try { JSONObject result = ok(); result.put("id", service.createPerson(JSONObject.fromObject(body))); return result.toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/person/update", produces = "application/json;charset=UTF-8")
    public String updatePerson(@RequestBody String body) {
        logger.info("duty api updatePerson request");
        try { JSONObject json = JSONObject.fromObject(body); service.updatePerson(json.optLong("id"), json); return ok().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/person/delete", produces = "application/json;charset=UTF-8")
    public String deletePerson(@RequestBody String body) {
        logger.info("duty api deletePerson request");
        try { service.deletePerson(JSONObject.fromObject(body).optLong("id")); return ok().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/rules", produces = "application/json;charset=UTF-8")
    public String rules(String groupCode) {
        logger.info("duty api rules request, groupCode={}", groupCode);
        try { return service.rules(groupCode == null ? "g1" : groupCode).toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/rules/update", produces = "application/json;charset=UTF-8")
    public String updateRules(@RequestBody String body) {
        logger.info("duty api updateRules request");
        try { service.updateRules(JSONObject.fromObject(body)); return ok().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/holidays", produces = "application/json;charset=UTF-8")
    public String holidays() {
        logger.info("duty api holidays request");
        try { return service.holidays().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/holidays/update", produces = "application/json;charset=UTF-8")
    public String updateHoliday(@RequestBody String body) {
        logger.info("duty api updateHoliday request");
        try { service.replaceHoliday(JSONObject.fromObject(body)); return ok().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/holidays/delete", produces = "application/json;charset=UTF-8")
    public String deleteHoliday(String date) {
        logger.info("duty api deleteHoliday request, date={}", date);
        try { service.deleteHoliday(date); return ok().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/notification", produces = "application/json;charset=UTF-8")
    public String notification() {
        logger.info("duty api notification request");
        try { return service.notification().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/notification/update", produces = "application/json;charset=UTF-8")
    public String updateNotification(@RequestBody String body) {
        logger.info("duty api updateNotification request");
        try { service.updateNotification(JSONObject.fromObject(body)); return ok().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/notification/test", produces = "application/json;charset=UTF-8")
    public String testNotification() {
        logger.info("duty api testNotification request");
        try { service.testNotification(); return ok().toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/schedule/generate", produces = "application/json;charset=UTF-8")
    public String generate(@RequestBody String body) {
        logger.info("duty api generate request");
        try { return service.generate(JSONObject.fromObject(body), false).toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/schedule/regenerate", produces = "application/json;charset=UTF-8")
    public String regenerate(@RequestBody String body) {
        logger.info("duty api regenerate request");
        try { return service.generate(JSONObject.fromObject(body), true).toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/schedule/import", produces = "application/json;charset=UTF-8")
    public String importSchedule(@RequestBody String body) {
        logger.info("duty api importSchedule request");
        try { JSONObject result = ok(); result.put("count", service.importSchedule(JSONObject.fromObject(body))); return result.toString(); } catch (Exception e) { return error(e); }
    }
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/schedule", produces = "application/json;charset=UTF-8")
    public String schedule(String startDate, String endDate, String groupCode) {
        logger.info("duty api schedule request, startDate={}, endDate={}, groupCode={}", startDate, endDate, groupCode);
        try { return service.schedule(startDate, endDate, groupCode).toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/schedule/updateActual", produces = "application/json;charset=UTF-8")
    public String updateActual(@RequestBody byte[] bodyBytes, HttpServletRequest request) {
        logger.info("duty api updateActual request");
        try {
            String body = new String(bodyBytes, "UTF-8");
            JSONObject json = JSONObject.fromObject(body);
            service.updateActual(json.optString("date"), json, request.getRemoteUser());
            return ok().toString();
        } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/schedule/swapActual", produces = "application/json;charset=UTF-8")
    public String swapActual(@RequestBody String body, HttpServletRequest request) {
        logger.info("duty api swapActual request");
        try { service.swapActual(JSONObject.fromObject(body), request.getRemoteUser()); return ok().toString(); } catch (Exception e) { return error(e); }
    }
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/schedule/changes", produces = "application/json;charset=UTF-8")
    public String changes(String date, String groupCode) {
        logger.info("duty api changes request, date={}, groupCode={}", date, groupCode);
        try { return service.changes(date, groupCode).toString(); } catch (Exception e) { return error(e); }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/stats/year", produces = "application/json;charset=UTF-8")
    public String yearStats(String year, String groupCode) {
        logger.info("duty api yearStats request, year={}, groupCode={}", year, groupCode);
        try { return service.yearStats(year, groupCode).toString(); } catch (Exception e) { return error(e); }
    }
    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/duty/stats/month", produces = "application/json;charset=UTF-8")
    public String monthStats(String month, String groupCode) {
        logger.info("duty api monthStats request, month={}, groupCode={}", month, groupCode);
        try { return service.monthStats(month, groupCode).toString(); } catch (Exception e) { return error(e); }
    }

    private JSONObject ok() {
        JSONObject result = new JSONObject();
        result.put("ok", true);
        return result;
    }

    private String error(Exception e) {
        logger.error("duty module request failed", e);
        Throwable cause = e;
        while (cause.getCause() != null && cause != cause.getCause()) cause = cause.getCause();
        JSONObject result = new JSONObject();
        result.put("ok", false);
        result.put("msg", cause.getMessage() == null ? cause.getClass().getName() : cause.getMessage());
        return result.toString();
    }
}
