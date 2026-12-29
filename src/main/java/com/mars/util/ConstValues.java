package com.mars.util;

import com.mars.alarm.dao.CdnProviderDao;
import com.mars.alarm.entity.CdnProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ConstValues {

    // 将 map 声明为 final，表示它引用的对象不可改变，但对象本身可以修改（即可以添加键值对）。
    // 这里显式指定泛型类型为 <String, String>
    public final Map<String, String> providerNameMap = new HashMap<String, String>();

    // 这是构造函数，用于在创建类实例时初始化数据。
    public ConstValues() {
        initCdnProvider();
    }

    // 初始化 providerNameMap 数据
    private void initCdnProvider() {
        providerNameMap.put("alcmcc", "阿里云 - 主账号");
        providerNameMap.put("aliai", "阿里云 - AI");
        providerNameMap.put("alidcdn", "阿里云 - 全站加速");
        providerNameMap.put("alidcdn1", "阿里云 - 全站加速 1");
        providerNameMap.put("aliyun", "阿里云");
        providerNameMap.put("baidu", "百度");
        providerNameMap.put("baidu2", "百度 - 贰");
        providerNameMap.put("baiduvip", "百度 - 大客户");
        providerNameMap.put("baiduvip2", "百度 - 大客户 2");
        providerNameMap.put("dpco", "腾讯 - DPCO");
        providerNameMap.put("dpco2", "腾讯 - DPCO2");
        providerNameMap.put("tencent", "腾讯");
        providerNameMap.put("tencentchch", "腾讯 - CHCH");
        providerNameMap.put("tencentcmcc", "腾讯 - 移动");
        providerNameMap.put("chinamobilegzh", "华为云 - 中国移动");
        providerNameMap.put("huawei2", "华为云 - 贰");
        providerNameMap.put("huaweicloud", "华为云");
        providerNameMap.put("huaweicloudaqh", "华为云 - AQH");
        providerNameMap.put("huaweiclouddyco", "华为云 - DYCO");
        providerNameMap.put("huaweicloudmdvip", "华为云 - MD 大客户");
        providerNameMap.put("huaweicloudshqh", "华为云 - SJYZJ");
        providerNameMap.put("huaweicloudsqh", "华为云 - SQH");
        providerNameMap.put("huaweicloudtqh", "TQH");
        providerNameMap.put("huaweicloudvip", "华为云 - 大客户");
        providerNameMap.put("sjyhco", "华为云 - DPCOSH");
        providerNameMap.put("upyun", "又拍");
        providerNameMap.put("upyuntest", "又拍 - 测试");
        providerNameMap.put("ctyunajc", "天翼云 - AJC");
        providerNameMap.put("ctyunall5", "天翼云 - 三网 5");
        providerNameMap.put("ctyunallrj1", "天翼云 - 三网日峰均 1");
        providerNameMap.put("ctyunallrj2", "天翼云 - 三网日峰均 2");
        providerNameMap.put("ctyunct4", "天翼云 - 单网 4");
        providerNameMap.put("ctyunct6", "天翼云 - 单网 6");
        providerNameMap.put("ctyunct8", "天翼云 - 单网 8");
        providerNameMap.put("ctyungdgchina", "天翼云 - 三网 2");
        providerNameMap.put("ctyungdgchinact", "天翼云 - 单网 1");
        providerNameMap.put("ctyungdgchinactnew", "天翼云 - 单网 2");
        providerNameMap.put("ctyungdlocal", "天翼云 - 本省 - GD");
        providerNameMap.put("ctyunhlj", "天翼云 - 三网平均 1");
        providerNameMap.put("ctyunhljvip", "天翼云 - 大客户 1");
        providerNameMap.put("ctyunjs", "天翼云 - 三网 1");
        providerNameMap.put("ctyuno", "天翼云 - O");
        providerNameMap.put("ctyuno2", "天翼云 - V");
        providerNameMap.put("ctyuno3", "天翼云 - O3");
        providerNameMap.put("ctyunrd", "天翼云 - 单网 3");
        providerNameMap.put("ctyunshh", "天翼云 - 三网 3");
        providerNameMap.put("ctyunsjy", "天翼云 - SJY");
        providerNameMap.put("ctyunyk", "天翼云 - 三网 4");
        providerNameMap.put("ctyunyt", "天翼云 - 单网平均 1");
        providerNameMap.put("ctyunytnew", "天翼云 - 单网 5");
        providerNameMap.put("ctyunzj", "天翼云 - 单网 7");
        providerNameMap.put("jingxin", "天翼云 - 竞信");
        providerNameMap.put("baishancup", "白山 - 银联");
        providerNameMap.put("baishanyun", "白山");
        providerNameMap.put("byteplus", "火山云 - BytePlus");
        providerNameMap.put("volcengine", "火山云");
        providerNameMap.put("volcenginedcdn", "火山云 - 全站加速");
        providerNameMap.put("volcenginevip", "火山云 - 大客户");
        providerNameMap.put("dnlivestream", "DNLiveStream");
        providerNameMap.put("ecdn", "ECDN");
        providerNameMap.put("qiniucdn", "自建 CDN");
        providerNameMap.put("qiniudcdn", "302CDN");
        providerNameMap.put("yunfan", "云帆");
        providerNameMap.put("gcc-wdc", "GCC-BDao");
        providerNameMap.put("google2", "GCC-YL2");
        providerNameMap.put("google3", "GCC-WE");
        providerNameMap.put("googlecloudcdn", "GCC-YL");
        providerNameMap.put("pingan", "平安");
        providerNameMap.put("ss", "Conversant");
        providerNameMap.put("jdy", "京东");
        providerNameMap.put("aws", "AWS");
        providerNameMap.put("aws2", "AWS-2");
        providerNameMap.put("googlemcwc", "GMC-BD");
        providerNameMap.put("googlemediacdn", "GMC-YL");
        providerNameMap.put("chinamobile-cm3", "移动 CDN - 单网 3");
        providerNameMap.put("chinamobile-hb", "移动 CDN - 单网 2");
        providerNameMap.put("chinamobile-hw", "移动 CDN - 单网 1");
        providerNameMap.put("chinamobile-sh", "移动 CDN - 三网 1");
        providerNameMap.put("bat3", "BAT3");
        providerNameMap.put("cloud-fty", "云工场");
        providerNameMap.put("cloudflare1", "Cloudflare-1");
        providerNameMap.put("cloudflare3", "Cloudflare-3");
        providerNameMap.put("cloudflare4", "Cloudflare - 全站加速");
        providerNameMap.put("cloudflaren", "Cloudflare_N");
        providerNameMap.put("cloudflarej", "CloudFlare-J");
        providerNameMap.put("cloudflares4slmy", "Cloudflare-S4S");
        providerNameMap.put("txg2", "TXG - 海外");
        providerNameMap.put("txgg", "TXG - 国内");
        providerNameMap.put("tclive", "T302");
        providerNameMap.put("tclive2", "T302-2");
        providerNameMap.put("cloudcalc", "云算力");
        providerNameMap.put("cloudcalccucc", "云算力 - 单联通");
        providerNameMap.put("cloudcalcrfj1", "云算力 - 日峰均 1");
        providerNameMap.put("pdntaiwu", "钛雾");
        providerNameMap.put("所有", "所有");

    }

    public Map<String, String> getProviderNameMap() {
        return providerNameMap;
    }

    public String getNamesFromProviderMap(String input) {
        // 去除方括号和引号，并拆分成账户列表
        String cleanedInput = input.replaceAll("[\\[\\]\" ]", "");
        String[] accounts = cleanedInput.split(",");

        // 根据账户获取对应的名称
        List<String> names = new ArrayList<String>();
        for (String account : accounts) {
            String name = providerNameMap.get(account);
            if (name != null) {
                names.add(name);
            }
        }

        // 将名称列表转换为逗号分隔的字符串
        return String.join(", ", names);
    }

    public static final Map<String, String> tamToSenderNumberMap = new HashMap<>();

    static {
        tamToSenderNumberMap.put("1688855930528279", "zhuguoqing");
        tamToSenderNumberMap.put("1688855966543771", "daizhihao");
        tamToSenderNumberMap.put("1688857191498669", "penglong");
        tamToSenderNumberMap.put("1688854727473376", "wangwang");
        tamToSenderNumberMap.put("1688851765752173", "zhouyeling");
        tamToSenderNumberMap.put("1688851653323597", "yusunjie");
        tamToSenderNumberMap.put("1688851653323637", "lipeng");
        tamToSenderNumberMap.put("1688854307261948", "shenyuanqiang");
    }


    public static final Map<String, String> ZONETOBUCKET = new HashMap<>();

    static {
        ZONETOBUCKET.put("z0", "z0-speed-test");
        ZONETOBUCKET.put("z1", "z1-speed-test");
        ZONETOBUCKET.put("z2", "z2-speed-test");
        ZONETOBUCKET.put("as0", "as0-speed-test");
        ZONETOBUCKET.put("na0", "na0-speed-test");
    }

}
