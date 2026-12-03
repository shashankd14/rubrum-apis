package com.steel.product.jswone.response;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

import lombok.Data;

/** One MMID row of /material/pipetube/dimensions. */
@Data
public class PipeTubeMmidResponse {

	private String mmId;

	private String mmDescription;

	private String productName;

	private String brandName;

	private String gradeName;

	private String subgradeName;

	private BigDecimal thickness;

	private BigDecimal width;

	private BigDecimal length;

	private BigDecimal oDiameter;

	private BigDecimal nb;

	private BigDecimal iDiameter;

	/** Every requested dimension matches exactly. */
	private boolean exactMatch;

	/** No exact match exists and this MMID has the nearest dimensions: highlight it. */
	private boolean recommended;

	/** Sum of relative differences from the requested dimensions (0 = exact); null when nothing was requested. */
	private BigDecimal deviation;

	/** Per dimension: MMID value minus requested value; only for requested dimensions. */
	private Map<String, BigDecimal> difference = new LinkedHashMap<>();
}
