package com.steel.product.trading.dto;

import java.math.BigDecimal;

import lombok.Data;

/** A stock lot in a godown and how much of it is still free to allocate to a delivery order. */
@Data
public class StockLot {
	private String stockId;
	private Integer itemId;
	private String itemName;
	private String itemCode;
	private String heatNo;
	private Integer locationId;
	private String locationName;
	private String receivedDate;
	/** Register balance of the lot (In − Out), KG. */
	private BigDecimal balanceKg;
	/** Reserved on other open delivery orders / challans, KG. */
	private BigDecimal allocatedKg;
	/** Free to allocate = balance − allocated, KG (never negative). */
	private BigDecimal availableKg;
	/** Pieces received in the lot (inward actual pieces). */
	private Integer pieces;
	/** KG per piece from the lot's inward actuals (actual weight ÷ actual pieces); null when no pieces. */
	private BigDecimal kgPerPiece;
}
