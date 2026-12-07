package com.steel.product.jswone.response;

import java.util.ArrayList;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonPropertyOrder;

import lombok.Data;

/** Response of /material/pipetube/dimensions. */
@Data
@JsonPropertyOrder({ "exactMatchingValues", "nearestValuesList" })
public class PipeTubeDimensionResponse {

	/** MMIDs whose dimension and thickness equal every requested value (all valid MMIDs when none is sent). */
	private List<PipeTubeMmidResponse> exactMatchingValues = new ArrayList<>();

	/** The nearest MMIDs that are not exact matches (empty when nothing is requested). */
	private List<PipeTubeMmidResponse> nearestValuesList = new ArrayList<>();

}
