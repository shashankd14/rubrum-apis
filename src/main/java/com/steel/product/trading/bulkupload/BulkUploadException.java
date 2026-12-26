package com.steel.product.trading.bulkupload;

import java.util.List;

/** Thrown when any row is rejected; it rolls the whole upload back, so nothing is saved. */
public class BulkUploadException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    private final transient List<BulkUploadError> errors;
    private final int totalRows;

    public BulkUploadException(List<BulkUploadError> errors, int totalRows) {
        super(errors.size() + (errors.size() == 1 ? " error" : " errors")
                + " found. Nothing was saved; correct the sheet and upload it again.");
        this.errors = errors;
        this.totalRows = totalRows;
    }

    public List<BulkUploadError> getErrors() {
        return errors;
    }

    public int getTotalRows() {
        return totalRows;
    }
}
