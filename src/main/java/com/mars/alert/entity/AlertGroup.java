package com.mars.alert.entity;

import java.io.Serializable;
import java.util.List;

public class AlertGroup extends Assigner implements Serializable  {

	private String id;

	private String name;

	private String createdate;

	private String createdby;
	
	private String activefl;
	
	private String alertgroupkey;
	
	
	private List<BasicSession> basicSessionList;

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public String getCreatedate() {
		return createdate;
	}

	public void setCreatedate(String createdate) {
		this.createdate = createdate;
	}

	public String getCreatedby() {
		return createdby;
	}

	public void setCreatedby(String createdby) {
		this.createdby = createdby;
	}

	
	public List<BasicSession> getBasicSessionList() {
		return basicSessionList;
	}

	public void setBasicSessionList(List<BasicSession> basicSessionList) {
		this.basicSessionList = basicSessionList;
	}

	public String getActivefl() {
		return activefl;
	}

	public void setActivefl(String activefl) {
		this.activefl = activefl;
	}

	public String getAlertgroupkey() {
		return alertgroupkey;
	}

	public void setAlertgroupkey(String alertgroupkey) {
		this.alertgroupkey = alertgroupkey;
	}


	
}
