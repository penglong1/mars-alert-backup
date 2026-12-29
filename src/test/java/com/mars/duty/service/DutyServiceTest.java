package com.mars.duty.service;

import junit.framework.TestCase;
import net.sf.json.JSONArray;

public class DutyServiceTest extends TestCase {
    public void testSamePeopleInOrder() {
        assertTrue(DutyService.samePeopleInOrder(
                JSONArray.fromObject("['沈元强','周叶苓']"),
                JSONArray.fromObject("['沈元强','周叶苓']")));
        assertFalse(DutyService.samePeopleInOrder(
                JSONArray.fromObject("['沈元强','周叶苓']"),
                JSONArray.fromObject("['周叶苓','沈元强']")));
        assertFalse(DutyService.samePeopleInOrder(
                JSONArray.fromObject("['沈元强','周叶苓']"),
                JSONArray.fromObject("['沈元强']")));
    }
}
