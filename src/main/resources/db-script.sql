
INSERT INTO users(userid, user_name, `password`, email_id, role_id, enabled) VALUES(1, 'testuser', '$2a$10$WQdZcCN7rE8hauAhm00sC.gHhT/zKMGfTgy8IeX1kVVGXjFeUiMry', 'techurate@gmail.com', 'admin', 1);
commit;
#pwd : admin@123

# CREATE TABLE IF NOT EXISTS `product_company_details` (
#   `id` int NOT NULL AUTO_INCREMENT,
#   `company_name` varchar(255) DEFAULT NULL,
#   `createdby` int DEFAULT NULL,
#   `createdon` datetime(6) DEFAULT NULL,
#   `email` varchar(255) DEFAULT NULL,
#   `gstn` varchar(255) DEFAULT NULL,
#   `updatedby` int DEFAULT NULL,
#   `updatedon` datetime(6) DEFAULT NULL,
#   `address_branch_id` int DEFAULT NULL,
#   `address_office_id` int DEFAULT NULL,
#   PRIMARY KEY (`id`),
#   FOREIGN KEY (`address_branch_id`) REFERENCES `product_address` (`addressid`),
#   FOREIGN KEY (`address_office_id`) REFERENCES `product_address` (`addressid`)
# );

# INSERT INTO ASPEN.PRODUCT_ADDRESS (details,city,state,pincode) values ('101,MG road','Bangalore','Karnataka','560019');
# INSERT INTO ASPEN.PRODUCT_ADDRESS (details,city,state,pincode) values ('234, Whitefield','Bangalore','Karnataka','560020');
# INSERT INTO ASPEN.PRODUCT_COMPANY_DETAILS (id,company_name,createdby,createdon,email,gstn,updatedby,updatedon,address_branch_id,address_office_id)
# values (1,'Aspen Steel',1,null,'gautam-aggarwal@gmail.com','29AABCU9603R1ZJ',1,null,3,4);

# INSERT INTO aspen.product_company_details (id,company_name,createdby,createdon,email,gstn,updatedby,updatedon)
# values (1,'Aspen Steel',1,null,'gautam-aggarwal@gmail.com','29AABCU9603R1ZJ',1,null);
# UPDATE aspen.product_company_details SET address_branch_id = 3,address_office_id = 4 WHERE id = 1;

CREATE TABLE IF NOT EXISTS `product_part_details`
(
    `id`              INT(11)      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    `part_details_id` VARCHAR(255) NOT NULL,
    `target_weight`   FLOAT        ,
    `length`          FLOAT        ,
    `created_by`      int         DEFAULT NULL,
    `created_on`      datetime(6) DEFAULT NULL,
    `updated_by`      int         DEFAULT NULL,
    `updated_on`      datetime(6) DEFAULT NULL,
    `is_deleted`      BIT         DEFAULT 0
);

--ALTER TABLE aspen.product_instruction
--    ADD COLUMN `part_details_id` INT(11),
--    ADD FOREIGN KEY `part_details_id` (part_details_id) REFERENCES aspen.`product_part_details` (id);

ALTER TABLE aspen.product_tblinwardentry ADD COLUMN `available_length` FLOAT;

ALTER TABLE aspen.product_tblinwardentry ADD COLUMN `standard_length` FLOAT NULL AFTER `available_length`;


-- FG (finished goods) stock upload: raw file rows as uploaded + generated MM_ID (/material/importfgdata)
CREATE TABLE IF NOT EXISTS jsw_fg_file_data (
	fg_id              INT NOT NULL AUTO_INCREMENT,
	coil_number        VARCHAR(50),
	customer_batch_id  VARCHAR(50),
	finishing_date     VARCHAR(30),
	current_dt         VARCHAR(30),
	coil_age           VARCHAR(20),
	no_of_pieces       VARCHAR(20),
	material_desc      VARCHAR(100),
	material_grade     VARCHAR(100),
	mother_coil_no     VARCHAR(50),
	tdc_no             VARCHAR(50),
	packet_id          VARCHAR(50),
	thickness          VARCHAR(20),
	actual_width       VARCHAR(20),
	actual_length      VARCHAR(30),
	actual_weight      VARCHAR(20),
	classification_tag VARCHAR(50),
	end_user_tag       VARCHAR(100),
	form               VARCHAR(10),
	mm_id              VARCHAR(50),
	mm_description     VARCHAR(255),
	row_no             INT,
	upload_status      VARCHAR(10),
	error_message      VARCHAR(500),
	filename           VARCHAR(255),
	created_by         INT,
	created_on         DATETIME,
	updated_on         DATETIME,
	PRIMARY KEY (fg_id),
	KEY idx_fg_coil_packet (coil_number, packet_id),
	KEY idx_fg_mm_id (mm_id),
	KEY idx_fg_mm_description (mm_description),
	KEY idx_fg_product (material_desc, form, material_grade)
);

-- coil number of the FG row that created / last updated the MM_ID (/material/importfgdata)
ALTER TABLE jsw_material_master ADD COLUMN coil_number VARCHAR(50);

-- audit of packets removed by /delivery/deleteDC
CREATE TABLE IF NOT EXISTS product_delivery_delete_audit (
	audit_id              INT NOT NULL AUTO_INCREMENT,
	delivery_id           INT,
	instruction_id        INT,
	inward_id             INT,
	coil_number           VARCHAR(100),
	actual_weight         FLOAT,
	fpresent_before       FLOAT,
	fpresent_after        FLOAT,
	instock_weight_before FLOAT,
	instock_weight_after  FLOAT,
	deleted_by            INT,
	deleted_on            DATETIME,
	PRIMARY KEY (audit_id),
	KEY idx_dda_delivery_id (delivery_id),
	KEY idx_dda_inward_id (inward_id)
);
-- item tag / OD / NB captured per packet on /instruction/save and /instruction/update
ALTER TABLE product_instruction ADD COLUMN item_tag VARCHAR(100), ADD COLUMN od FLOAT, ADD COLUMN nb FLOAT;
-- last edit of a finished packet (FGtoFG finish on PUT /instruction/update); finished_date keeps the original finish
ALTER TABLE product_instruction ADD COLUMN edit_finish_date DATETIME NULL AFTER finished_by;
