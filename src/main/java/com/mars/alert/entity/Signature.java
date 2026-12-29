package com.mars.alert.entity;

import java.io.Serializable;
import java.util.List;




public class Signature implements Serializable {

	
	private String id;
	
	private String signaturekey;

	private String content;

	private String createdate;

	private String createdby;
	
	private List<Alert> alerts;
	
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

	public String getActivefl() {
		return activefl;
	}

	public void setActivefl(String activefl) {
		this.activefl = activefl;
	}

	public List<Alert> getAlerts() {
		return alerts;
	}

	public void setAlerts(List<Alert> alerts) {
		this.alerts = alerts;
	}

	public String getSignaturekey() {
		return signaturekey;
	}

	public void setSignaturekey(String signaturekey) {
		this.signaturekey = signaturekey;
	}
	
	
	
}
