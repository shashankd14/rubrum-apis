package com.steel.product.application.dto.inward;

import lombok.Data;

@Data
public class SearchListPageRequest {

	private Integer pageNo;

	private Integer pageSize;

	private String partyId;

	private int locationId;

	private String loginType;

	private String searchText;

	private String sortColumn;

	private String sortOrder;

	// WIP list filters
	private int status;

	private int materialFilterValue;

	private int gradeFilterValue;

	private float thicknessMinValue;

	private float thicknessMaxValue;

	private float lengthMinValue;

	private float lengthMaxValue;

	private float widthMinValue;

	private float widthMaxValue;

	private int ageingMinValue;

	private int ageingMaxValue;

	private String batchNoFilter;

	private String scInwardIdFilter;
}
