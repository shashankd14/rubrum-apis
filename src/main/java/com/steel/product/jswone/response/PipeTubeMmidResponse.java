package com.steel.product.jswone.response;

import java.math.BigDecimal;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import lombok.Data;

/** One MMID row of /material/pipetube/dimensions. */
@Data
@JsonPropertyOrder({ "mmId", "mmDescription", "dimension", "thickness" })
public class PipeTubeMmidResponse {

	private String mmId;

	private String mmDescription;

	private BigDecimal dimension;

	private BigDecimal thickness;
}
