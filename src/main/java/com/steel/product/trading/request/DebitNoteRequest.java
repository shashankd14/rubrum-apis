package com.steel.product.trading.request;

import lombok.Data;

/** Debit Notes screen: list filters, or the inward whose debit note changes status. */
@Data
public class DebitNoteRequest {
	private String searchText;
	private Integer vendorId;
	private String status;
	private Integer pageNo;
	private Integer pageSize;
	private Integer inwardId;
	private Integer userId;
}
