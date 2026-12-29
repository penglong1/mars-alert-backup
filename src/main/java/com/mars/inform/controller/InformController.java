package com.mars.inform.controller;

import com.mars.qq.dao.QqGroupDao;
import com.mars.inform.dao.InformDao;
import com.mars.inform.dao.InformLabelDao;
import com.mars.inform.dao.InformLabelGroupDao;
import com.mars.inform.dao.InformTaskDao;
import com.mars.inform.entity.Inform;
import com.mars.inform.entity.InformLabel;
import com.mars.inform.entity.InformLabelGroup;
import com.mars.inform.entity.InformTask;
import net.sf.json.JSONArray;
import net.sf.json.JSONObject;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
public class InformController {
    protected final org.slf4j.Logger logger = LoggerFactory.getLogger(this.getClass());

    @Autowired
    private QqGroupDao qqGroupDao;

    @Autowired
    private InformDao informDao;

    @Autowired
    private InformLabelDao informLabelDao;

    @Autowired
    private InformLabelGroupDao informLabelGroupDao;

    @Autowired
    private InformTaskDao informTaskDao;

    @Autowired
    private com.mars.inform.service.InformSendService informSendService;

    /**
     * 从 qq_groups 实时查询群名映射
     */
    private Map<String, String> getGroupNameMap(Set<String> qqs) throws Exception {
        Map<String, String> map = new HashMap<String, String>();
        if (qqs == null || qqs.isEmpty()) return map;
        return qqGroupDao.getGroupNamesByQqs(new ArrayList<String>(qqs));
    }

    // ========== 群组查询（供前端选择器使用） ==========

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/groups", produces = "application/json;charset=UTF-8")
    public String getGroups(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                             HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/groups] in");
        try {
            List<Map<String, Object>> groups = qqGroupDao.getAllGroups();
            JSONArray arr = new JSONArray();
            for (Map<String, Object> g : groups) {
                JSONObject jo = new JSONObject();
                jo.put("id", g.get("qq"));
                jo.put("name", g.get("name"));
                arr.add(jo);
            }
            JSONObject ret = new JSONObject();
            ret.put("data", arr);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/groups] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/groups/search", produces = "application/json;charset=UTF-8")
    public String searchGroups(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/groups/search] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            String keyword = bodyJson != null ? bodyJson.optString("keyword", "") : "";
            if (keyword.isEmpty()) {
                return JSONObject.fromObject("{data:[]}").toString();
            }
            List<Map<String, Object>> groups = qqGroupDao.searchGroups(keyword);
            JSONArray arr = new JSONArray();
            for (Map<String, Object> g : groups) {
                JSONObject jo = new JSONObject();
                jo.put("id", g.get("qq"));
                jo.put("name", g.get("name"));
                arr.add(jo);
            }
            JSONObject ret = new JSONObject();
            ret.put("data", arr);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/groups/search] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    // ========== 通知 ==========

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/list", produces = "application/json;charset=UTF-8")
    public String getInformList(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/list] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            int page = bodyJson != null ? bodyJson.optInt("page", 1) : 1;
            int pageSize = bodyJson != null ? bodyJson.optInt("pageSize", 15) : 15;
            if (page <= 0) page = 1;

            List<Inform> list = informDao.getInformList((page - 1) * pageSize, pageSize);
            int total = informDao.getInformCount();

            JSONArray dataArray = new JSONArray();
            for (Inform inform : list) {
                JSONObject jo = JSONObject.fromObject(inform);
                int[] progress = informTaskDao.getTaskProgress(inform.getId());
                jo.put("taskTotal", progress[0]);
                jo.put("taskDone", progress[1]);

                // 从 inform_task 查出群组ID，实时查询群名
                List<InformTask> tasks = informTaskDao.getTasksByInformId(inform.getId());
                Set<String> qqs = new HashSet<String>();
                for (InformTask t : tasks) {
                    qqs.add(t.getGroupId());
                }
                Map<String, String> nameMap = getGroupNameMap(qqs);
                List<String> targetNames = new ArrayList<String>();
                for (InformTask t : tasks) {
                    String name = nameMap.get(t.getGroupId());
                    targetNames.add(name != null ? name : t.getGroupId());
                }
                jo.put("targetName", String.join(", ", targetNames));

                dataArray.add(jo);
            }

            JSONObject ret = new JSONObject();
            ret.put("data", dataArray);
            ret.put("total", total);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/list] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/create", produces = "application/json;charset=UTF-8")
    public String createInform(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/create] in");
        logger.info("[api/mars_alert/inform/create] body:" + body);
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            String content = bodyJson.getString("content");
            String targetType = bodyJson.getString("targetType"); // group / label
            String createBy = bodyJson.optString("createBy", "");

            // 1. 创建通知
            int informId = informDao.createInform(content, createBy);
            if (informId == -1) {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            // 2. 解析目标群组，创建任务
            List<String> groupIds = new ArrayList<String>();

            if ("group".equals(targetType)) {
                JSONArray groupIdArr = bodyJson.getJSONArray("groupIds");
                for (int i = 0; i < groupIdArr.size(); i++) {
                    groupIds.add(groupIdArr.getString(i));
                }
            } else if ("label".equals(targetType)) {
                int labelId = Integer.parseInt(bodyJson.getString("targetId"));
                List<InformLabelGroup> mappings = informLabelGroupDao.getGroupsByLabelId(labelId);
                for (InformLabelGroup m : mappings) {
                    groupIds.add(m.getGroupId());
                }
            }

            // 3. 创建任务
            for (String gid : groupIds) {
                informTaskDao.createTask(informId, gid);
            }

            return JSONObject.fromObject("{msg:'success'}").toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/create] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/delete/**", produces = "application/json;charset=UTF-8")
    public String deleteInform(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/delete] in");
        try {
            String uri = request.getRequestURI();
            int id = Integer.parseInt(uri.substring(uri.lastIndexOf("/") + 1));

            informTaskDao.deleteByInformId(id);
            if (informDao.deleteInform(id) != -1) {
                return JSONObject.fromObject("{msg:'success'}").toString();
            } else {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/delete] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    // ========== 通知进度 ==========

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/progress", produces = "application/json;charset=UTF-8")
    public String getProgress(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/progress] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            int informId = bodyJson != null ? bodyJson.getInt("informId") : 0;

            int[] progress = informTaskDao.getTaskProgress(informId);
            JSONObject ret = new JSONObject();
            ret.put("total", progress[0]);
            ret.put("done", progress[1]);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/progress] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    // ========== 开始发送通知 ==========

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/start", produces = "application/json;charset=UTF-8")
    public String startSend(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                             HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/start] in");
        logger.info("[api/mars_alert/inform/start] body:" + body);
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
            int informId = bodyJson.getInt("informId");
            String content = bodyJson.getString("content");

            informSendService.startSend(informId, content);
            return JSONObject.fromObject("{msg:'success'}").toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/start] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    // ========== 标签 ==========

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/label/list", produces = "application/json;charset=UTF-8")
    public String getLabelList(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/label/list] in");
        try {
            List<InformLabel> list = informLabelDao.getLabelList();
            JSONArray dataArray = JSONArray.fromObject(list);
            JSONObject ret = new JSONObject();
            ret.put("data", dataArray);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/label/list] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/label/create", produces = "application/json;charset=UTF-8")
    public String createLabel(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/label/create] in");
        logger.info("[api/mars_alert/inform/label/create] body:" + body);
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            String label = bodyJson.getString("label");
            String createBy = bodyJson.optString("createBy", "");

            if (informLabelDao.createLabel(label, createBy) != -1) {
                return JSONObject.fromObject("{msg:'success'}").toString();
            } else {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/label/create] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/label/delete/**", produces = "application/json;charset=UTF-8")
    public String deleteLabel(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                               HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/label/delete] in");
        try {
            String uri = request.getRequestURI();
            int id = Integer.parseInt(uri.substring(uri.lastIndexOf("/") + 1));

            informLabelGroupDao.deleteByLabelId(id);
            if (informLabelDao.deleteLabel(id) != -1) {
                return JSONObject.fromObject("{msg:'success'}").toString();
            } else {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/label/delete] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    // ========== 标签群组映射 ==========

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/labelGroup/list", produces = "application/json;charset=UTF-8")
    public String getLabelGroups(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                  HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/labelGroup/list] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            int labelId = bodyJson != null ? bodyJson.getInt("labelId") : 0;

            List<InformLabelGroup> list = informLabelGroupDao.getGroupsByLabelId(labelId);

            // 批量实时查询群名
            Set<String> qqs = new HashSet<String>();
            for (InformLabelGroup g : list) {
                qqs.add(g.getGroupId());
            }
            Map<String, String> nameMap = getGroupNameMap(qqs);

            JSONArray dataArray = new JSONArray();
            for (InformLabelGroup g : list) {
                JSONObject jo = JSONObject.fromObject(g);
                String name = nameMap.get(g.getGroupId());
                jo.put("groupName", name != null ? name : g.getGroupId());
                dataArray.add(jo);
            }

            JSONObject ret = new JSONObject();
            ret.put("data", dataArray);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/labelGroup/list] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/labelGroup/create", produces = "application/json;charset=UTF-8")
    public String createLabelGroup(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                    HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/labelGroup/create] in");
        logger.info("[api/mars_alert/inform/labelGroup/create] body:" + body);
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            int labelId = bodyJson.getInt("labelId");
            JSONArray groupIds = bodyJson.getJSONArray("groupIds");
            String createBy = bodyJson.optString("createBy", "");

            for (int i = 0; i < groupIds.size(); i++) {
                informLabelGroupDao.createLabelGroup(labelId, groupIds.getString(i), createBy);
            }
            return JSONObject.fromObject("{msg:'success'}").toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/labelGroup/create] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/labelGroup/delete/**", produces = "application/json;charset=UTF-8")
    public String deleteLabelGroup(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                    HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/labelGroup/delete] in");
        try {
            String uri = request.getRequestURI();
            int id = Integer.parseInt(uri.substring(uri.lastIndexOf("/") + 1));

            if (informLabelGroupDao.deleteById(id) != -1) {
                return JSONObject.fromObject("{msg:'success'}").toString();
            } else {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/labelGroup/delete] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    // ========== 通知任务 ==========

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/task/list", produces = "application/json;charset=UTF-8")
    public String getTasks(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                            HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/task/list] in");
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            int informId = bodyJson != null ? bodyJson.getInt("informId") : 0;

            List<InformTask> tasks = informTaskDao.getTasksByInformId(informId);

            // 批量实时查询群名
            Set<String> qqs = new HashSet<String>();
            for (InformTask t : tasks) {
                qqs.add(t.getGroupId());
            }
            Map<String, String> nameMap = getGroupNameMap(qqs);

            JSONArray dataArray = new JSONArray();
            for (InformTask t : tasks) {
                JSONObject jo = JSONObject.fromObject(t);
                String name = nameMap.get(t.getGroupId());
                jo.put("groupName", name != null ? name : t.getGroupId());
                dataArray.add(jo);
            }

            JSONObject ret = new JSONObject();
            ret.put("data", dataArray);
            return ret.toString();
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/task/list] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }

    @CrossOrigin
    @RequestMapping(value = "api/mars_alert/inform/task/updateStatus", produces = "application/json;charset=UTF-8")
    public String updateTaskStatus(String cmd, @RequestBody(required = false) String body, HttpServletRequest request,
                                    HttpServletResponse response) {
        logger.info("[api/mars_alert/inform/task/updateStatus] in");
        logger.info("[api/mars_alert/inform/task/updateStatus] body:" + body);
        try {
            JSONObject bodyJson = JSONObject.fromObject(body);
            if (bodyJson == null) {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }

            int id = bodyJson.getInt("id");
            int status = bodyJson.getInt("status");

            if (informTaskDao.updateStatus(id, status) != -1) {
                return JSONObject.fromObject("{msg:'success'}").toString();
            } else {
                return JSONObject.fromObject("{msg:'err'}").toString();
            }
        } catch (Exception e) {
            logger.error("[api/mars_alert/inform/task/updateStatus] err");
            e.printStackTrace();
            return JSONObject.fromObject("{msg:'err'}").toString();
        }
    }
}