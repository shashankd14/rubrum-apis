package com.steel.product.jswone.request;

import java.math.BigDecimal;

import lombok.Data;

/**
 * Request for /material/pipetube/dimensions.
 *
 * productType decides which dimensions are relevant: CHS -> diameter,
 * thickness; SHS -> side, thickness; RHS -> length, breadth, thickness.
 * Dimensions not relevant to the product type are ignored. When no dimension is
 * sent, every active and valid MMID of that product type is listed (for
 * dropdowns). MMIDs of the product type are those whose product name or MM
 * description contains CHS / SHS / RHS.
 */
@Data
public class PipeTubeDimensionRequest {

	/** CHS, SHS or RHS (required). */
	private String productType;

	private BigDecimal diameter;

	private BigDecimal side;

	private BigDecimal length;

	private BigDecimal breadth;

	private BigDecimal thickness;
}
