package com.steel.product.trading.request;

import java.math.BigDecimal;
import java.util.Date;

import lombok.Data;

/**
 * Recovery from a weight shortage on an inward: a freight deduction and / or a debit note to the vendor.
 * Amounts are recalculated on the server from quantity, rate and tax rate.
 */
@Data
public class InwardRecovery {
	// Freight deduction (no tax): amount = freightQty (KG) x freightRate (per KG)
	private BigDecimal freightQty;
	private BigDecimal freightRate;
	private BigDecimal freightAmount;

	// Debit note: taxable = debitQty (KG) x debitRate (per KG, or per MT / 1000)
	private String debitNoteNo;
	private Date debitNoteDate;
	private String originalInvoiceNo;
	private Date originalInvoiceDate;
	private String reason;
	private String materialDescription;
	private BigDecimal debitQty;
	private BigDecimal debitRate;
	/** "Per KG" or "Per MT". */
	private String debitRateUnit;
	private BigDecimal debitTaxable;
	private String taxName;
	private BigDecimal taxRate;
	private BigDecimal taxAmount;
	private BigDecimal debitTotal;
	private String debitRemark;
	/** PENDING, ACCEPTED, REJECTED or CANCELLED; set by the server. */
	private String debitNoteStatus;
	/** Item-wise lines; when present the debit note totals are their sum. Empty = one amount for the inward. */
	private java.util.List<DebitNoteItem> items;
}
