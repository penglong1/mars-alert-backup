package com.mars.util;

import java.util.UUID;

public class IDUtils {

	public static void main(String[] args) {
		System.out.println(UUID.randomUUID());
	}

	public static String createID(String modules) {
		return modules + "-"+UUID.randomUUID().toString().substring(1,16);
	}

}
