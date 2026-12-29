package com.mars.mvm.controller;

import com.mars.mvm.dao.MvmReportRecordDao;
import net.sf.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Arrays;

@RestController
public class MvmReportRecordController {
    @Autowired private MvmReportRecordDao dao;

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/mvm/report-records", method = RequestMethod.GET, produces = "application/json;charset=UTF-8")
    public String list(@RequestParam(defaultValue = "") String uid,
                       @RequestParam(defaultValue = "") String status,
                       @RequestParam(required = false) String report_id,
                       @RequestParam(defaultValue = "1") int page,
                       @RequestParam(defaultValue = "20") int page_size) {
        JSONObject result = new JSONObject();
        try {
            if (page < 1 || page_size < 1 || page_size > 100) throw new IllegalArgumentException("分页参数无效，page_size须为1至100");
            uid = uid.trim(); status = status.trim();
            if (uid.length() > 32) throw new IllegalArgumentException("uid长度不能超过32");
            if (!Arrays.asList("", "running", "success", "failed").contains(status)) throw new IllegalArgumentException("status必须为running、success或failed");
            Integer reportId = null;
            if (report_id != null && report_id.trim().length() > 0) {
                if (!report_id.matches("[1-9][0-9]*")) throw new IllegalArgumentException("report_id必须为正整数");
                try { reportId = Integer.valueOf(report_id); }
                catch (NumberFormatException e) { throw new IllegalArgumentException("report_id超出范围"); }
            }
            result.put("data", dao.list(uid, status, reportId, page, page_size)); result.put("ok", true);
        } catch (Exception e) { result.put("ok", false); result.put("message", e.getMessage()); }
        return result.toString();
    }
}
