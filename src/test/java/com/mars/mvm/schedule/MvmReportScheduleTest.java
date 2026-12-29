package com.mars.mvm.schedule;

import com.mars.mvm.dao.MvmReportConfigDao;
import com.mars.mvm.entity.MvmReportConfig;
import com.mars.mvm.service.MvmReportService;
import junit.framework.TestCase;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MvmReportScheduleTest extends TestCase {
    public void testEveryDueReportIsVisitedAndFailuresAreIsolated() throws Exception {
        MvmReportSchedule schedule = new MvmReportSchedule();
        MemoryDao dao = new MemoryDao();
        RecordingSender sender = new RecordingSender();
        inject(schedule, "configDao", dao);
        inject(schedule, "reportService", sender);
        ZonedDateTime now = ZonedDateTime.parse("2026-12-17T01:00:00Z");

        schedule.sendDueReports(now);
        assertEquals(Arrays.asList(1, 2, 3, 4), sender.ids);
        assertEquals(LocalDate.parse("2026-12-16"), sender.reportDate);
        assertEquals("09:00", dao.lastTime);
    }

    private void inject(Object object, String name, Object value) throws Exception {
        Field field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        field.set(object, value);
    }

    private static class MemoryDao extends MvmReportConfigDao {
        private Set<Integer> claimed = new HashSet<Integer>();
        private List<Integer> released = new ArrayList<Integer>();
        private String lastTime;
        public List<MvmReportConfig> listDue(String time) {
            lastTime = time;
            List<MvmReportConfig> reports = new ArrayList<MvmReportConfig>();
            for (int id = 1; id <= 4; id++) {
                MvmReportConfig config = new MvmReportConfig();
                config.setId(id); config.setUid("same-uid"); config.setEnabled(true);
                config.setWebhooks(Arrays.asList("https://example.com/report/" + id));
                reports.add(config);
            }
            return reports;
        }
        public boolean claimForDate(int id, String time, String date) { return claimed.add(id); }
        public void releaseForDate(int id, String date) { released.add(id); claimed.remove(id); }
    }

    private static class RecordingSender extends MvmReportService {
        private List<Integer> ids = new ArrayList<Integer>();
        private LocalDate reportDate;
        public boolean send(MvmReportConfig config, LocalDate date) {
            ids.add(config.getId()); reportDate = date;
            if (config.getId() == 1) throw new RuntimeException("send failed");
            return config.getId() != 2;
        }
    }
}
