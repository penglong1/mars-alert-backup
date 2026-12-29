package com.mars.mvm.entity;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MvmReportConfig {
    public static final List<String> SUPPORTED_TAGS = Arrays.asList(
            "ttft-avg", "ttft-p95", "tpm", "tps", "rpm", "err_code", "200_rate", "hit_rate"
    );

    private int id;
    private String uid = "";
    private List<String> webhooks = new ArrayList<String>();
    private List<String> tags = new ArrayList<String>(SUPPORTED_TAGS);
    private boolean extend;
    private String time = "09:00";
    private int topn = 5;
    private boolean enabled;
    private String lastSentDate;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }
    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid == null ? "" : uid; }
    public List<String> getWebhooks() { return webhooks; }
    public void setWebhooks(List<String> webhooks) { this.webhooks = webhooks == null ? new ArrayList<String>() : webhooks; }
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags == null ? new ArrayList<String>() : tags; }
    public boolean isExtend() { return extend; }
    public void setExtend(boolean extend) { this.extend = extend; }
    public String getTime() { return time; }
    public void setTime(String time) { this.time = time == null ? "09:00" : time; }
    public int getTopn() { return topn; }
    public void setTopn(int topn) { this.topn = topn; }
    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getLastSentDate() { return lastSentDate; }
    public void setLastSentDate(String lastSentDate) { this.lastSentDate = lastSentDate; }
}
