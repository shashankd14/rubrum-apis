package com.steel.product.trading.request;

import java.math.BigDecimal;

import lombok.Data;

/**
 * One item line of a debit note. The inward item is named by itemchildId (saved inward) or by its
 * position in the inward's item list (itemIndex, for an inward saved in the same request).
 * Quantity and rate are optional; amount = typed amount, else qtyKg x rate (per KG).
 */
@Data
public class DebitNoteItem {
	private Integer itemchildId;
	private Integer itemIndex;
	private Integer itemId;
	private String itemName;
	private BigDecimal qtyKg;
	/** Rate per KG. */
	private BigDecimal rate;
	/** Taxable amount. */
	private BigDecimal amount;
	private BigDecimal taxAmount;
	private BigDecimal total;
}
