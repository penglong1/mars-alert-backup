package com.mars.alert.jobDetailhandler;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.mars.util.MarsUtil;

public class JobDetailsThreadPool {

	private static ExecutorService pool;
	
	public static ExecutorService getPool() {
		if(pool == null) {
			ExecutorService service = Executors.newFixedThreadPool(Integer.parseInt(MarsUtil.getPropertiesValue("params.JobDetailsThreadPool.corePoolSize")));
			pool = service;
		}
		return pool;
	}
}
