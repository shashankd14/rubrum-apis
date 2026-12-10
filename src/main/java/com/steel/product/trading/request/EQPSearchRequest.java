package com.steel.product.trading.request;

import java.io.Serializable;
import lombok.Data;

@Data
public class EQPSearchRequest implements Serializable {

	private static final long serialVersionUID = 1L;

	private Integer enquiryId;

	private Integer customerId;
	
	private String status;
	private Boolean dispatchOnly;

	private String searchText;

	private Integer pageNo;

	private Integer pageSize;

	/** Column to sort by: id, customer, source, qty, value, date or status. */
	private String sortColumn;

	/** ASC or DESC. */
	private String sortOrder;

}
