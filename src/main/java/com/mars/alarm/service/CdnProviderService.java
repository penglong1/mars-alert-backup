package com.mars.alarm.service;

import com.mars.alarm.dao.CdnProviderDao;
import com.mars.alarm.entity.CdnProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class CdnProviderService {

    @Autowired
    private CdnProviderDao cdnProviderDao;

    public String getNamesFromProviderMap(String input) {
        try {

            List<CdnProvider> cdnProviderList = cdnProviderDao.getCdnProviderList();
            Map<String, String> providerNameMap = new HashMap<String, String>();
            for (CdnProvider cdnProvider : cdnProviderList) {
                providerNameMap.put(cdnProvider.getAccount(), cdnProvider.getName());
            }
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
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }


    }

}
