-- Dispatch: lot-wise stock allocation on delivery orders, godown-wise split orders and direct DOs.
-- Safe to re-run: the table and columns are created only if missing.

-- One row per lot (inward item INW-<id> or opening stock OPEN-<id>) reserved for an order line.
-- Rows stay after the DC so the lot keeps its dispatch history; deleting the DO marks them deleted.
CREATE TABLE IF NOT EXISTS trading_do_allocation (
    allocation_id INT NOT NULL AUTO_INCREMENT,
    enquiry_id INT NOT NULL,
    enquiry_child_id INT NULL,
    item_id INT NULL,
    stock_id VARCHAR(30) NOT NULL,
    location_id INT NULL,
    qty_kg DECIMAL(19,3) NOT NULL,
    pieces INT NULL,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    created_by INT NULL,
    created_on DATETIME NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (allocation_id),
    KEY idx_do_allocation_enquiry (enquiry_id),
    KEY idx_do_allocation_stock (stock_id)
) ENGINE=InnoDB;

-- An order split off a proforma because its stock comes from another godown points back to that proforma.
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'trading_eqp' AND COLUMN_NAME = 'parent_enquiry_id') = 0,
    'ALTER TABLE trading_eqp ADD COLUMN parent_enquiry_id INT NULL', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
