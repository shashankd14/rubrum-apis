-- Inward vehicle entry (weighbridge first): one row per vehicle that arrives, with its weighment, and the
-- invoices it carried. Each invoice is then received as a normal inward; inward_id links it once saved.
-- Safe to re-run.

CREATE TABLE IF NOT EXISTS trading_inward_vehicle (
    vehicle_entry_id INT NOT NULL AUTO_INCREMENT,
    vehicle_no VARCHAR(30) NOT NULL,
    weighbridge_id INT NULL,
    location_id INT NULL,
    entry_date DATETIME NOT NULL,
    gross_kg DECIMAL(19,3) NOT NULL,
    tare_kg DECIMAL(19,3) NOT NULL,
    net_kg DECIMAL(19,3) NOT NULL,
    weighment_slip_no VARCHAR(100) NULL,
    remarks VARCHAR(500) NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    created_by INT NULL,
    created_on DATETIME NULL,
    updated_by INT NULL,
    updated_on DATETIME NULL,
    PRIMARY KEY (vehicle_entry_id),
    KEY idx_inward_vehicle_no (vehicle_no)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS trading_inward_vehicle_invoice (
    vehicle_invoice_id INT NOT NULL AUTO_INCREMENT,
    vehicle_entry_id INT NOT NULL,
    invoice_no VARCHAR(100) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    inward_id INT NULL,
    PRIMARY KEY (vehicle_invoice_id),
    UNIQUE KEY uk_inward_vehicle_invoice (vehicle_entry_id, invoice_no),
    KEY idx_inward_vehicle_invoice_inward (inward_id)
) ENGINE=InnoDB;
