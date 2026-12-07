package com.steel.product.jswone.response;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import lombok.Data;

/** One MMID row of /material/pipetube/dimensions. */
@Data
@JsonPropertyOrder({ "mmId", "mmDescription", "dimension", "thickness", "oDiameter", "depth", "lenght", "width" })
public class PipeTubeMmidResponse {

	private String mmId;

	private String mmDescription;

	private BigDecimal dimension;

	private BigDecimal thickness;

	// Lombok generates getODiameter(), which Jackson would expose as "odiameter".
	@JsonProperty("oDiameter")
	private BigDecimal oDiameter;

	private BigDecimal depth;

	private BigDecimal lenght;

	private BigDecimal width;

}
