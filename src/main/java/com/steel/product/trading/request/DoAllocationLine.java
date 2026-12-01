package com.steel.product.trading.request;

import java.math.BigDecimal;

import lombok.Data;

/** Quantity of one stock lot (INW-<inward item> or OPEN-<opening stock>) reserved for an order line. */
@Data
public class DoAllocationLine {
	private Integer enquiryChildId;
	private Integer itemId;
	private String stockId;
	private Integer locationId;
	private BigDecimal qtyKg;
	private Integer pieces;
}
