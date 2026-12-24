package com.steel.product.trading.request;

import java.math.BigDecimal;

import lombok.Getter;
import lombok.Setter;

/** Weighbridge weighment of one inward (invoice), in KG. Every value is optional; net = gross - tare. */
@Getter
@Setter
public class InwardWeighment {

	private Integer weighbridgeId;

	/** Filled when loading; ignored on save. */
	private String weighbridgeName;

	private BigDecimal grossKg;

	private BigDecimal tareKg;

	private BigDecimal netKg;

	private String slipNo;
}
