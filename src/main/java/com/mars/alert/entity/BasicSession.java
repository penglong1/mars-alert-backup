package com.mars.alert.entity;

import java.io.Serializable;


public class BasicSession extends Assigner implements Serializable{

	
	private String id;
	
	private String basicsessionkey;
	
	private String name;
	
	private String type;
	
	private String destination;
	
	private String createdate;
	
	private String createdby;
	
	private String activefl;
	

	
	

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

	public String getType() {
		return type;
	}

	public void setType(String type) {
		this.type = type;
	}

	public String getDestination() {
		return destination;
	}

	public void setDestination(String destination) {
		this.destination = destination;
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

	public String getBasicsessionkey() {
		return basicsessionkey;
	}

	public void setBasicsessionkey(String basicsessionkey) {
		this.basicsessionkey = basicsessionkey;
	}


	
}
