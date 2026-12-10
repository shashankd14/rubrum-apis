package com.steel.product.trading.request;

import lombok.Data;

@Data
public class StockSearchRequest {
    private String searchText = "";
    private Integer locationId;
    private int pageNo = 1;
    private int pageSize = 10;
    /** Older balance-only sort: asc or desc. */
    private String sort = "";
    /** Column to sort by: date, manufacturer, code, category, vehicle, in, out or balance. */
    private String sortColumn;
    /** ASC or DESC. */
    private String sortOrder;
}
