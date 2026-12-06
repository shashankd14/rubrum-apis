-- Ship To: the customer's delivery location on enquiry / quotation / proforma items, delivery orders and
-- challans. ship_to_key = MAIN (customer address), ALT (alternate address) or A:<address id> (extra
-- address); the address text and state are kept as chosen. The state decides intra / inter-state GST
-- against the dispatch godown's state. Safe to re-run: columns are added only if missing.

SET @t = 'trading_eqp_items';
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @t AND COLUMN_NAME = 'ship_to_key') = 0,
    'ALTER TABLE trading_eqp_items ADD COLUMN ship_to_key VARCHAR(30) NULL, ADD COLUMN ship_to_address VARCHAR(500) NULL, ADD COLUMN ship_to_state VARCHAR(100) NULL', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @t = 'trading_quote_revision_items';
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @t AND COLUMN_NAME = 'ship_to_key') = 0,
    'ALTER TABLE trading_quote_revision_items ADD COLUMN ship_to_key VARCHAR(30) NULL, ADD COLUMN ship_to_address VARCHAR(500) NULL, ADD COLUMN ship_to_state VARCHAR(100) NULL', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @t = 'trading_delivery_order';
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @t AND COLUMN_NAME = 'ship_to_key') = 0,
    'ALTER TABLE trading_delivery_order ADD COLUMN ship_to_key VARCHAR(30) NULL, ADD COLUMN ship_to_address VARCHAR(500) NULL, ADD COLUMN ship_to_state VARCHAR(100) NULL', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @t = 'trading_delivery_chalan';
SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = @t AND COLUMN_NAME = 'ship_to_key') = 0,
    'ALTER TABLE trading_delivery_chalan ADD COLUMN ship_to_key VARCHAR(30) NULL, ADD COLUMN ship_to_address VARCHAR(500) NULL, ADD COLUMN ship_to_state VARCHAR(100) NULL', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
