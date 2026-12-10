package com.steel.product.trading.request;

import java.io.Serializable;
import lombok.Data;

@Data
public class SearchRequest implements Serializable {

	private static final long serialVersionUID = 1L;

	private Integer id;

	private String searchText;

	private Integer pageNo;

	private Integer pageSize;

	/** List column to sort by (each list accepts its own columns). */
	private String sortColumn;

	/** ASC or DESC. */
	private String sortOrder;

}
