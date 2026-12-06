-- Item-wise debit note lines and the cost reduction of each inward item.
-- cost_reduction on trading_inward_items = its share of the freight deduction (by shortage KG) + its
-- accepted debit note lines (with tax). Item landed cost = value x (actual cost / items value) - cost_reduction.
-- Quantity, invoice weight and invoice value are never changed by a recovery.
-- Safe to re-run: the table and column are created only if missing.

CREATE TABLE IF NOT EXISTS trading_inward_debit_note_item (
    debit_note_item_id INT NOT NULL AUTO_INCREMENT,
    inward_id INT NOT NULL,
    itemchild_id INT NULL,
    item_id INT NULL,
    item_name VARCHAR(255) NULL,
    qty_kg DECIMAL(19,3) NULL,
    rate DECIMAL(19,4) NULL,
    amount DECIMAL(19,2) NOT NULL,
    tax_amount DECIMAL(19,2) NOT NULL DEFAULT 0,
    total DECIMAL(19,2) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    PRIMARY KEY (debit_note_item_id),
    KEY idx_debit_note_item_inward (inward_id)
) ENGINE=InnoDB;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'trading_inward_items' AND COLUMN_NAME = 'cost_reduction') = 0,
    'ALTER TABLE trading_inward_items ADD COLUMN cost_reduction DECIMAL(19,2) NOT NULL DEFAULT 0', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
