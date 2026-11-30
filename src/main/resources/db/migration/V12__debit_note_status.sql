-- Debit note status for the Debit Notes screen: PENDING (new), ACCEPTED / REJECTED by the vendor,
-- CANCELLED by us. Existing debit notes start as PENDING.
-- Safe to re-run: columns are added only if missing.

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'trading_inward_recovery' AND COLUMN_NAME = 'debit_note_status') = 0,
    'ALTER TABLE trading_inward_recovery ADD COLUMN debit_note_status VARCHAR(20) NOT NULL DEFAULT ''PENDING''', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;

SET @ddl = IF((SELECT COUNT(*) FROM information_schema.COLUMNS WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'trading_inward_recovery' AND COLUMN_NAME = 'status_updated_by') = 0,
    'ALTER TABLE trading_inward_recovery ADD COLUMN status_updated_by INT NULL, ADD COLUMN status_updated_on DATETIME NULL', 'SELECT 1');
PREPARE stmt FROM @ddl; EXECUTE stmt; DEALLOCATE PREPARE stmt;
