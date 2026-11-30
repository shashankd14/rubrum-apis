-- Inward items: number of pieces on the vendor invoice, next to actual_noof_pieces (received).
-- Safe to re-run: the column is added only if missing.

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'trading_inward_items' AND COLUMN_NAME = 'invoice_noof_pieces') = 0,
    'ALTER TABLE trading_inward_items ADD COLUMN invoice_noof_pieces INT NULL', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
