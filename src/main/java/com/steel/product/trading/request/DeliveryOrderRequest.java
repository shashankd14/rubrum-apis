package com.steel.product.trading.request;

import java.util.Date;
import java.util.List;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class DeliveryOrderRequest extends BaseRequest {

	private Integer doId;
	
	private String doNo;
	
	private Integer enquiryId;

	private Date doDate;

	private Integer fromLocationId;

	private Integer billToCustomerId;

	private String vehicleNo;

	private String driverNumber;

	private Date deliveryDate;

	private String dcNo;

	private String invoiceNumber;;

	private String ewayBillNo;

	private String dcIssuedBy;

	private String loadingBy;

	private String storeLoadingIncharge;

	private String receiverSignatures;

	/** Customer delivery location: MAIN, ALT or A:<address id>, with its address and state. */
	private String shipToKey;

	private String shipToAddress;

	private String shipToState;

	/** Stock lots picked for the order's items. Lots in several godowns split the proforma into one order per godown. */
	private List<DoAllocationLine> allocations;

}
