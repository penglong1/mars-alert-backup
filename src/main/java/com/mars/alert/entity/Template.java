package com.mars.alert.entity;

import java.util.List;



public class Template {
	
	private String id;

	private String content;
	
	private String name;

	private String createdate;

	private String createdby;

	private String templatekey;
	
	List<Assigner> assigners;

	private Signature signature;
	
	private List<AlertGroup> alertGroups;
	
	private List<BasicSession> basicSessions;
	
	private String activefl;

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public String getContent() {
		return content;
	}

	public void setContent(String content) {
		this.content = content;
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

	public Signature getSignature() {
		return signature;
	}

	public void setSignature(Signature signature) {
		this.signature = signature;
	}

	public List<AlertGroup> getAlertGroups() {
		return alertGroups;
	}

	public void setAlertGroups(List<AlertGroup> alertGroups) {
		this.alertGroups = alertGroups;
	}

	public List<BasicSession> getBasicSessions() {
		return basicSessions;
	}

	public void setBasicSessions(List<BasicSession> basicSessions) {
		this.basicSessions = basicSessions;
	}

	public String getActivefl() {
		return activefl;
	}

	public void setActivefl(String activefl) {
		this.activefl = activefl;
	}

	public String getName() {
		return name;
	}

	public void setName(String name) {
		this.name = name;
	}

	public List<Assigner> getAssigners() {
		return assigners;
	}

	public void setAssigners(List<Assigner> assigners) {
		this.assigners = assigners;
	}

	public String getTemplatekey() {
		return templatekey;	
	}

	public void setTemplatekey(String templatekey) {
		this.templatekey = templatekey;
	}

	
	

}
