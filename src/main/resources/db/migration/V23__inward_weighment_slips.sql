-- 1. One table for every file uploaded in the seller module. The file itself is in S3; a row says whose file it is:
--      module      sub_module                              reference_id
--      INWARD      DOCUMENT, QC_CERTIFICATE,               trading_inward.inward_id
--                  WEIGHMENT_SLIP
--      INWARD      ITEM_IMAGE                              trading_inward_items.itemchild_id
--      VEHICLE     WEIGHMENT_SLIP                          trading_inward_vehicle.vehicle_entry_id
--    A new screen only needs new module / sub_module values, not a new table.
-- 2. Copies the files of trading_inward_attachment into it. That table is kept, but no longer used.
-- 3. trading_inward_weighment: gross, tare and net weight of one inward (invoice).
-- Safe to re-run: files already copied (also those removed since) are not copied again.

CREATE TABLE IF NOT EXISTS trading_seller_attachment (
    attachment_id BIGINT NOT NULL AUTO_INCREMENT,
    module VARCHAR(30) NOT NULL,
    sub_module VARCHAR(30) NOT NULL,
    reference_id BIGINT NOT NULL,
    file_key VARCHAR(500) NOT NULL,
    file_name VARCHAR(255) NULL,
    file_size BIGINT NULL,
    mime_type VARCHAR(100) NULL,
    sort_order INT NOT NULL DEFAULT 1,
    is_deleted BIT(1) NOT NULL DEFAULT b'0',
    created_by INT NULL,
    created_on DATETIME NULL,
    updated_by INT NULL,
    updated_on DATETIME NULL,
    PRIMARY KEY (attachment_id),
    KEY idx_seller_attachment_reference (module, sub_module, reference_id)
) ENGINE=InnoDB;

INSERT INTO trading_seller_attachment (module, sub_module, reference_id, file_key, file_name, file_size, mime_type, sort_order, created_on)
SELECT 'INWARD', a.attachment_type, COALESCE(a.itemchild_id, a.inward_id), a.file_key, a.file_name, a.file_size, a.mime_type, a.sort_order, NOW()
FROM trading_inward_attachment a
WHERE NOT EXISTS (SELECT 1 FROM trading_seller_attachment s WHERE s.module = 'INWARD' AND s.reference_id = COALESCE(a.itemchild_id, a.inward_id)
    AND BINARY s.sub_module = BINARY a.attachment_type AND BINARY s.file_key = BINARY a.file_key)
ORDER BY a.attachment_id;

CREATE TABLE IF NOT EXISTS trading_inward_weighment (
    inward_id INT NOT NULL,
    weighbridge_id INT NULL,
    gross_kg DECIMAL(19,3) NULL,
    tare_kg DECIMAL(19,3) NULL,
    net_kg DECIMAL(19,3) NULL,
    slip_no VARCHAR(100) NULL,
    PRIMARY KEY (inward_id)
) ENGINE=InnoDB;
