-- Inward reconciliation recovery: freight deduction and the debit note raised to the vendor
-- for a weight shortage. One row per inward; debit_note_no is DN-<7 digit row id>, assigned
-- the first time a debit note is raised and kept afterwards.
-- Safe to re-run: the table is created only if missing.

CREATE TABLE IF NOT EXISTS trading_inward_recovery (
    recovery_id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    inward_id INT NOT NULL,
    vendor_id INT NULL,
    -- freight deduction (no tax)
    freight_qty DECIMAL(19,3) NULL,
    freight_rate DECIMAL(19,4) NULL,
    freight_amount DECIMAL(19,2) NULL,
    -- debit note
    debit_note_no VARCHAR(30) NULL,
    debit_note_date DATE NULL,
    original_invoice_no VARCHAR(100) NULL,
    original_invoice_date DATE NULL,
    reason VARCHAR(255) NULL,
    material_description VARCHAR(1000) NULL,
    debit_qty DECIMAL(19,3) NULL,
    debit_rate DECIMAL(19,4) NULL,
    debit_rate_unit VARCHAR(10) NULL,
    debit_taxable DECIMAL(19,2) NULL,
    tax_name VARCHAR(100) NULL,
    tax_rate DECIMAL(9,4) NULL,
    tax_amount DECIMAL(19,2) NULL,
    debit_total DECIMAL(19,2) NULL,
    debit_remark VARCHAR(2000) NULL,
    created_by INT NULL,
    created_on DATETIME NULL,
    updated_by INT NULL,
    updated_on DATETIME NULL,
    UNIQUE KEY uk_inward_recovery_inward (inward_id),
    UNIQUE KEY uk_inward_recovery_debit_note (debit_note_no)
);
