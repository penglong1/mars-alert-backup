package com.mars.qq.service;

import com.mars.qq.dao.QqGroupDao;
import net.sf.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class BatchSendMessageServiceTest {
    @Test
    public void planKeepsListedGroupsAndLooksUpOnlyMissingUids() throws Exception {
        JSONObject contacts = JSONObject.fromObject("{"
                + "\"groups\":["
                + "{\"group_no\":\"R:100\",\"uid\":[\"11\"],\"nickname\":[\"张三\"]},"
                + "{\"group_no\":\"200\",\"uid\":[\"22\"],\"nickname\":[]}"
                + "]}");
        FakeDao dao = new FakeDao();
        dao.groups.put("33", Arrays.asList(row("R:100"), row("300")));

        BatchSendMessageService.Plan plan = BatchSendMessageService.planTargets(
                contacts, Arrays.asList("11", "33"), dao);
        List<BatchSendMessageService.GroupTarget> targets = plan.targets;

        assertEquals(3, targets.size());
        assertEquals("R:100", targets.get(0).groupId);
        assertEquals(Arrays.asList("张三"), targets.get(0).mentions);
        assertEquals("R:200", targets.get(1).groupId);
        assertEquals("R:300", targets.get(2).groupId);
        assertTrue(targets.get(2).mentions.isEmpty());
        assertEquals(Arrays.asList("33"), dao.lookedUp);
        assertEquals(Arrays.asList("33"), plan.lookupUids);
    }

    @Test
    public void listedGroupsSendEvenWithoutUidAndBothMissingUidsAreLookedUp() throws Exception {
        JSONObject contacts = JSONObject.fromObject("{"
                + "\"groups\":["
                + "{\"group_no\":\"R:100\",\"uid\":[],\"nickname\":[]},"
                + "{\"group_no\":\"200\",\"uid\":[\"0\"],\"nickname\":[\"\"]}"
                + "]}");
        FakeDao dao = new FakeDao();
        dao.groups.put("33", Arrays.asList(row("R:100"), row("300")));
        dao.groups.put("44", Arrays.asList(row("400"), row("200")));

        BatchSendMessageService.Plan plan = BatchSendMessageService.planTargets(
                contacts, Arrays.asList("33", "44"), dao);

        assertEquals(4, plan.targets.size());
        assertEquals("R:100", plan.targets.get(0).groupId);
        assertEquals("R:200", plan.targets.get(1).groupId);
        assertEquals("R:300", plan.targets.get(2).groupId);
        assertEquals("R:400", plan.targets.get(3).groupId);
        assertTrue(plan.targets.get(0).mentions.isEmpty());
        assertEquals(Arrays.asList("33", "44"), dao.lookedUp);
        assertTrue(plan.coveredUids.isEmpty());
    }

    @Test
    public void webhookPlatformFollowsHost() {
        assertEquals("feishu", BatchSendMessageService.webhookPlatform("https://open.feishu.cn/open-apis/bot/v2/hook/x"));
        assertEquals("dingtalk", BatchSendMessageService.webhookPlatform("https://oapi.dingtalk.com/robot/send?access_token=x"));
        assertEquals("kim", BatchSendMessageService.webhookPlatform("https://kim-robot.kwaitalk.com/api/robot/send?key=x"));
        assertEquals("", BatchSendMessageService.webhookPlatform("https://example.com/hook"));
        JSONObject feishu = BatchSendMessageService.webhookPayload("feishu", "hi");
        assertEquals("text", feishu.getString("msg_type"));
        JSONObject ding = BatchSendMessageService.webhookPayload("dingtalk", "hi");
        assertEquals("text", ding.getString("msgtype"));
        JSONObject kim = BatchSendMessageService.webhookPayload("kim", "hi");
        assertEquals("hi", kim.getJSONObject("text").getString("content"));
        assertEquals("R:123456789", BatchSendMessageService.toLocalGroupId("123456789"));
        assertEquals("R:123456789", BatchSendMessageService.toLocalGroupId("R:123456789"));
        assertEquals("", BatchSendMessageService.toLocalGroupId("abc@chatroom"));
    }

    @Test
    public void audienceUsesSpecifiedName() {
        String configured = "https://ts.qiniu.io/api/middle-platform-contacts";
        assertEquals("", BatchSendMessageService.resolveAudience("updatemodel", null));
        assertEquals("内部测试", BatchSendMessageService.resolveAudience("updatemodel", " 内部测试 "));
        assertEquals("ka", BatchSendMessageService.resolveAudience("updatemodeltoka", null));
        assertEquals("ka", BatchSendMessageService.resolveAudience("updatemodeltoka", "内部测试"));
        assertEquals("", BatchSendMessageService.validateRequest("通知", "updatemodeltoka", "内部测试", Arrays.asList("123")));
        assertEquals("", BatchSendMessageService.validateRequest("通知", "updatemodel", "", Arrays.asList("123")));
        assertEquals("", BatchSendMessageService.validateRequest("通知", "updatemodel", "内部测试", new ArrayList<String>()));
        assertEquals("", BatchSendMessageService.validateRequest("通知", "updatemodel", "xxxxx", Arrays.asList("123")));
        assertEquals("xxxxx", BatchSendMessageService.resolveAudience("updatemodel", "xxxxx"));
        assertEquals("", BatchSendMessageService.validateRequest("通知", "updatemodeltoka", "", Arrays.asList("123")));
        assertEquals("uids 不能为空", BatchSendMessageService.validateRequest("通知", "updatemodeltoka", "", new ArrayList<String>()));
        assertEquals("https://ts.qiniu.io/api/middle-platform-contacts?name=ka",
                BatchSendMessageService.contactsUrl(configured, "ka"));
        assertEquals("https://ts.qiniu.io/api/middle-platform-contacts?name=%E5%86%85%E9%83%A8%E6%B5%8B%E8%AF%95",
                BatchSendMessageService.contactsUrl(configured, "内部测试"));
    }

    @Test
    public void emptyUidsStillSendsListedGroups() throws Exception {
        JSONObject contacts = JSONObject.fromObject("{"
                + "\"groups\":["
                + "{\"group_no\":\"R:100\",\"uid\":[\"11\"],\"nickname\":[]}"
                + "]}");
        FakeDao dao = new FakeDao();
        BatchSendMessageService.Plan plan = BatchSendMessageService.planTargets(
                contacts, new ArrayList<String>(), dao);
        assertEquals(1, plan.targets.size());
        assertEquals("R:100", plan.targets.get(0).groupId);
        assertTrue(dao.lookedUp.isEmpty());
    }

    @Test
    public void gapIsWithinMilliseconds() {
        for (int i = 0; i < 40; i++) {
            int gap = BatchSendMessageService.nextGapMs();
            assertTrue(gap >= 1000 && gap <= 3000);
        }
    }

    private static Map<String, Object> row(String groupNumber) {
        Map<String, Object> row = new HashMap<String, Object>();
        row.put("group_number", groupNumber);
        return row;
    }

    private static final class FakeDao extends QqGroupDao {
        final Map<String, List<Map<String, Object>>> groups = new HashMap<String, List<Map<String, Object>>>();
        final List<String> lookedUp = new ArrayList<String>();

        @Override
        public List<Map<String, Object>> getExternalGroupsByUid(String uid) {
            lookedUp.add(uid);
            List<Map<String, Object>> found = groups.get(uid);
            return found == null ? new ArrayList<Map<String, Object>>() : found;
        }
    }
}
