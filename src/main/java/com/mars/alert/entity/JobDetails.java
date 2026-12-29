package com.mars.alert.entity;




public class JobDetails {
	
	private String id;

	private String status;

	private String comment;

	private BasicSession basicsession;
	
	private String jobkey;

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public String getStatus() {
		return status;
	}

	public void setStatus(String status) {
		this.status = status;
	}

	public BasicSession getBasicsession() {
		return basicsession;
	}

	public void setBasicsession(BasicSession basicsession) {
		this.basicsession = basicsession;
	}

	public String getComment() {
		return comment;
	}

	public void setComment(String comment) {
		this.comment = comment;
	}

	public String getJobkey() {
		return jobkey;
	}

	public void setJobkey(String jobkey) {
		this.jobkey = jobkey;
	}

	
}
