-- =====================================================================================
-- JSW One – WMS Reports (MySQL 8.0.14+ : CTEs, window functions, LATERAL)
-- 7 detail reports + KPI cards, as per Reports.xlsx
--
-- Parameters : :fromDate , :toDate  (DATE, both inclusive) on each detail report's driving date
-- Units      : weights stored in KG, reported in MT (/1000, 3 dp)
--
-- Column names taken from entities: SalesOrderJswEntity, SalesOrderPacketsJswEntity,
-- SalesOrderAllocationEntity, WarehouseMasterJswEntity, BranchMasterEntity, InwardEntry, Instruction,
-- DeliveryDetails, MaterialMasterJswEntity, Grade/Subgrade/BrandMasterJswEntity, POReceiveDetailsEntity.
--
-- STILL ASSUMED (entities not shared) – confirm table/column names:
--   product_status                 : statusid, statusname  ('IN PROGRESS','READY TO DELIVER',…)
--   product_packet_classification  : classification_id, classification_name
-- Material / grade / subgrade / brand resolved via ie.mm_id → jsw_material_master → jsw_grade/subgrade/brand_master
--       (assumes mm_id is unique in jsw_material_master).
-- TODO columns returned as NULL (no source in schema): seller_name,
--       nd_breach_reason_sku, processing_delay_reason_sku.
-- Defect/Scrap = classification_name LIKE '%SCRAP%'/'%DEFECT%' ; coil status LIKE '%DEFECT%'.
-- Coil-to-Coil vs Processed = processid IS NULL → Coil to Coil (VERIFY against product_process).
-- "… by" columns return user IDs – join your users table if names are needed.
-- =====================================================================================


-- @query purchaseReport
-- 1. PURCHASE (Batch Level) – driving date: coil inward date

				
				create or replace view purchase_batch_level_vw AS
				SELECT
					ie.coilnumber                                             AS coil_number,
					COALESCE(ie.batchnumber, ie.customerbatchid) AS batch_number,
					cst.statusname                                            AS coil_status,
					mm.mm_description                                            AS material_description,
					jg.grade_name                                               AS grade,
					jsg.subgrade_name                                         AS subgrade,
					jb.brand_name                                             AS brand,
					ie.fthickness                                             AS thickness,
					ie.fwidth                                                 AS width,
					wh.ware_house_name                                        AS warehouse,
					wh.city                                                   AS city,
					DATEDIFF(CURDATE(), ie.dreceiveddate)                     AS ageing_days,
					ie.dreceiveddate                                          AS coil_inward_date,
					COALESCE(ie.dbilldate, ie.dinvoicedate)                   AS coil_bill_date,
					CAST(ROUND(COALESCE(ie.fquantity, 0) / 1000, 3) AS DECIMAL(18,3)) AS inward_weight_mt,
					ie.mm_id                                                  AS mmid,
					ie.uts                                                    AS uts,
					ie.ys                                                     AS ys,
					ie.el                                                     AS el,
					COALESCE(po.po_reference, ie.po_id)                                                  AS po_number,
					ie.testcertificatenumber                                  AS tc_number,
					COALESCE(ie.bill_id, ie.vinvoiceno)                   AS bill_number,
					ie.vlorryno                                               AS vehicle_number,
					CAST(NULL AS CHAR(100))                                            AS seller_name,            -- TODO: seller not stored on inward
					ie.remarks                                                AS remarks,
					ie.createdon                                             AS grn_creation_timestamp,
					ie.zoho_sync_stts                                       AS zoho_sync_status,
					CASE WHEN ie.zoho_sync_stts IS NOT NULL THEN ie.updatedon END AS zoho_sync_timestamp,  -- approx: no dedicated column
					ie.dbilldate                                         AS bill_timestamp,         -- date only in schema
					COALESCE(au.user_name, CAST(ie.createdby AS CHAR))                AS grn_created_by,
					ie.npartyid 	as party_id
				FROM product_tblinwardentry ie
				LEFT JOIN product_status cst            ON cst.statusid = ie.vstatus
				LEFT JOIN jsw_material_master mm     ON mm.mm_id = ie.mm_id
				LEFT JOIN jsw_grade_master jg        ON jg.grade_id = mm.grade_id
				LEFT JOIN jsw_subgrade_master jsg    ON jsg.subgrade_id = mm.subgrade_id
				LEFT JOIN jsw_brand_master jb        ON jb.brand_id = mm.brand_id
				LEFT JOIN (SELECT party_id, MIN(ware_house_name) AS ware_house_name, MIN(city) AS city
							 FROM jsw_warehouse_master GROUP BY party_id) wh ON wh.party_id = ie.npartyid
				LEFT JOIN (SELECT po_id, MIN(po_reference) AS po_reference
							 FROM jsw_po_receive_dtls GROUP BY po_id) po ON po.po_id = ie.po_id
				LEFT JOIN admin_user au                 ON au.user_id = ie.createdby
				WHERE COALESCE(ie.isdeleted, 0) = 0
				ORDER BY ie.dreceiveddate DESC, ie.coilnumber;


				  
			Test Query: select * from PURCHASE_BATCH_LEVEL_VW where grn_creation_timestamp BETWEEN '2026-01-01' AND '2026-10-01';
				  
	  

			-- @query purchaseKpi
			SELECT
				CAST(ROUND(COALESCE(SUM(ie.fquantity), 0) / 1000, 3) AS DECIMAL(18,3)) AS mtd_purchase_qty_mt,
				CAST(ROUND(COALESCE(SUM(CASE WHEN UPPER(cst.statusname) LIKE '%DEFECT%' THEN ie.fquantity END), 0) / 1000, 3) AS DECIMAL(18,3)) AS mtd_defective_coils_qty_mt
			FROM product_tblinwardentry ie
			LEFT JOIN product_status cst ON cst.statusid = ie.vstatus
			WHERE COALESCE(ie.isdeleted, 0) = 0
			 AND ie.dreceiveddate BETWEEN '2026-09-01' AND '2026-09-30';


-- @query salesReport
-- 2. SALES (Batch Level) – one row per dispatched packet; driving date: DC creation

			CREATE OR REPLACE VIEW sales_batch_level_vw AS
			SELECT
				ie.coilnumber                                             AS coil_number,
				COALESCE(ie.batchnumber, ie.customerbatchid) AS batch_number,
				mm.mm_description                                            AS material_description,
				jg.grade_name                                               AS grade,
				jsg.subgrade_name                                         AS subgrade,
				jb.brand_name                                             AS brand,
				ie.fthickness                                             AS thickness,
				ie.fwidth                                                 AS width,
				pi.plannedlength                                          AS length,
				wh.ware_house_name                                        AS warehouse,
				wh.city                                                   AS city,
				d.deliveryid                       AS dc_number,
				COALESCE(d.sales_invoice_no, d.customerInvoiceNo) AS sales_invoice_number,
				d.customerInvoiceDate                                            AS sales_invoice_date,
				COALESCE(pi.actualnoofpieces, pi.plannednoofpieces)               AS pieces,
				CAST(ROUND(COALESCE(pi.actualweight, pi.plannedweight, 0) / 1000, 3) AS DECIMAL(18,3)) AS delivery_weight_mt,
				CAST(ROUND(COALESCE(pi.additional_weight, 0) / 1000, 3) AS DECIMAL(18,3)) AS additional_weight_mt,
				pc.classification_name                                    AS classification,
				ie.mm_id                                                  AS mmid,
				d.vehicleno                                               AS vehicle_number,
				ie.dinvoicedate                                           AS coil_purchase_date,
				d.inv_adj_remarks                                                 AS remarks,
				so.refno                                                  AS so_id,
				so.socreatedate                                           AS so_date,
				d.createdon                                              AS dc_creation_timestamp,
				COALESCE(d.zoho_sync_stts, ap.zoho_sync_stts) AS zoho_sync_status,
				CASE WHEN d.zoho_sync_stts IS NOT NULL THEN d.updatedon ELSE ap.zoho_sync_ts END AS zoho_sync_timestamp,  -- approx
				d.tally_date                                       AS invoice_timestamp,      -- VERIFY: tally_date = sent to ERP
				CASE WHEN pi.processid IS NULL THEN 'Coil to Coil' ELSE 'Processed' END AS coil_to_coil_or_processed , -- VERIFY process rule
				COALESCE(au.user_name, CAST(d.createdby AS CHAR))                AS dc_created_by,
				ie.npartyid 	as party_id
			FROM product_instruction pi
			JOIN product_tbl_delivery_details d         ON d.deliveryid = pi.deliveryid AND COALESCE(d.isdeleted, 0) = 0
			JOIN product_tblinwardentry ie          ON ie.inwardentryid = pi.inwardid
			LEFT JOIN jsw_material_master mm     ON mm.mm_id = ie.mm_id
			LEFT JOIN jsw_grade_master jg        ON jg.grade_id = mm.grade_id
			LEFT JOIN jsw_subgrade_master jsg    ON jsg.subgrade_id = mm.subgrade_id
			LEFT JOIN jsw_brand_master jb        ON jb.brand_id = mm.brand_id
			LEFT JOIN product_packet_classification pc ON pc.classification_id = pi.packet_classification_id
			LEFT JOIN (SELECT party_id, MIN(ware_house_name) AS ware_house_name, MIN(city) AS city
						 FROM jsw_warehouse_master GROUP BY party_id) wh ON wh.party_id = ie.npartyid
			LEFT JOIN (SELECT instruction_id,
							  MIN(so_child_id)   AS so_child_id,
							  MAX(zoho_sync_stts) AS zoho_sync_stts,
							  MAX(CASE WHEN zoho_sync_stts IS NOT NULL THEN updated_on END) AS zoho_sync_ts
						 FROM jsw_sales_order_allocation
						WHERE instruction_id IS NOT NULL
						GROUP BY instruction_id) ap ON ap.instruction_id = pi.instructionid
			LEFT JOIN jsw_sales_order_child soc     ON soc.so_child_id = ap.so_child_id
			LEFT JOIN jsw_sales_order so            ON so.so_id = soc.so_id
			LEFT JOIN admin_user au                 ON au.user_id = d.createdby
			WHERE COALESCE(pi.isdeleted, 0) = 0 
			ORDER BY d.createdon DESC, ie.coilnumber;

			select * from SALES_BATCH_LELEL_VW where dc_creation_timestamp BETWEEN '2026-09-01' AND '2026-09-30';


			-- @query salesKpi
			SELECT
				CAST(ROUND(COALESCE(SUM(CASE WHEN d.createdon >= DATE_FORMAT(CURDATE(), '%Y-%m-01') THEN w END), 0) / 1000, 3) AS DECIMAL(18,3)) AS mtd_sales_qty_mt,
				CAST(ROUND(COALESCE(SUM(CASE WHEN d.createdon >= CURDATE() - INTERVAL 1 DAY AND d.createdon < CURDATE() THEN w END), 0) / 1000, 3) AS DECIMAL(18,3)) AS t1_sales_qty_mt,
				CAST(ROUND(COALESCE(SUM(CASE WHEN d.createdon >= DATE_FORMAT(CURDATE(), '%Y-%m-01') AND processed = 1 THEN w END), 0) / 1000, 3) AS DECIMAL(18,3)) AS mtd_processed_sales_qty_mt,
				CAST(ROUND(COALESCE(SUM(CASE WHEN d.createdon >= CURDATE() - INTERVAL 1 DAY AND d.createdon < CURDATE() AND processed = 1 THEN w END), 0) / 1000, 3) AS DECIMAL(18,3)) AS t1_processed_sales_qty_mt
			FROM (
				SELECT pi.deliveryid,
					   COALESCE(pi.actualweight, pi.plannedweight, 0)      AS w,
					   CASE WHEN pi.processid IS NULL THEN 0 ELSE 1 END    AS processed      -- VERIFY process rule
				  FROM product_instruction pi
				 WHERE COALESCE(pi.isdeleted, 0) = 0 AND pi.deliveryid IS NOT NULL
			) x
			JOIN product_tbl_delivery_details d ON d.deliveryid = x.deliveryid
			WHERE d.createdon BETWEEN '2026-09-01' AND '2026-09-30';


-- @query stockReport
-- 3. STOCK (Batch Level) – every coil with balance > 0 (as on today; no date filter)

			 create or replace view stock_batch_level_vw as 
			 WITH pkt AS (
				SELECT pi.inwardid,
					   SUM(CASE WHEN pi.deliveryid IS NOT NULL THEN COALESCE(pi.actualweight, pi.plannedweight, 0) ELSE 0 END) AS dispatched_wt,
					   SUM(CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'IN PROGRESS'      THEN COALESCE(pi.plannedweight, 0) ELSE 0 END) AS wip_wt,
					   SUM(CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'READY TO DELIVER' THEN COALESCE(pi.actualweight, pi.plannedweight, 0) ELSE 0 END) AS fg_wt,
					   SUM(CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'READY TO DELIVER' THEN COALESCE(pi.actualnoofpieces, pi.plannednoofpieces, 0) ELSE 0 END) AS fg_pcs,
					   GROUP_CONCAT(DISTINCT CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'READY TO DELIVER' THEN pi.plannedlength END ORDER BY pi.plannedlength SEPARATOR ', ') AS fg_length,
					   GROUP_CONCAT(DISTINCT CASE WHEN pi.deliveryid IS NULL THEN pc.classification_name END SEPARATOR ', ') AS classification,
					   MIN(CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'READY TO DELIVER' THEN pi.finished_date END) AS fg_date
				  FROM product_instruction pi
				  LEFT JOIN product_status pst ON pst.statusid = pi.status
				  LEFT JOIN product_packet_classification pc ON pc.classification_id = pi.packet_classification_id
				 WHERE COALESCE(pi.isdeleted, 0) = 0
				   AND NOT EXISTS (SELECT 1 FROM product_instruction c                 -- leaf packets only (avoid slit→cut double count)
									WHERE c.parentinstructionid = pi.instructionid AND COALESCE(c.isdeleted, 0) = 0)
				 GROUP BY pi.inwardid
			)
			SELECT
				COALESCE(ie.batchnumber, ie.customerbatchid) AS batch_number,
				ie.coilnumber                                             AS coil_number,
				cst.statusname                                            AS coil_status,
				mm.mm_description                                            AS material_description,
				jg.grade_name                                               AS grade,
				jsg.subgrade_name                                         AS subgrade,
				jb.brand_name                                             AS brand,
				ie.fthickness                                             AS thickness,
				ie.fwidth                                                 AS width,
				ie.flength                                                AS length,
				wh.ware_house_name                                        AS warehouse,
				wh.city                                                   AS city,
				DATEDIFF(CURDATE(), ie.dreceiveddate)                     AS ageing_days,
				ie.dreceiveddate                                          AS coil_inward_date,
				ie.dinvoicedate                                           AS coil_invoice_date,
				CAST(ROUND(COALESCE(ie.fquantity, 0) / 1000, 3) AS DECIMAL(18,3))                               AS inward_weight_mt,
				CAST(ROUND(COALESCE(p.dispatched_wt, 0) / 1000, 3) AS DECIMAL(18,3))                            AS dispatched_weight_mt,
				CAST(ROUND((COALESCE(ie.fquantity, 0) - COALESCE(p.dispatched_wt, 0)) / 1000, 3) AS DECIMAL(18,3)) AS instock_weight_mt,
				p.fg_length                                               AS fg_length,
				CAST(ROUND(COALESCE(p.fg_wt, 0) / 1000, 3) AS DECIMAL(18,3))                                    AS fg_weight_mt,
				COALESCE(p.fg_pcs, 0)                                     AS fg_pieces,
				p.classification                                          AS classification,
				CAST(ROUND(COALESCE(ie.fpresent, 0) / 1000, 3) AS DECIMAL(18,3))                                AS unprocessed_weight_mt,
				CAST(ROUND(COALESCE(p.wip_wt, 0) / 1000, 3) AS DECIMAL(18,3))                                   AS wip_weight_mt,
				ie.mm_id                                                  AS mmid,
				ie.uts                                                    AS uts,
				ie.ys                                                     AS ys,
				ie.el                                                     AS el,
				p.fg_date                                                 AS fg_date,
				ie.npartyid 	as party_id,
				DATEDIFF(CURDATE(), p.fg_date)                            AS fg_age_days
			FROM product_tblinwardentry ie
			LEFT JOIN pkt p                         ON p.inwardid = ie.inwardentryid
			LEFT JOIN product_status cst            ON cst.statusid = ie.vstatus
			LEFT JOIN jsw_material_master mm     ON mm.mm_id = ie.mm_id
			LEFT JOIN jsw_grade_master jg        ON jg.grade_id = mm.grade_id
			LEFT JOIN jsw_subgrade_master jsg    ON jsg.subgrade_id = mm.subgrade_id
			LEFT JOIN jsw_brand_master jb        ON jb.brand_id = mm.brand_id
			LEFT JOIN (SELECT party_id, MIN(ware_house_name) AS ware_house_name, MIN(city) AS city
						 FROM jsw_warehouse_master GROUP BY party_id) wh ON wh.party_id = ie.npartyid
			WHERE COALESCE(ie.isdeleted, 0) = 0
			  AND COALESCE(ie.fquantity, 0) - COALESCE(p.dispatched_wt, 0) > 0
			ORDER BY ageing_days DESC, ie.coilnumber;
			
			
			
			select * from SALES_BATCH_LELEL_VW where dc_creation_timestamp BETWEEN '2026-09-01' AND '2026-10-01';


			-- @query stockKpi
			WITH pkt AS (
				SELECT pi.inwardid,
					   SUM(CASE WHEN pi.deliveryid IS NOT NULL THEN COALESCE(pi.actualweight, pi.plannedweight, 0) ELSE 0 END) AS dispatched_wt,
					   SUM(CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'READY TO DELIVER'
								 AND NOT (UPPER(COALESCE(pc.classification_name, '')) LIKE '%SCRAP%' OR UPPER(COALESCE(pc.classification_name, '')) LIKE '%DEFECT%')
								THEN COALESCE(pi.actualweight, pi.plannedweight, 0) ELSE 0 END) AS sellable_fg_wt
				  FROM product_instruction pi
				  LEFT JOIN product_status pst ON pst.statusid = pi.status
				  LEFT JOIN product_packet_classification pc ON pc.classification_id = pi.packet_classification_id
				 WHERE COALESCE(pi.isdeleted, 0) = 0
				   AND NOT EXISTS (SELECT 1 FROM product_instruction c
									WHERE c.parentinstructionid = pi.instructionid AND COALESCE(c.isdeleted, 0) = 0)
				 GROUP BY pi.inwardid
			),
			stk AS (
				SELECT
					SUM(GREATEST(COALESCE(ie.fquantity, 0) - COALESCE(p.dispatched_wt, 0), 0))                      AS current_stock,
					SUM(COALESCE(p.sellable_fg_wt, 0))                                                               AS sellable_fg,
					SUM(CASE WHEN UPPER(COALESCE(cst.statusname, '')) LIKE '%DEFECT%' THEN 0 ELSE COALESCE(ie.fpresent, 0) END) AS coil_stock
				  FROM product_tblinwardentry ie
				  LEFT JOIN pkt p ON p.inwardid = ie.inwardentryid
				  LEFT JOIN product_status cst ON cst.statusid = ie.vstatus
				 WHERE COALESCE(ie.isdeleted, 0) = 0
			),
			sale3m AS (
				SELECT SUM(COALESCE(pi.actualweight, pi.plannedweight, 0)) / 3 AS avg_monthly_sale
				  FROM product_instruction pi
				  JOIN product_tbl_delivery_details d ON d.deliveryid = pi.deliveryid
				 WHERE COALESCE(pi.isdeleted, 0) = 0
				   AND d.createdon >= DATE_FORMAT(CURDATE(), '%Y-%m-01') - INTERVAL 3 MONTH     -- last 3 completed months
				   AND d.createdon <  DATE_FORMAT(CURDATE(), '%Y-%m-01')
			)
			SELECT
				CAST(ROUND(stk.current_stock / 1000, 3) AS DECIMAL(18,3))  AS total_current_stock_mt,
				CAST(ROUND(stk.sellable_fg   / 1000, 3) AS DECIMAL(18,3))  AS sellable_fg_stock_mt,
				CAST(ROUND(stk.coil_stock    / 1000, 3) AS DECIMAL(18,3))  AS coil_stock_mt,
				CAST(ROUND(stk.current_stock * 30 / NULLIF(sale3m.avg_monthly_sale, 0), 1) AS DECIMAL(18,1)) AS days_on_hand
			FROM stk CROSS JOIN sale3m;

-- @query openOrdersReport
-- 4. OPEN ORDERS (SKU Level) – driving date: SO create date

		
			CREATE OR REPLACE VIEW open_orders_sku_level AS
			WITH alloc AS (
				SELECT soa.so_child_id,
					   GROUP_CONCAT(DISTINCT ie.coilnumber ORDER BY ie.coilnumber SEPARATOR ', ') AS allocated_coil,
					   GROUP_CONCAT(DISTINCT p.partyname  ORDER BY p.partyname  SEPARATOR ', ') AS processing_centre,
					   SUM(COALESCE(soa.allocated_soqty, 0))                                     AS allocated_qty,
					   MAX(soa.allocation_date)                                                   AS allocation_ts,
					   GROUP_CONCAT(DISTINCT soa.allocation_by SEPARATOR ', ')                    AS allocated_by
				  FROM jsw_sales_order_allocation soa
				  LEFT JOIN product_tblinwardentry ie   ON ie.inwardentryid = soa.inward_entry_id
				  LEFT JOIN product_tblpartydetails p   ON p.npartyid = ie.npartyid
				 GROUP BY soa.so_child_id
			),
			jw AS (
				SELECT a.so_child_id,
					   MIN(pi.createdon)       AS jw_release_ts,
					   MIN(pi.instructiondate)  AS planned_processing_ts,
					   MAX(pi.finished_date)    AS finish_cutting_ts,
					   SUM(CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'IN PROGRESS'      THEN COALESCE(pi.plannedweight, 0) ELSE 0 END) AS wip_qty,
					   SUM(CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'READY TO DELIVER' THEN COALESCE(pi.actualweight, pi.plannedweight, 0) ELSE 0 END) AS ready_qty
				  FROM (SELECT DISTINCT so_child_id, instruction_id
						  FROM jsw_sales_order_allocation WHERE instruction_id IS NOT NULL) a
				  JOIN product_instruction pi  ON pi.instructionid = a.instruction_id
				  LEFT JOIN product_status pst ON pst.statusid = pi.status
				 WHERE COALESCE(pi.isdeleted, 0) = 0
				 GROUP BY a.so_child_id
			),
			so_reason AS (
				SELECT so_id,
					   GROUP_CONCAT(DISTINCT NULLIF(TRIM(special_instructions), '') SEPARATOR '; ') AS so_delay_reason
				  FROM jsw_sales_order_child
				 WHERE COALESCE(is_deleted, 0) = 0
				 GROUP BY so_id
			),
			base AS (
				SELECT
					br.branch_name                                                            AS region,
					so.so_id                                                                  AS so_pk,
					so.refno                                                                  AS so_id_ref,
					so.bizsegment                                                             AS sales_channel,
					so.deliverymethod                                                         AS delivery_type,
					COALESCE(so.order_confirmation_time, so.socreatedate)                     AS so_timestamp,
					DATEDIFF(so.expected_delivery_date, so.socreatedate)                      AS delivery_timeline,
					so.expected_delivery_date                                                 AS estimated_delivery_date,
					soc.material_name                                                         AS sku_description,
					CAST(NULLIF(TRIM(soc.number_of_sheets), '') AS DECIMAL(18,0))             AS order_qty_sheets,
					CAST(ROUND(COALESCE(soc.soqty, 0) / 1000, 3) AS DECIMAL(18,3))            AS order_qty_mt,
					CAST(ROUND(COALESCE(soc.quantity_invoiced, 0) / 1000, 3) AS DECIMAL(18,3)) AS invoiced_qty_mt,
					CAST(ROUND(GREATEST(COALESCE(soc.soqty, 0) - COALESCE(soc.quantity_invoiced, 0), 0) / 1000, 3) AS DECIMAL(18,3)) AS bti_qty_mt,
					so.zoho_status                                                            AS zoho_status,
					COALESCE(a.processing_centre,
							 (SELECT part.partyname FROM jsw_warehouse_master wh
								JOIN product_tblpartydetails part ON part.npartyid = wh.party_id
							   WHERE wh.ware_house_id = soc.wearhouse_id LIMIT 1))             AS processing_centre,
					a.allocated_coil                                                          AS allocated_coil,
					CAST(ROUND(COALESCE(a.allocated_qty, soc.allocated_soqty, 0) / 1000, 3) AS DECIMAL(18,3)) AS allocated_qty_mt,
					so.typeofsupply                                                           AS packing_mode,
					so.special_delivery_instructions                                          AS sdi,
					so.likely_material_date                                                   AS likely_mrd,
					so.standard_material_date                                                 AS standard_mrd,
					soc.allocated_stts                                                        AS wms_status_sku,
					so.allocated_stts                                                         AS wms_status_so,
					DATEDIFF(so.likely_material_date, so.standard_material_date)              AS delay_days,
					soc.special_instructions                                                  AS delay_reason_sku,
					so.remarks                                                                AS delay_comments_sku,
					sr.so_delay_reason                                                        AS delay_reason_so,
					so.remarks                                                                AS delay_comments_so,
					so.supplysource                                                           AS order_type,             -- VERIFY source of "Order Type"
					COALESCE(a.allocation_ts, soc.allocation_date)                            AS allocation_timestamp,
					j.jw_release_ts                                                           AS job_work_release_timestamp,
					j.planned_processing_ts                                                   AS planned_processing_timestamp,
					j.finish_cutting_ts                                                       AS finish_cutting_timestamp,
					CAST(ROUND(COALESCE(j.wip_qty, 0) / 1000, 3) AS DECIMAL(18,3))            AS wip_qty_mt,
					so.socreatedate,
					CAST(ROUND(COALESCE(j.ready_qty, 0) / 1000, 3) AS DECIMAL(18,3))          AS ready_qty_mt,
					CAST(NULL AS CHAR(255))                                                   AS nd_breach_reason_sku,     -- no source column yet
					CAST(NULL AS CHAR(255))                                                   AS processing_delay_reason_sku, -- no source column yet
					COALESCE(a.allocated_by, soc.allocation_by)                               AS allocated_by
				FROM jsw_sales_order_child soc
				JOIN jsw_sales_order so           ON so.so_id = soc.so_id
				LEFT JOIN jsw_branch_master br    ON br.branch_id = so.branch_id
				LEFT JOIN alloc a                 ON a.so_child_id = soc.so_child_id
				LEFT JOIN jw j                    ON j.so_child_id = soc.so_child_id
				LEFT JOIN so_reason sr            ON sr.so_id = so.so_id
				WHERE COALESCE(so.is_deleted, 0) = 0
				  AND COALESCE(soc.is_deleted, 0) = 0
				  AND COALESCE(soc.quantity_invoiced, 0) < COALESCE(soc.soqty, 0)                 -- open = not fully invoiced
				  AND COALESCE(so.zoho_status, '') NOT IN ('closed', 'void', 'cancelled')         -- VERIFY status values
				--  AND so.socreatedate >= :fromDate
				--  AND so.socreatedate <  DATE_ADD(:toDate, INTERVAL 1 DAY)
			)
			SELECT
				region, so_id_ref AS so_id, sales_channel, delivery_type, so_timestamp, delivery_timeline,
				estimated_delivery_date, sku_description, order_qty_sheets, order_qty_mt, invoiced_qty_mt, bti_qty_mt,
				socreatedate,zoho_status, processing_centre, allocated_coil, allocated_qty_mt, packing_mode, sdi,
				likely_mrd, standard_mrd, wms_status_sku, wms_status_so,
				CASE WHEN delay_days IS NULL THEN NULL
					 WHEN delay_days <= 0 THEN 'On Time'
					 WHEN delay_days <= 2 THEN '1-2 Days'
					 WHEN delay_days <= 5 THEN '3-5 Days'
					 ELSE '>5 Days' END                                                          AS delay_bucket_sku,
				delay_reason_sku,
				delay_comments_sku,
				CASE WHEN MAX(CASE WHEN CURDATE() > estimated_delivery_date THEN 1 ELSE 0 END) OVER (PARTITION BY so_pk) = 1 THEN 'ND Breached'
					 WHEN MAX(COALESCE(delay_days, 0)) OVER (PARTITION BY so_pk) > 0 THEN 'Delayed'
					 ELSE 'On Track' END                                                         AS delay_status_so,
				CASE WHEN MAX(delay_days) OVER (PARTITION BY so_pk) IS NULL THEN NULL
					 WHEN MAX(delay_days) OVER (PARTITION BY so_pk) <= 0 THEN 'On Time'
					 WHEN MAX(delay_days) OVER (PARTITION BY so_pk) <= 2 THEN '1-2 Days'
					 WHEN MAX(delay_days) OVER (PARTITION BY so_pk) <= 5 THEN '3-5 Days'
					 ELSE '>5 Days' END                                                          AS delay_bucket_so,
				delay_reason_so,
				delay_comments_so,
				order_type,
				allocation_timestamp,
				job_work_release_timestamp,
				planned_processing_timestamp,
				finish_cutting_timestamp,
				nd_breach_reason_sku,
				processing_delay_reason_sku,
				allocated_by
			FROM base
			ORDER BY so_timestamp DESC, so_id_ref, sku_description;
			
			
			


		-- @query openOrdersKpi
		WITH jw AS (
			SELECT a.so_child_id,
				   SUM(CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'IN PROGRESS'      THEN COALESCE(pi.plannedweight, 0) ELSE 0 END) AS wip_qty,
				   SUM(CASE WHEN pi.deliveryid IS NULL AND pst.statusname = 'READY TO DELIVER' THEN COALESCE(pi.actualweight, pi.plannedweight, 0) ELSE 0 END) AS ready_qty
			  FROM (SELECT DISTINCT so_child_id, instruction_id
					  FROM jsw_sales_order_allocation WHERE instruction_id IS NOT NULL) a
			  JOIN product_instruction pi  ON pi.instructionid = a.instruction_id
			  LEFT JOIN product_status pst ON pst.statusid = pi.status
			 WHERE COALESCE(pi.isdeleted, 0) = 0
			 GROUP BY a.so_child_id
		)
		SELECT
			CAST(ROUND(SUM(GREATEST(COALESCE(soc.soqty, 0) - COALESCE(soc.quantity_invoiced, 0), 0)) / 1000, 3) AS DECIMAL(18,3)) AS current_open_orders_qty_mt,
			CAST(ROUND(SUM(COALESCE(soc.allocated_soqty, 0)) / 1000, 3) AS DECIMAL(18,3))                                          AS allocated_qty_mt,
			CAST(ROUND(SUM(COALESCE(j.wip_qty, 0)) / 1000, 3) AS DECIMAL(18,3))                                                    AS wip_qty_mt,
			CAST(ROUND(SUM(COALESCE(j.ready_qty, 0)) / 1000, 3) AS DECIMAL(18,3))                                                  AS ready_to_deliver_qty_mt,
			CAST(ROUND(SUM(GREATEST(COALESCE(soc.soqty, 0) - COALESCE(soc.allocated_soqty, 0), 0)) / 1000, 3) AS DECIMAL(18,3))   AS pending_allocation_qty_mt
		FROM jsw_sales_order_child soc
		JOIN jsw_sales_order so ON so.so_id = soc.so_id
		LEFT JOIN jw j          ON j.so_child_id = soc.so_child_id
		WHERE COALESCE(so.is_deleted, 0) = 0
		  AND COALESCE(soc.is_deleted, 0) = 0
		  AND COALESCE(soc.quantity_invoiced, 0) < COALESCE(soc.soqty, 0)
		  AND COALESCE(so.zoho_status, '') NOT IN ('closed', 'void', 'cancelled');


-- @query jobOrderReport
-- 5. JOB ORDER PROCESSING (Batch Level) – undelivered leaf packets; driving date: job work release

			 
			create or replace view job_orders_sku_level_vw AS
			SELECT
				COALESCE(ie.batchnumber, ie.customerbatchid)              AS batch_number,
				ie.coilnumber                                             AS coil_number,
				cst.statusname                                            AS coil_status,
				mm.mm_description                                         AS material_description,
				jg.grade_name                                             AS grade,
				jsg.subgrade_name                                         AS subgrade,
				jb.brand_name                                             AS brand,
				ie.fthickness                                             AS thickness,
				ie.fwidth                                                 AS width,
				pi.plannedlength                                          AS length,
				wh.ware_house_name                                        AS warehouse,
				wh.city                                                   AS city,
				pst.statusname                                            AS packet_status,
				DATEDIFF(CURDATE(), ie.dreceiveddate)                     AS coil_ageing_days,
				so.refno                                                  AS so_id,
				CAST(ROUND(COALESCE(ie.fpresent, 0) / 1000, 3) AS DECIMAL(18,3))       AS unprocessed_weight_mt,
				CAST(ROUND(COALESCE(pi.plannedweight, 0) / 1000, 3) AS DECIMAL(18,3))  AS planned_weight_mt,
				pc.classification_name                                    AS classification_tag,
				pi.createdon                                              AS job_work_release_timestamp,
				pi.instructiondate                                        AS planned_processing_timestamp,
				pi.finished_date                                          AS finish_cutting_timestamp,
				so.expected_delivery_date                                 AS planned_dispatch_timestamp,   -- no planned-dispatch column; using SO EDD
				COALESCE(uc.user_name, pi.createdby)                      AS job_work_released_by,
				CASE WHEN pi.finished_date IS NOT NULL
					 THEN COALESCE(uu.user_name, pi.finished_by, pi.updatedby) END AS finish_cutting_by,  -- finished_by; falls back to updatedby for old rows
				CASE WHEN pi.finished_date IS NULL
					 THEN DATEDIFF(CURDATE(), pi.createdon) END           AS ageing_of_job_work_release_days,
				pi.finished_date                                          AS finished_date,
				pi.edit_finish_date                                       AS edit_finish_date,             -- last FGtoFG edit of the finished packet
				ie.npartyid 	as party_id

			FROM product_instruction pi
			JOIN product_tblinwardentry ie             ON ie.inwardentryid = pi.inwardid
			LEFT JOIN product_status pst               ON pst.statusid = pi.status
			LEFT JOIN product_status cst               ON cst.statusid = ie.vstatus
			LEFT JOIN jsw_material_master mm           ON mm.mm_id = ie.mm_id
			LEFT JOIN jsw_grade_master jg              ON jg.grade_id = mm.grade_id
			LEFT JOIN jsw_subgrade_master jsg          ON jsg.subgrade_id = mm.subgrade_id
			LEFT JOIN jsw_brand_master jb              ON jb.brand_id = mm.brand_id
			LEFT JOIN product_packet_classification pc ON pc.classification_id = pi.packet_classification_id
			LEFT JOIN admin_user uc                    ON uc.user_id = pi.createdby                       -- VERIFY admin_user PK / name column
			LEFT JOIN admin_user uu                    ON uu.user_id = COALESCE(pi.finished_by, pi.updatedby) -- VERIFY admin_user PK / name column
			LEFT JOIN (SELECT party_id, MIN(ware_house_name) AS ware_house_name, MIN(city) AS city
						 FROM jsw_warehouse_master GROUP BY party_id) wh ON wh.party_id = ie.npartyid
			LEFT JOIN (SELECT instruction_id, MIN(so_child_id) AS so_child_id
						 FROM jsw_sales_order_allocation WHERE instruction_id IS NOT NULL
						GROUP BY instruction_id) ap   ON ap.instruction_id = pi.instructionid
			LEFT JOIN jsw_sales_order_child soc        ON soc.so_child_id = ap.so_child_id
			LEFT JOIN jsw_sales_order so               ON so.so_id = soc.so_id
			WHERE COALESCE(pi.isdeleted, 0) = 0
			  AND pi.deliveryid IS NULL
			  AND NOT EXISTS (SELECT 1 FROM product_instruction c
							   WHERE c.parentinstructionid = pi.instructionid AND COALESCE(c.isdeleted, 0) = 0)
			  -- AND pi.createdon  BETWEEN '2026-09-01' AND '2026-10-01'
			ORDER BY pi.createdon, ie.coilnumber;





			-- @query jobOrderKpi
			SELECT
				CAST(ROUND(SUM(CASE WHEN pst.statusname = 'IN PROGRESS' THEN COALESCE(pi.plannedweight, 0) ELSE 0 END) / 1000, 3) AS DECIMAL(18,3)) AS wip_qty_mt,
				CAST(ROUND(SUM(CASE WHEN pst.statusname = 'IN PROGRESS' THEN COALESCE(pi.plannedweight, 0) * DATEDIFF(CURDATE(), pi.createdon) END)
						 / NULLIF(SUM(CASE WHEN pst.statusname = 'IN PROGRESS' THEN COALESCE(pi.plannedweight, 0) END), 0), 1) AS DECIMAL(18,1)) AS wavg_ageing_job_work_release_days,
				CAST(ROUND(SUM(CASE WHEN pst.statusname = 'READY TO DELIVER' THEN COALESCE(pi.actualweight, pi.plannedweight, 0) ELSE 0 END) / 1000, 3) AS DECIMAL(18,3)) AS ready_to_deliver_qty_mt,
				CAST(ROUND(SUM(CASE WHEN pst.statusname = 'READY TO DELIVER' THEN COALESCE(pi.actualweight, pi.plannedweight, 0) * DATEDIFF(CURDATE(), COALESCE(pi.finished_date, pi.updatedon)) END)
						 / NULLIF(SUM(CASE WHEN pst.statusname = 'READY TO DELIVER' THEN COALESCE(pi.actualweight, pi.plannedweight, 0) END), 0), 1) AS DECIMAL(18,1)) AS wavg_ageing_ready_to_deliver_days
			FROM product_instruction pi
			LEFT JOIN product_status pst ON pst.statusid = pi.status
			WHERE COALESCE(pi.isdeleted, 0) = 0
			  AND pi.deliveryid IS NULL
			  AND NOT EXISTS (SELECT 1 FROM product_instruction c
							   WHERE c.parentinstructionid = pi.instructionid AND COALESCE(c.isdeleted, 0) = 0);


-- @query fifoBreachReport
-- 6. FIFO BREACH (SKU Level) – one row per allocation; driving date: allocation date
--
-- Allocated coil      : soa.inward_entry_id, or the coil of the allocated packet (soa.instruction_id)
-- SKU attributes      : from the SKU's MMID (jsw_sales_order_child.mm_id → jsw_material_master)
-- Older coils (peers) : same warehouse (npartyid) + same RM MMID as the allocated coil
--                       (falls back to thickness + width when coil MMID is blank),
--                       received before the allocated coil and on/before the allocation date,
--                       not DEFECT/SCRAP, and with balance > 0 at allocation time
--                       (inward weight − weight dispatched before allocation)
-- FG>0 same length    : finished leaf packets of the same RM MMID in the same warehouse with
--                       length = SKU length, finished on/before allocation and not dispatched
--                       before allocation, excluding scrap/defect classification
-- =====================================================================================


		create or replace view so_fifo_breach_vw as WITH al AS (
			SELECT soa.so_allocation_id,
				   soa.so_child_id,
				   soa.allocated_soqty,
				   soa.allocation_date,
				   soa.allocation_by,
				   soa.instruction_id,
				   ie.inwardentryid,
				   ie.coilnumber,
				   ie.npartyid,
				   ie.mm_id                                   AS coil_mm_id,
				   ie.fthickness,
				   ie.fwidth,
				   ie.dreceiveddate
			  FROM jsw_sales_order_allocation soa
			  LEFT JOIN product_instruction api   ON api.instructionid = soa.instruction_id
			  JOIN product_tblinwardentry ie      ON ie.inwardentryid = COALESCE(soa.inward_entry_id, api.inwardid)
		   WHERE 1=1
		),
		sku AS (
			SELECT al.so_allocation_id,
				   soc.so_id,
				   soc.mm_id                                  AS sku_mm_id,
				   soc.soqty,
				   COALESCE(smm.length, ipk.plannedlength)    AS sku_length
			  FROM al
			  JOIN jsw_sales_order_child soc      ON soc.so_child_id = al.so_child_id
			  LEFT JOIN jsw_material_master smm   ON smm.mm_id = soc.mm_id
			  LEFT JOIN product_instruction ipk   ON ipk.instructionid = al.instruction_id
		),
		peer AS (
			SELECT al.so_allocation_id,
				   COUNT(*)                                                    AS older_coils_cnt,
				   SUM(COALESCE(ie2.fquantity, 0) - COALESCE(dsp.dispatched_wt, 0)) AS older_coils_qty_kg
			  FROM al
			  JOIN product_tblinwardentry ie2
				ON  ie2.npartyid       = al.npartyid
				AND ie2.inwardentryid <> al.inwardentryid
				AND ie2.dreceiveddate  < al.dreceiveddate
				AND ie2.dreceiveddate <= al.allocation_date
				AND COALESCE(ie2.isdeleted, 0) = 0
				AND (   ie2.mm_id = al.coil_mm_id
					 OR (al.coil_mm_id IS NULL AND ie2.fthickness = al.fthickness AND ie2.fwidth = al.fwidth))
			  LEFT JOIN product_status cst2 ON cst2.statusid = ie2.vstatus
			  LEFT JOIN LATERAL (
					SELECT SUM(COALESCE(pi.actualweight, pi.plannedweight, 0)) AS dispatched_wt
					  FROM product_instruction pi
					  JOIN product_tbl_delivery_details d ON d.deliveryid = pi.deliveryid
					 WHERE pi.inwardid = ie2.inwardentryid
					   AND COALESCE(pi.isdeleted, 0) = 0
					   AND COALESCE(d.isdeleted, 0) = 0
					   AND d.createdon < al.allocation_date
				   ) dsp ON TRUE
			 WHERE UPPER(COALESCE(cst2.statusname, '')) NOT LIKE '%DEFECT%'
			   AND UPPER(COALESCE(cst2.statusname, '')) NOT LIKE '%SCRAP%'
			   AND COALESCE(ie2.fquantity, 0) - COALESCE(dsp.dispatched_wt, 0) > 0
			 GROUP BY al.so_allocation_id
		),
		fg AS (
			SELECT al.so_allocation_id,
				   COUNT(*)                                                   AS fg_cnt,
				   SUM(COALESCE(pf.actualweight, pf.plannedweight, 0))        AS fg_qty_kg
			  FROM al
			  JOIN sku s                          ON s.so_allocation_id = al.so_allocation_id
			  JOIN product_instruction pf         ON pf.plannedlength = s.sku_length
												 AND (al.instruction_id IS NULL OR pf.instructionid <> al.instruction_id)
			  JOIN product_tblinwardentry i3      ON i3.inwardentryid = pf.inwardid
												 AND i3.npartyid = al.npartyid
												 AND (   i3.mm_id = al.coil_mm_id
													  OR (al.coil_mm_id IS NULL AND i3.fthickness = al.fthickness AND i3.fwidth = al.fwidth))
			  LEFT JOIN product_tbl_delivery_details d   ON d.deliveryid = pf.deliveryid
			  LEFT JOIN product_packet_classification pc ON pc.classification_id = pf.packet_classification_id
			 WHERE COALESCE(pf.isdeleted, 0) = 0
			   AND pf.finished_date IS NOT NULL
			   AND pf.finished_date <= al.allocation_date
			   AND (pf.deliveryid IS NULL OR d.createdon > al.allocation_date)
			   AND NOT EXISTS (SELECT 1 FROM product_instruction c                  -- leaf packets only
								WHERE c.parentinstructionid = pf.instructionid AND COALESCE(c.isdeleted, 0) = 0)
			   AND UPPER(COALESCE(pc.classification_name, '')) NOT LIKE '%SCRAP%'
			   AND UPPER(COALESCE(pc.classification_name, '')) NOT LIKE '%DEFECT%'
			 GROUP BY al.so_allocation_id
		)
		SELECT
			br.branch_name                                                        AS region,
			wh.ware_house_name                                                    AS warehouse,
			so.refno                                                              AS so_id,
			COALESCE(so.order_confirmation_time, so.socreatedate)                 AS so_timestamp,
			COALESCE(smm.mm_description, soc.material_name)                       AS material_description,
			jg.grade_name                                                         AS grade,
			jsg.subgrade_name                                                     AS subgrade,
			jb.brand_name                                                         AS brand,
			COALESCE(smm.thickness, al.fthickness)                                AS thickness,
			COALESCE(smm.width, al.fwidth)                                        AS width,
			s.sku_length                                                          AS length,
			s.sku_mm_id                                                           AS mmid,
			CAST(ROUND(COALESCE(s.soqty, 0) / 1000, 3) AS DECIMAL(18,3))          AS sku_ordered_qty_mt,
			al.coilnumber                                                         AS allocated_coil,
			CAST(ROUND(COALESCE(al.allocated_soqty, 0) / 1000, 3) AS DECIMAL(18,3)) AS allocated_qty_mt,
			DATEDIFF(al.allocation_date, al.dreceiveddate)                        AS allocated_coil_ageing_days,
			COALESCE(pr.older_coils_cnt, 0)                                       AS older_coils_available_nos,
			CAST(COALESCE(pr.older_coils_qty_kg, 0) AS DECIMAL(18,3))             AS older_coils_available_qty_kg,
			CASE WHEN COALESCE(f.fg_cnt, 0) > 0 THEN 'Yes' ELSE 'No' END          AS fg_same_length_available,
			al.allocation_date                                                    AS allocation_timestamp,
				COALESCE(au.user_name, CAST(al.allocation_by AS CHAR))                AS allocated_by
		FROM al
		JOIN sku s                              ON s.so_allocation_id = al.so_allocation_id
		JOIN jsw_sales_order_child soc          ON soc.so_child_id = al.so_child_id
		JOIN jsw_sales_order so                 ON so.so_id = soc.so_id
		LEFT JOIN jsw_branch_master br          ON br.branch_id = so.branch_id
		LEFT JOIN jsw_material_master smm       ON smm.mm_id = s.sku_mm_id
		LEFT JOIN jsw_grade_master jg           ON jg.grade_id = smm.grade_id
		LEFT JOIN jsw_subgrade_master jsg       ON jsg.subgrade_id = smm.subgrade_id
		LEFT JOIN jsw_brand_master jb           ON jb.brand_id = smm.brand_id
		LEFT JOIN (SELECT party_id, MIN(ware_house_name) AS ware_house_name
					 FROM jsw_warehouse_master GROUP BY party_id) wh ON wh.party_id = al.npartyid
		LEFT JOIN peer pr                       ON pr.so_allocation_id = al.so_allocation_id
		LEFT JOIN fg f                          ON f.so_allocation_id = al.so_allocation_id
		LEFT JOIN admin_user au                 ON au.user_id = al.allocation_by
		WHERE COALESCE(so.is_deleted, 0) = 0
		  AND COALESCE(soc.is_deleted, 0) = 0
		  -- AND COALESCE(pr.older_coils_cnt, 0) > 0        -- uncomment to list only breach cases
		ORDER BY al.allocation_date DESC, so.refno;
		
		
		select * from SO_FIFO_Breach_VW where so_timestamp between '2026-01-01' and '2026-10-01';



		-- @query fifoBreachKpi
		-- Same peer logic, allocations from start of calendar quarter (QTD covers MTD and T-1)
		WITH al AS (
			SELECT soa.so_allocation_id, soa.allocation_date, ie.inwardentryid, ie.npartyid,
				   ie.mm_id, ie.dreceiveddate
			  FROM jsw_sales_order_allocation soa
			  JOIN product_tblinwardentry ie ON ie.inwardentryid = soa.inward_entry_id
			 WHERE soa.allocation_date >= MAKEDATE(YEAR(CURDATE()), 1) + INTERVAL (QUARTER(CURDATE()) - 1) QUARTER
			   AND soa.allocation_date <  CURDATE() + INTERVAL 1 DAY
		),
		breach AS (
			SELECT al.so_allocation_id, al.allocation_date, al.npartyid
			  FROM al
			 WHERE EXISTS (
				   SELECT 1
					 FROM product_tblinwardentry ie2
					 LEFT JOIN product_status cst2 ON cst2.statusid = ie2.vstatus
					WHERE ie2.npartyid        = al.npartyid
					  AND ie2.mm_id           = al.mm_id
					  AND ie2.inwardentryid  <> al.inwardentryid
					  AND ie2.dreceiveddate   < al.dreceiveddate
					  AND ie2.dreceiveddate  <= al.allocation_date
					  AND COALESCE(ie2.isdeleted, 0) = 0
					  AND UPPER(COALESCE(cst2.statusname, '')) NOT LIKE '%DEFECT%'
					  AND UPPER(COALESCE(cst2.statusname, '')) NOT LIKE '%SCRAP%'
					  AND ie2.fquantity > COALESCE((
							SELECT SUM(COALESCE(pi.actualweight, pi.plannedweight, 0))
							  FROM product_instruction pi
							  JOIN product_tbl_delivery_details d ON d.deliveryid = pi.deliveryid
							 WHERE pi.inwardid = ie2.inwardentryid
							   AND COALESCE(pi.isdeleted, 0) = 0
							   AND d.createdon < al.allocation_date), 0))
		)
		SELECT
			(SELECT COUNT(*) FROM breach WHERE allocation_date >= DATE_FORMAT(CURDATE(), '%Y-%m-01'))                          AS mtd_fifo_breach_cases,
			(SELECT COUNT(*) FROM breach WHERE allocation_date >= CURDATE() - INTERVAL 1 DAY AND allocation_date < CURDATE())   AS t1_fifo_breach_cases,
			(SELECT wh.ware_house_name
			   FROM breach b
			   JOIN (SELECT party_id, MIN(ware_house_name) AS ware_house_name FROM jsw_warehouse_master GROUP BY party_id) wh
				 ON wh.party_id = b.npartyid
			  GROUP BY wh.ware_house_name
			  ORDER BY COUNT(*) DESC
			  LIMIT 1)                                                                                                         AS qtd_top_defaulting_warehouse;


-- @query auditTrailReport
-- 7. AUDIT TRAIL (Packet Level) – one row per leaf packet; driving date: job work release



		CREATE OR REPLACE VIEW audit_trail_packet_level_vw AS 
		SELECT
			ie.coilnumber                                             AS coil_number,
			COALESCE(ie.batchnumber, ie.customerbatchid)              AS batch_number,
			mm.mm_description                                         AS material_description,
			jg.grade_name                                             AS grade,
			jsg.subgrade_name                                         AS subgrade,
			jb.brand_name                                             AS brand,
			ie.fthickness                                             AS thickness,
			ie.fwidth                                                 AS width,
			pi.plannedlength                                          AS length,
			wh.ware_house_name                                        AS warehouse,
			wh.city                                                   AS city,
			ie.createdon                                              AS grn_creation_timestamp,
			ie.dbilldate                                              AS bill_timestamp,              -- date only in schema
			ap.allocation_ts                                          AS allocation_timestamp,
			pi.createdon                                              AS job_work_release_timestamp,
			pi.instructiondate                                        AS planned_processing_timestamp,
			pi.finished_date                                          AS finish_cutting_timestamp,
			so.expected_delivery_date                                 AS planned_dispatch_timestamp,  -- no planned-dispatch column; using SO EDD
			d.createdon                                               AS dc_creation_timestamp,
			d.tally_date                                              AS invoice_timestamp,           -- VERIFY: tally_date = sent to ERP
			pi.instructionid                                          AS packet_number,
			so.refno                                                  AS so_id,
			COALESCE(u_grn.user_name,   ie.createdby)                 AS grn_created_by,
			pi.createdon packet_createdon,
			pi.finished_date                                          AS finished_date,
			pi.edit_finish_date                                       AS edit_finish_date,             -- last FGtoFG edit of the finished packet
			COALESCE(u_alloc.user_name, ap.allocation_by)             AS allocated_by,
			COALESCE(u_jw.user_name,    pi.createdby)                 AS job_work_released_by,
			CASE WHEN pi.finished_date IS NOT NULL
				 THEN COALESCE(u_fin.user_name, pi.finished_by, pi.updatedby) END AS finish_cutting_by,  -- finished_by; falls back to updatedby for old rows
			COALESCE(u_dc.user_name,    d.createdby)                  AS dc_created_by,
			ie.npartyid 	as party_id
		FROM product_instruction pi
		JOIN product_tblinwardentry ie             ON ie.inwardentryid = pi.inwardid
		LEFT JOIN product_tbl_delivery_details d   ON d.deliveryid = pi.deliveryid
		LEFT JOIN jsw_material_master mm           ON mm.mm_id = ie.mm_id
		LEFT JOIN jsw_grade_master jg              ON jg.grade_id = mm.grade_id
		LEFT JOIN jsw_subgrade_master jsg          ON jsg.subgrade_id = mm.subgrade_id
		LEFT JOIN jsw_brand_master jb              ON jb.brand_id = mm.brand_id
		LEFT JOIN (SELECT party_id, MIN(ware_house_name) AS ware_house_name, MIN(city) AS city
					 FROM jsw_warehouse_master GROUP BY party_id) wh ON wh.party_id = ie.npartyid
		LEFT JOIN (SELECT instruction_id,
						  MIN(so_child_id)     AS so_child_id,
						  MAX(allocation_date) AS allocation_ts,
						  MAX(allocation_by)   AS allocation_by
					 FROM jsw_sales_order_allocation
					WHERE instruction_id IS NOT NULL
					GROUP BY instruction_id) ap   ON ap.instruction_id = pi.instructionid
		LEFT JOIN jsw_sales_order_child soc        ON soc.so_child_id = ap.so_child_id
		LEFT JOIN jsw_sales_order so               ON so.so_id = soc.so_id
		LEFT JOIN admin_user u_grn                 ON u_grn.user_id   = ie.createdby               -- VERIFY admin_user PK / name column
		LEFT JOIN admin_user u_alloc               ON u_alloc.user_id = ap.allocation_by
		LEFT JOIN admin_user u_jw                  ON u_jw.user_id    = pi.createdby
		LEFT JOIN admin_user u_fin                 ON u_fin.user_id   = COALESCE(pi.finished_by, pi.updatedby)
		LEFT JOIN admin_user u_dc                  ON u_dc.user_id    = d.createdby
		WHERE COALESCE(pi.isdeleted, 0) = 0
		  AND NOT EXISTS (SELECT 1 FROM product_instruction c
						   WHERE c.parentinstructionid = pi.instructionid AND COALESCE(c.isdeleted, 0) = 0)
		 -- AND pi.createdon >= '2026-09-01'   AND pi.createdon <  '2026-10-01'
		ORDER BY pi.createdon DESC, ie.coilnumber, pi.instructionid;



		select * from AUDIT_TRAIL_PACKET_LEVEL_VW where   packet_createdon between '2026-01-01' and '2026-10-01';
