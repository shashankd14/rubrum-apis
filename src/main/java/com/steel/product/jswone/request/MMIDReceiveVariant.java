package com.steel.product.jswone.request;

import lombok.Data;

@Data
public class MMIDReceiveVariant {
	private String hsn;
	private String tax;
	private String mmid;
	private String depth;
	private String width;
	private String length;
	private String status;
	private String thickness;
	private String description;
	private String variant_key;
	private String material_info;
	private String master_variant;
	private String coating_grade_gsm;

}
