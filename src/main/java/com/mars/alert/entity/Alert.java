package com.mars.alert.entity;

import java.util.List;

public class Alert {

	private String id;

	private String content;

	private String createdate;

	private String createdby;

	private String status;

	List<Assigner> assigners;

	private Signature signature;

	private String alertkey;
	
	private String picurls;

	private List<JobDetails> jobDetails;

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

	public List<JobDetails> getJobDetails() {
		return jobDetails;
	}

	public void setJobDetails(List<JobDetails> jobDetails) {
		this.jobDetails = jobDetails;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public List<Assigner> getAssigners() {
		return assigners;
	}

	public void setAssigners(List<Assigner> assigners) {
		this.assigners = assigners;
	}

	public String getAlertkey() {
		return alertkey;
	}

	public void setAlertkey(String alertkey) {
		this.alertkey = alertkey;
	}

	public String getPicurls() {
		return picurls;
	}

	public void setPicurls(String picurls) {
		this.picurls = picurls;
	}

	
}
