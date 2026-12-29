package com.steel.product.jswone.request;

import lombok.Data;

@Data
public class MMIDReceiveMainRequest {

	private String operation;
	private String event_id;
	private String parent_entity;
	private String child_entity;
	private String event_type;
	private String created_at;

	MMIDReceiveData data = new MMIDReceiveData();

}
