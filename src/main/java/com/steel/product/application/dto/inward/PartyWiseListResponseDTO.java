package com.steel.product.application.dto.inward;

import java.util.Date;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.steel.product.application.dto.instruction.WIPChildListResponseDTO;

import lombok.Data;

/** Party wise register row (POST /inwardEntry/partywiselist), built from a native query. */
@Data
public class PartyWiseListResponseDTO {

	private Integer inwardEntryId;

	private String coilNumber;

	private String customerBatchId;

	private Integer coilAge;

	private Integer partyId;

	private String partyName;

	private String inwardStatus;

	private String materialDesc;

	private String materialGrade;

	@JsonProperty("fThickness")
	private Float fThickness;

	@JsonProperty("fWidth")
	private Float fWidth;

	@JsonProperty("fLength")
	private Float fLength;

	@JsonProperty("fQuantity")
	private Float fQuantity;

	private Float fpresent;

	private Float inStockWeight;

	private Float grossWeight;

	private Integer noofpieces;

	private String customerInvoiceNo;

	@JsonProperty("dReceivedDate")
	private Date dReceivedDate;

	private Date createdOn;

	private Integer createdBy;

	private String createdByName;

	/** Net weight of the coil (fquantity). */
	private Float netWeight;

	/** End user tag of the inward. */
	private String endUserTagName;

	/** Inward type (Coil / Sheet). */
	private String inwardType;

	/** Location of the inward (location_master). */
	private Integer locationId;

	private String locationName;

	private List<WIPChildListResponseDTO> instruction;
}
