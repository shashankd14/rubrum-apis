-- Adds company_id to every table below. Run BEFORE deploying the build that uses it: without the column every query on
-- these tables fails with "Unknown column". Safe to run again: a table that already has the column, or that does not
-- exist in this database, is skipped. Existing rows keep company_id NULL = visible to every company.

DROP PROCEDURE IF EXISTS add_company_id;
DELIMITER $$
CREATE PROCEDURE add_company_id(IN tbl VARCHAR(64))
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.tables
                WHERE table_schema = DATABASE() AND table_name = tbl AND table_type = 'BASE TABLE')
       AND NOT EXISTS (SELECT 1 FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = tbl AND column_name = 'company_id') THEN
        SET @add_company_id_sql = CONCAT('ALTER TABLE `', tbl, '` ADD COLUMN company_id INT NULL');
        PREPARE stmt FROM @add_company_id_sql;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

CALL add_company_id('addtnl_price_master');
CALL add_company_id('addtnl_price_static_dtls');
CALL add_company_id('admin_menus');
CALL add_company_id('admin_role');
CALL add_company_id('admin_role_menu_map');
CALL add_company_id('admin_user');
CALL add_company_id('admin_user_location_mapping');
CALL add_company_id('admin_user_party_mapping');
CALL add_company_id('admin_user_role_mapping');
CALL add_company_id('ai_product_tblpartydetails');
CALL add_company_id('groupdtls_report');
CALL add_company_id('jsw_branch_master');
CALL add_company_id('lamination_charges');
CALL add_company_id('lamination_charges_static_data');
CALL add_company_id('location_master');
CALL add_company_id('material_master');
CALL add_company_id('monthly_summary_report');
CALL add_company_id('packing_bucket');
CALL add_company_id('packing_bucket_child');
CALL add_company_id('packing_item');
CALL add_company_id('packing_rate_master');
CALL add_company_id('price_master');
CALL add_company_id('product_address');
CALL add_company_id('product_classification_party');
CALL add_company_id('product_enduser_tags');
CALL add_company_id('product_endusertag_party');
CALL add_company_id('product_instruction');
CALL add_company_id('product_instruction_group');
CALL add_company_id('product_material_grades');
CALL add_company_id('product_packet_classification');
CALL add_company_id('product_packet_classification_13thJuly');
CALL add_company_id('product_part_details');
CALL add_company_id('product_process');
CALL add_company_id('product_rates');
CALL add_company_id('product_status');
CALL add_company_id('product_tbl_delivery_details');
CALL add_company_id('product_tblinwarddocs');
CALL add_company_id('product_tblinwardentry');
CALL add_company_id('product_tblmatdescription');
CALL add_company_id('product_tblpartydetails');
CALL add_company_id('quality_inspection_report');
CALL add_company_id('quality_kqp_dtls');
CALL add_company_id('quality_kqp_partymap');
CALL add_company_id('quality_party_template');
CALL add_company_id('quality_report');
CALL add_company_id('quality_template');
CALL add_company_id('yield_loss_ratio_master');

DROP PROCEDURE add_company_id;

-- Check: every listed table that exists in this database should appear here (47 when all of them exist).
SELECT table_name FROM information_schema.columns
 WHERE table_schema = DATABASE() AND column_name = 'company_id' ORDER BY table_name;
