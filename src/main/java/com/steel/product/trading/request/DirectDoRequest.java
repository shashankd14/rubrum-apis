package com.steel.product.trading.request;

import java.math.BigDecimal;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

/**
 * A delivery order raised straight from stock, without an enquiry / quotation / proforma.
 * Bill-to customer and dispatch godown come from the DO fields; each line is one stock lot.
 */
@Getter
@Setter
public class DirectDoRequest extends DeliveryOrderRequest {

	/** Tax type (commercial term TAX_TYPE). Empty = picked from the godown and customer states. */
	private Integer taxTermId;

	private BigDecimal loadingCharges;

	private BigDecimal transportCharges;

	private String remarks;

	private List<Line> items;

	@Getter
	@Setter
	public static class Line {
		private Integer itemId;
		private String stockId;
		private BigDecimal qtyKg;
		/** Empty = from the lot's inward actuals (KG per piece). */
		private Integer pieces;
		/** Selling rate per KG. */
		private BigDecimal rate;
		private String remarks;
	}
}
