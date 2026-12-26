package com.steel.product.trading.bulkupload;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** One problem in the uploaded sheet; row is the Excel row number, column is null when it concerns the whole row. */
@Getter
@AllArgsConstructor
public class BulkUploadError {
    private final int row;
    private final String column;
    private final String message;
}
