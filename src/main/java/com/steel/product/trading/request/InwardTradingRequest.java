package com.steel.product.trading.request;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class InwardTradingRequest extends BaseRequest {

	private String qcCertificateNo;

	private String qcStatus;

	private BigDecimal qcYieldStrength;

	private BigDecimal qcTensileStrength;

	private BigDecimal qcElongation;

	private String qcRemark;

	private String qcCertificatesJson;


	private Integer inwardId;

	private String inwardNo;

	private String status;

	private String purposeType;

	private Integer purposeId;

	private String consignmentId;

	private Integer vendorId;

	private String transporterName;

	private String transporterPhoneNo;

	private List<InwardTradingItemRequest> itemsList;

	private String vendorBatchNo;

	private String poNumber;

	private Integer locationId;

	private String vehicleNo;

	private String documentNo;

	private String documentType;

	private Date documentDate;

	private String ewayBillNo;

	private Date ewayBillDate;

	private BigDecimal valueOfGoods;

	private String currencyCode;

	private String extraChargesOption;

	private BigDecimal freightCharges;

	private BigDecimal insuranceAmount;

	private BigDecimal loadingCharges;

	private BigDecimal weightmenCharges;
	private BigDecimal otherCharges;
	/** Named other charges. When sent, they replace the saved rows and otherCharges is set to their total. */
	private List<OtherChargeLine> otherChargeLines;

	private BigDecimal cgst;

	private BigDecimal sgst;

	private BigDecimal igst;

	private BigDecimal totalInwardVolume;

	private BigDecimal totalWeight;

	private BigDecimal totalVolume;

	private String reconciliationRemark;

	private Boolean deductFreight;

	private Boolean raiseDebitNote;

	/** Freight deduction and debit note details; used when deductFreight / raiseDebitNote is on. */
	private InwardRecovery recovery;

	/** Weighbridge weighment of this invoice. Older clients do not send it; the saved one is then kept. */
	private InwardWeighment weighment;

	/** Uploaded weighment slips; kept as saved when not sent. */
	private String weighmentSlipsJson;

	private BigDecimal invoiceValue;

	private Date receivedDate;

	private String documentsJson;

}
