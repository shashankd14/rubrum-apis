package com.steel.product.trading.bulkupload;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One filled row of the uploaded sheet: checked values by field name, and where its errors go. */
class BulkUploadRow {
    private final int rowNumber;
    private final Map<String, String> values = new LinkedHashMap<>();
    private final List<BulkUploadError> errors;

    BulkUploadRow(int rowNumber, List<BulkUploadError> errors) {
        this.rowNumber = rowNumber;
        this.errors = errors;
    }

    Map<String, String> getValues() {
        return values;
    }

    void reject(String column, String message) {
        errors.add(new BulkUploadError(rowNumber, column, message));
    }
}
