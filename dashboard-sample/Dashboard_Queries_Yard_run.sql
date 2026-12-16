-- =====================================================================================
--  RUNNABLE COPY of Dashboard_Queries_Yard.sql (generated). Named parameters are replaced
--  by MySQL session variables so the file runs as-is in Workbench or DashboardSampleRunner.
--  NOTE: Step 0 runs CREATE OR REPLACE VIEW yard_stock_base_vw on the target database.
-- =====================================================================================

-- @query params_page27   (page 27 runs with all filters = All)
SET @region = NULL, @state = NULL, @partyId = NULL, @matId = NULL, @customerId = NULL,
    @topN = 10, @statusId = NULL, @searchText = '',
    @fromDate = CURDATE() - INTERVAL 30 DAY, @toDate = CURDATE();

-- =====================================================================================
--  JSW Yard Digitisation – Dashboard queries
--    PRD page 27 "Inventory Visibility"  and  page 28 "Yard Overview"
--  MySQL 8 (CTEs + window functions, same as existing Report_Qieries_JSW_SO.sql).
--
--  BASE TABLE : product_tblinwardentry  (entity InwardEntry)  and its mapped child tables
--  -----------------------------------------------------------------------------------
--   InwardEntry field          column                     child table (entity)
--   party                      npartyid                   product_tblpartydetails (Party: partyname, region)
--     party.address1           address1                     -> product_address (Address: city, state)
--   material                   nmatid                     product_tblmatdescription (Material: vdescription)
--   materialGrade              materialgradeid            product_material_grades (MaterialGrade: gradename)
--   endUserTagsEntity          enduser_tag_id             product_enduser_tags (EndUserTagsEntity: tag_name)
--   packetClassification       packet_classification_id   product_packet_classification
--   status                     vstatus                    product_status (Status: statusname)
--   instructions               inwardentryid              product_instruction (Instruction)  -- packets
--     instruction.deliveryDetails deliveryid                -> product_tbl_delivery_details (DeliveryDetails)
--
--  DASHBOARD DIMENSIONS
--   Location / Yard  = Party (npartyid, partyname)
--   State            = product_address.state  (party.address1)
--   Region           = product_tblpartydetails.region  (North/West/East/South/Central;
--                      NULL/blank shown as 'Unmapped')
--   Material desc    = product_tblmatdescription.vdescription
--   Customer         = product_enduser_tags.tag_name
--   Stock qty        = fpresent (kg)    Available = fpresent - allocated_soqty
--   Ageing           = DATEDIFF(CURDATE(), dreceiveddate)
--   kg / 1000 = MT
--
--  5 FILTERS (pass NULL for "All")
--   @region      product_tblpartydetails.region ('North' | 'West' | 'East' | 'South' | 'Central')
--   @state       product_address.state
--   @partyId     npartyid                    -- mandatory on page 28
--   @matId       nmatid
--   @customerId  enduser_tag_id
-- =====================================================================================


-- =====================================================================================
-- STEP 0 – BASE VIEW (create once). One row per coil currently in stock at a location.
--          Every dashboard query below reads from this view.
-- =====================================================================================
CREATE OR REPLACE VIEW yard_stock_base_vw AS
SELECT
    ie.inwardentryid,
    ie.coilnumber,
    ie.customerbatchid,
    ie.batchnumber,
    -- location (Party -> Address)
    ie.npartyid                                                         AS party_id,
    p.partyname                                                         AS location_name,
    p.contactname                                                       AS location_contact,
    p.contactnumber                                                     AS location_contact_no,
    a.city,
    a.state,
    COALESCE(NULLIF(TRIM(p.region), ''), 'Unmapped')                    AS region,
    -- material
    ie.nmatid                                                           AS mat_id,
    m.vdescription                                                      AS material_desc,
    ie.materialgradeid                                                  AS grade_id,
    g.gradename                                                         AS grade,
    -- customer
    ie.enduser_tag_id                                                   AS customer_id,
    t.tag_name                                                          AS customer,
    -- status / classification
    ie.vstatus                                                          AS status_id,
    s.statusname                                                        AS status,
    pc.classification_name                                              AS classification,
    -- size & weights
    ie.fthickness, ie.fwidth, ie.flength,
    COALESCE(ie.fquantity, 0)                                           AS inward_kg,
    COALESCE(ie.fpresent, 0)                                            AS stock_kg,
    COALESCE(ie.allocated_soqty, 0)                                     AS allocated_kg,
    GREATEST(COALESCE(ie.fpresent, 0) - COALESCE(ie.allocated_soqty, 0), 0) AS avail_kg,
    -- dates
    ie.dreceiveddate,
    DATEDIFF(CURDATE(), ie.dreceiveddate)                               AS ageing_days,
    ie.vlorryno
FROM product_tblinwardentry ie
LEFT JOIN product_tblpartydetails       p  ON p.npartyid           = ie.npartyid
LEFT JOIN product_address               a  ON a.addressid          = p.address1
LEFT JOIN product_tblmatdescription     m  ON m.nmatid             = ie.nmatid
LEFT JOIN product_material_grades       g  ON g.gradeid            = ie.materialgradeid
LEFT JOIN product_enduser_tags          t  ON t.tag_id             = ie.enduser_tag_id
LEFT JOIN product_status                s  ON s.statusid           = ie.vstatus
LEFT JOIN product_packet_classification pc ON pc.classification_id = ie.packet_classification_id
WHERE COALESCE(ie.isdeleted, 0) = 0
  AND ie.vstatus <> 4                      -- 4 = DELIVERED
  AND COALESCE(ie.fpresent, 0) > 0;

--  Standard filter block used by every query (v = yard_stock_base_vw):
--     AND (@region     IS NULL OR v.region      = @region)
--     AND (@state      IS NULL OR v.state       = @state)
--     AND (@partyId    IS NULL OR v.party_id    = @partyId)
--     AND (@matId      IS NULL OR v.mat_id      = @matId)
--     AND (@customerId IS NULL OR v.customer_id = @customerId)


-- =====================================================================================
-- FILTER DROPDOWNS (page 27 + page 28)
-- =====================================================================================

-- @query filterRegions
SELECT DISTINCT p.region
  FROM product_tblpartydetails p
 WHERE COALESCE(p.isdeleted, 0) = 0
   AND p.region IS NOT NULL AND TRIM(p.region) <> ''
 ORDER BY p.region;

-- @query filterStates      (cascades from region)
SELECT DISTINCT a.state
  FROM product_tblpartydetails p
  JOIN product_address a ON a.addressid = p.address1
 WHERE COALESCE(p.isdeleted, 0) = 0
   AND a.state IS NOT NULL AND TRIM(a.state) <> ''
   AND (@region IS NULL OR p.region = @region)
 ORDER BY a.state;

-- @query filterLocations   (cascades from region + state)
SELECT p.npartyid AS party_id, p.partyname AS location_name, p.region, a.city, a.state
  FROM product_tblpartydetails p
  LEFT JOIN product_address a ON a.addressid = p.address1
 WHERE COALESCE(p.isdeleted, 0) = 0
   AND (@region IS NULL OR p.region = @region)
   AND (@state  IS NULL OR a.state  = @state)
 ORDER BY p.partyname;

-- @query filterMaterials
SELECT nmatid AS mat_id, vdescription AS material_desc
  FROM product_tblmatdescription WHERE COALESCE(isdeleted, 0) = 0 ORDER BY vdescription;

-- @query filterCustomers
SELECT tag_id AS customer_id, tag_name AS customer FROM product_enduser_tags ORDER BY tag_name;


-- =====================================================================================
-- PAGE 27 – INVENTORY VISIBILITY
-- =====================================================================================

-- -------------------------------------------------------------------------------------
-- 1. TOTALS based on the 5 filters
--    Total Quantity | Available Quantity (% of total) | Recent Stock (<7 days)
--    Oldest Stock (90+ days) | Total Location | Total Customer
-- -------------------------------------------------------------------------------------
-- @query inventoryTotals
SELECT
    CAST(ROUND(COALESCE(SUM(v.stock_kg), 0) / 1000, 3) AS DECIMAL(18,3))                          AS total_quantity_mt,
    CAST(ROUND(COALESCE(SUM(v.avail_kg), 0) / 1000, 3) AS DECIMAL(18,3))                          AS available_quantity_mt,
    CAST(ROUND(SUM(v.avail_kg) * 100 / NULLIF(SUM(v.stock_kg), 0), 1) AS DECIMAL(5,1))           AS available_pct,
    CAST(ROUND(COALESCE(SUM(CASE WHEN v.ageing_days < 7   THEN v.stock_kg END), 0) / 1000, 3) AS DECIMAL(18,3)) AS recent_stock_mt,
    CAST(ROUND(COALESCE(SUM(CASE WHEN v.ageing_days >= 90 THEN v.stock_kg END), 0) / 1000, 3) AS DECIMAL(18,3)) AS oldest_stock_mt,
    COUNT(DISTINCT v.party_id)                                                                    AS total_locations,
    COUNT(DISTINCT v.customer_id)                                                                 AS total_customers,
    COUNT(*)                                                                                      AS total_coils
FROM yard_stock_base_vw v
WHERE (@region     IS NULL OR v.region      = @region)
  AND (@state      IS NULL OR v.state       = @state)
  AND (@partyId    IS NULL OR v.party_id    = @partyId)
  AND (@matId      IS NULL OR v.mat_id      = @matId)
  AND (@customerId IS NULL OR v.customer_id = @customerId);


-- -------------------------------------------------------------------------------------
-- 2. STOCK BY REGION   Region | Total Stock MT | Available MT | Locations
--    (for the map tooltip, add v.state to SELECT and GROUP BY)
-- -------------------------------------------------------------------------------------
-- @query stockByRegion
SELECT v.region,
       CAST(ROUND(SUM(v.stock_kg) / 1000, 3) AS DECIMAL(18,3)) AS total_stock_mt,
       CAST(ROUND(SUM(v.avail_kg) / 1000, 3) AS DECIMAL(18,3)) AS available_mt,
       COUNT(DISTINCT v.party_id)                              AS locations
  FROM yard_stock_base_vw v
 WHERE (@region     IS NULL OR v.region      = @region)
   AND (@state      IS NULL OR v.state       = @state)
   AND (@partyId    IS NULL OR v.party_id    = @partyId)
   AND (@matId      IS NULL OR v.mat_id      = @matId)
   AND (@customerId IS NULL OR v.customer_id = @customerId)
 GROUP BY v.region
 ORDER BY total_stock_mt DESC;


-- -------------------------------------------------------------------------------------
-- 3. MATERIAL DESC-WISE TOTAL  (donut)  – % share + grand total for the centre label.
--    UI shows the top 5 and folds the rest into "Other (+n)".
-- -------------------------------------------------------------------------------------
-- @query materialDescTotals
SELECT v.mat_id,
       COALESCE(v.material_desc, 'Unmapped')                                              AS material_desc,
       COUNT(*)                                                                           AS coils,
       CAST(ROUND(SUM(v.stock_kg) / 1000, 3) AS DECIMAL(18,3))                            AS total_mt,
       CAST(ROUND(SUM(v.avail_kg) / 1000, 3) AS DECIMAL(18,3))                            AS available_mt,
       CAST(ROUND(SUM(v.stock_kg) * 100 / SUM(SUM(v.stock_kg)) OVER (), 1) AS DECIMAL(5,1)) AS pct,
       CAST(ROUND(SUM(SUM(v.stock_kg)) OVER () / 1000, 3) AS DECIMAL(18,3))               AS grand_total_mt
  FROM yard_stock_base_vw v
 WHERE (@region     IS NULL OR v.region      = @region)
   AND (@state      IS NULL OR v.state       = @state)
   AND (@partyId    IS NULL OR v.party_id    = @partyId)
   AND (@matId      IS NULL OR v.mat_id      = @matId)
   AND (@customerId IS NULL OR v.customer_id = @customerId)
 GROUP BY v.mat_id, v.material_desc
 ORDER BY total_mt DESC;


-- -------------------------------------------------------------------------------------
-- 4. STOCK AGEING on inward fpresent   <7 | 8-30 | 31-90 | 90+ days (zero-filled)
-- -------------------------------------------------------------------------------------
-- @query stockAgeing
WITH buckets AS (
    SELECT 1 AS sort_no, '<7 Days' AS bucket, 0 AS min_d, 6 AS max_d UNION ALL
    SELECT 2, '8-30 Days',  7,  30    UNION ALL
    SELECT 3, '31-90 Days', 31, 89    UNION ALL
    SELECT 4, '90+ Days',   90, 99999
),
stk AS (
    SELECT v.ageing_days, v.stock_kg
      FROM yard_stock_base_vw v
     WHERE (@region     IS NULL OR v.region      = @region)
       AND (@state      IS NULL OR v.state       = @state)
       AND (@partyId    IS NULL OR v.party_id    = @partyId)
       AND (@matId      IS NULL OR v.mat_id      = @matId)
       AND (@customerId IS NULL OR v.customer_id = @customerId)
)
SELECT b.bucket,
       COUNT(s.stock_kg)                                                          AS coils,
       CAST(ROUND(COALESCE(SUM(s.stock_kg), 0) / 1000, 3) AS DECIMAL(18,3))       AS stock_mt,
       CAST(ROUND(COALESCE(SUM(s.stock_kg), 0) * 100
                  / NULLIF(SUM(SUM(s.stock_kg)) OVER (), 0), 1) AS DECIMAL(5,1))   AS pct
  FROM buckets b
  LEFT JOIN stk s ON s.ageing_days BETWEEN b.min_d AND b.max_d
 GROUP BY b.sort_no, b.bucket
 ORDER BY b.sort_no;


-- -------------------------------------------------------------------------------------
-- 5. LOCATION-WISE INVENTORY DETAILS
--    Location | Region | State | Total Stock | Available | Recent | Oldest
--    | Material mix | Customers        (paginate: LIMIT 20 OFFSET 0)
-- -------------------------------------------------------------------------------------
-- @query locationInventory
WITH stk AS (
    SELECT v.*
      FROM yard_stock_base_vw v
     WHERE (@region     IS NULL OR v.region      = @region)
       AND (@state      IS NULL OR v.state       = @state)
       AND (@partyId    IS NULL OR v.party_id    = @partyId)
       AND (@matId      IS NULL OR v.mat_id      = @matId)
       AND (@customerId IS NULL OR v.customer_id = @customerId)
),
mix AS (
    SELECT party_id, COALESCE(material_desc, 'Unmapped') AS material_desc, SUM(stock_kg) AS kg
      FROM stk GROUP BY party_id, COALESCE(material_desc, 'Unmapped')
)
SELECT s.party_id,
       s.location_name                                                                  AS location,
       s.region,
       s.state,
       CAST(ROUND(SUM(s.stock_kg) / 1000, 3) AS DECIMAL(18,3))                          AS total_stock_mt,
       CAST(ROUND(SUM(s.avail_kg) / 1000, 3) AS DECIMAL(18,3))                          AS available_mt,
       CAST(ROUND(COALESCE(SUM(CASE WHEN s.ageing_days < 7   THEN s.stock_kg END), 0) / 1000, 3) AS DECIMAL(18,3)) AS recent_stock_mt,
       CAST(ROUND(COALESCE(SUM(CASE WHEN s.ageing_days >= 90 THEN s.stock_kg END), 0) / 1000, 3) AS DECIMAL(18,3)) AS oldest_stock_mt,
       MAX(s.ageing_days)                                                               AS oldest_coil_age_days,
       (SELECT GROUP_CONCAT(CONCAT(x.material_desc, ':', ROUND(x.kg / 1000, 3))
                            ORDER BY x.kg DESC SEPARATOR ', ')
          FROM mix x WHERE x.party_id = s.party_id)                                      AS material_mix,
       COUNT(DISTINCT s.customer_id)                                                    AS customers
  FROM stk s
 GROUP BY s.party_id, s.location_name, s.region, s.state
 ORDER BY total_stock_mt DESC;


-- @query params_page28   (sample yard = the location holding the most stock; sample coil = its oldest coil)
SET @partyId  = (SELECT party_id FROM yard_stock_base_vw GROUP BY party_id ORDER BY SUM(stock_kg) DESC LIMIT 1);
SET @inwardId = (SELECT inwardentryid FROM yard_stock_base_vw WHERE party_id = @partyId ORDER BY ageing_days DESC LIMIT 1);

-- @query sampleSelection
SELECT @partyId AS sample_party_id,
       (SELECT partyname FROM product_tblpartydetails WHERE npartyid = @partyId) AS sample_location,
       @inwardId AS sample_inward_id, @fromDate AS from_date, @toDate AS to_date;

-- @query p28_kpiTiles   (= inventoryTotals for the selected location)
SELECT
    CAST(ROUND(COALESCE(SUM(v.stock_kg), 0) / 1000, 3) AS DECIMAL(18,3))                          AS total_quantity_mt,
    CAST(ROUND(COALESCE(SUM(v.avail_kg), 0) / 1000, 3) AS DECIMAL(18,3))                          AS available_quantity_mt,
    CAST(ROUND(SUM(v.avail_kg) * 100 / NULLIF(SUM(v.stock_kg), 0), 1) AS DECIMAL(5,1))           AS available_pct,
    CAST(ROUND(COALESCE(SUM(CASE WHEN v.ageing_days < 7   THEN v.stock_kg END), 0) / 1000, 3) AS DECIMAL(18,3)) AS recent_stock_mt,
    CAST(ROUND(COALESCE(SUM(CASE WHEN v.ageing_days >= 90 THEN v.stock_kg END), 0) / 1000, 3) AS DECIMAL(18,3)) AS oldest_stock_mt,
    COUNT(DISTINCT v.party_id)                                                                    AS total_locations,
    COUNT(DISTINCT v.customer_id)                                                                 AS total_customers,
    COUNT(*)                                                                                      AS total_coils
FROM yard_stock_base_vw v
WHERE (@region     IS NULL OR v.region      = @region)
  AND (@state      IS NULL OR v.state       = @state)
  AND (@partyId    IS NULL OR v.party_id    = @partyId)
  AND (@matId      IS NULL OR v.mat_id      = @matId)
  AND (@customerId IS NULL OR v.customer_id = @customerId);

-- @query p28_materialDistribution   (= materialDescTotals for the selected location)
SELECT v.mat_id,
       COALESCE(v.material_desc, 'Unmapped')                                              AS material_desc,
       COUNT(*)                                                                           AS coils,
       CAST(ROUND(SUM(v.stock_kg) / 1000, 3) AS DECIMAL(18,3))                            AS total_mt,
       CAST(ROUND(SUM(v.avail_kg) / 1000, 3) AS DECIMAL(18,3))                            AS available_mt,
       CAST(ROUND(SUM(v.stock_kg) * 100 / SUM(SUM(v.stock_kg)) OVER (), 1) AS DECIMAL(5,1)) AS pct,
       CAST(ROUND(SUM(SUM(v.stock_kg)) OVER () / 1000, 3) AS DECIMAL(18,3))               AS grand_total_mt
  FROM yard_stock_base_vw v
 WHERE (@region     IS NULL OR v.region      = @region)
   AND (@state      IS NULL OR v.state       = @state)
   AND (@partyId    IS NULL OR v.party_id    = @partyId)
   AND (@matId      IS NULL OR v.mat_id      = @matId)
   AND (@customerId IS NULL OR v.customer_id = @customerId)
 GROUP BY v.mat_id, v.material_desc
 ORDER BY total_mt DESC;

-- @query p28_stockAgeing   (= stockAgeing for the selected location)
WITH buckets AS (
    SELECT 1 AS sort_no, '<7 Days' AS bucket, 0 AS min_d, 6 AS max_d UNION ALL
    SELECT 2, '8-30 Days',  7,  30    UNION ALL
    SELECT 3, '31-90 Days', 31, 89    UNION ALL
    SELECT 4, '90+ Days',   90, 99999
),
stk AS (
    SELECT v.ageing_days, v.stock_kg
      FROM yard_stock_base_vw v
     WHERE (@region     IS NULL OR v.region      = @region)
       AND (@state      IS NULL OR v.state       = @state)
       AND (@partyId    IS NULL OR v.party_id    = @partyId)
       AND (@matId      IS NULL OR v.mat_id      = @matId)
       AND (@customerId IS NULL OR v.customer_id = @customerId)
)
SELECT b.bucket,
       COUNT(s.stock_kg)                                                          AS coils,
       CAST(ROUND(COALESCE(SUM(s.stock_kg), 0) / 1000, 3) AS DECIMAL(18,3))       AS stock_mt,
       CAST(ROUND(COALESCE(SUM(s.stock_kg), 0) * 100
                  / NULLIF(SUM(SUM(s.stock_kg)) OVER (), 0), 1) AS DECIMAL(5,1))   AS pct
  FROM buckets b
  LEFT JOIN stk s ON s.ageing_days BETWEEN b.min_d AND b.max_d
 GROUP BY b.sort_no, b.bucket
 ORDER BY b.sort_no;

-- =====================================================================================
-- PAGE 28 – YARD OVERVIEW   (all APIs driven by the selected location @partyId)
--
--   Widget                    query
--   ------------------------  ----------------------------------------------------------
--   Region/State/Yard filter  filterRegions, filterStates, filterLocations
--   Yard header card          yardHeader
--   KPI tiles                 inventoryTotals     with @partyId
--   Material Distribution     materialDescTotals  with @partyId
--   Customer Distribution     customerDistribution
--   Stock Ageing              stockAgeing         with @partyId
--   Quality / Status          qualityStatus
--   Stock Details tab         yardStockDetails + yardStockDetailsCount
--   Coil Details / View       coilDetails + coilPackets
--   Yard Information panel    yardInformation  (@fromDate / @toDate = "Today" picker)
-- =====================================================================================

-- -------------------------------------------------------------------------------------
-- 28.1 YARD HEADER  – name, city/state/region, contact (Party), active vehicles in period
-- -------------------------------------------------------------------------------------
-- @query yardHeader
SELECT p.npartyid                                                       AS party_id,
       p.partyname                                                      AS yard_name,
       p.region,
       a.city, a.state, a.details AS address,
       CASE WHEN COALESCE(p.isdeleted, 0) = 0 THEN 'Active' ELSE 'Inactive' END AS yard_status,
       p.contactname                                                    AS yard_manager,
       p.contactnumber                                                  AS yard_manager_mobile,
       (SELECT COUNT(DISTINCT veh) FROM (
            SELECT NULLIF(ie.vlorryno, '') AS veh                       -- inbound lorries
              FROM product_tblinwardentry ie
             WHERE ie.npartyid = @partyId AND COALESCE(ie.isdeleted, 0) = 0
               AND ie.dreceiveddate >= @fromDate
               AND ie.dreceiveddate <  DATE_ADD(@toDate, INTERVAL 1 DAY)
            UNION
            SELECT NULLIF(d.vehicleno, '')                              -- outbound vehicles
              FROM product_instruction pi
              JOIN product_tbl_delivery_details d ON d.deliveryid = pi.deliveryid
              JOIN product_tblinwardentry ie      ON ie.inwardentryid = pi.inwardid
             WHERE ie.npartyid = @partyId AND COALESCE(d.isdeleted, 0) = 0
               AND d.createdon >= @fromDate
               AND d.createdon <  DATE_ADD(@toDate, INTERVAL 1 DAY)
        ) vv)                                                           AS active_vehicles
  FROM product_tblpartydetails p
  LEFT JOIN product_address a ON a.addressid = p.address1
 WHERE p.npartyid = @partyId;

-- 28.2 KPI tiles             -> inventoryTotals     (@partyId set, others optional)
-- 28.3 Material Distribution -> materialDescTotals  (@partyId set)
-- 28.5 Stock Ageing          -> stockAgeing         (@partyId set)


-- -------------------------------------------------------------------------------------
-- 28.4 CUSTOMER DISTRIBUTION  Top N + "Customer other"  (@topN = 10)
--      Also usable on page 27 with @partyId = NULL.
-- -------------------------------------------------------------------------------------
-- @query customerDistribution
WITH cust AS (
    SELECT COALESCE(v.customer, 'Unassigned') AS customer, SUM(v.stock_kg) AS kg
      FROM yard_stock_base_vw v
     WHERE (@region     IS NULL OR v.region      = @region)
       AND (@state      IS NULL OR v.state       = @state)
       AND (@partyId    IS NULL OR v.party_id    = @partyId)
       AND (@matId      IS NULL OR v.mat_id      = @matId)
       AND (@customerId IS NULL OR v.customer_id = @customerId)
     GROUP BY COALESCE(v.customer, 'Unassigned')
),
ranked AS (
    SELECT customer, kg, ROW_NUMBER() OVER (ORDER BY kg DESC) AS rn, SUM(kg) OVER () AS total_kg
      FROM cust
)
SELECT CASE WHEN rn <= @topN THEN customer ELSE 'Customer other' END            AS customer,
       CAST(ROUND(SUM(kg) / 1000, 3) AS DECIMAL(18,3))                           AS stock_mt,
       CAST(ROUND(SUM(kg) * 100 / NULLIF(MAX(total_kg), 0), 1) AS DECIMAL(5,1))  AS pct
  FROM ranked
 GROUP BY CASE WHEN rn <= @topN THEN customer ELSE 'Customer other' END
 ORDER BY MIN(rn);


-- -------------------------------------------------------------------------------------
-- 28.6 QUALITY / STATUS   Released | Hold | Quarantine | Other
--      Uses product_status (coil status) + product_packet_classification.
--      VERIFY the mapping against the real status / classification master values.
-- -------------------------------------------------------------------------------------
-- @query qualityStatus
WITH st AS (
    SELECT CASE
             WHEN UPPER(COALESCE(v.status, ''))         REGEXP 'DEFECT|RED FLAG|REJECT|QUARANTINE'
               OR UPPER(COALESCE(v.classification, '')) REGEXP 'DEFECT|SCRAP|REJECT'   THEN 'Quarantine'
             WHEN UPPER(COALESCE(v.status, ''))         LIKE '%HOLD%'                 THEN 'Hold'
             WHEN UPPER(COALESCE(v.status, ''))         IN ('RECEIVED', 'READY TO DELIVER') THEN 'Released'
             ELSE 'Other'
           END        AS quality_status,
           v.stock_kg
      FROM yard_stock_base_vw v
     WHERE v.party_id = @partyId
       AND (@matId      IS NULL OR v.mat_id      = @matId)
       AND (@customerId IS NULL OR v.customer_id = @customerId)
),
buckets AS (
    SELECT 1 AS sort_no, 'Released' AS quality_status UNION ALL
    SELECT 2, 'Hold' UNION ALL SELECT 3, 'Quarantine' UNION ALL SELECT 4, 'Other'
)
SELECT b.quality_status,
       CAST(ROUND(COALESCE(SUM(s.stock_kg), 0) / 1000, 3) AS DECIMAL(18,3))        AS stock_mt,
       CAST(ROUND(COALESCE(SUM(s.stock_kg), 0) * 100
                  / NULLIF(SUM(SUM(s.stock_kg)) OVER (), 0), 1) AS DECIMAL(5,1))    AS pct
  FROM buckets b
  LEFT JOIN st s ON s.quality_status = b.quality_status
 GROUP BY b.sort_no, b.quality_status
 ORDER BY b.sort_no;


-- -------------------------------------------------------------------------------------
-- 28.7 STOCK DETAILS GRID
--      Coil No | Material | Grade | Size | Weight MT | Age | Customer | Status
--      Optional @statusId, @searchText ('' = none).  Paginated.
-- -------------------------------------------------------------------------------------
-- @query yardStockDetails
SELECT v.inwardentryid,
       v.coilnumber                                                     AS coil_no,
       COALESCE(v.batchnumber, v.customerbatchid)                       AS batch_no,
       v.material_desc                                                  AS material,
       v.grade,
       CONCAT(ROUND(v.fthickness, 2), ' x ', ROUND(v.fwidth, 0),
              CASE WHEN COALESCE(v.flength, 0) > 0 THEN CONCAT(' x ', ROUND(v.flength, 0)) ELSE '' END) AS size,
       CAST(ROUND(v.stock_kg / 1000, 3) AS DECIMAL(18,3))               AS weight_mt,
       v.ageing_days                                                    AS age_days,
       v.customer,
       v.status,
       v.classification
  FROM yard_stock_base_vw v
 WHERE v.party_id = @partyId
   AND (@matId      IS NULL OR v.mat_id      = @matId)
   AND (@customerId IS NULL OR v.customer_id = @customerId)
   AND (@statusId   IS NULL OR v.status_id   = @statusId)
   AND (@searchText = '' OR v.coilnumber      LIKE CONCAT('%', @searchText, '%')
                         OR v.customerbatchid LIKE CONCAT('%', @searchText, '%')
                         OR v.material_desc   LIKE CONCAT('%', @searchText, '%'))
 ORDER BY v.ageing_days DESC, v.coilnumber
 LIMIT 20 OFFSET 0;

-- @query yardStockDetailsCount
SELECT COUNT(*)
  FROM yard_stock_base_vw v
 WHERE v.party_id = @partyId
   AND (@matId      IS NULL OR v.mat_id      = @matId)
   AND (@customerId IS NULL OR v.customer_id = @customerId)
   AND (@statusId   IS NULL OR v.status_id   = @statusId)
   AND (@searchText = '' OR v.coilnumber      LIKE CONCAT('%', @searchText, '%')
                         OR v.customerbatchid LIKE CONCAT('%', @searchText, '%')
                         OR v.material_desc   LIKE CONCAT('%', @searchText, '%'));


-- -------------------------------------------------------------------------------------
-- 28.8 COIL DETAILS  – coil header from inward + its packets (product_instruction)
-- -------------------------------------------------------------------------------------
-- @query coilDetails
SELECT ie.inwardentryid, ie.coilnumber, ie.customerbatchid, ie.batchnumber,
       m.vdescription AS material_desc, g.gradename AS grade,
       ie.fthickness, ie.fwidth, ie.flength, ie.noofpieces,
       CAST(ROUND(COALESCE(ie.fquantity, 0)       / 1000, 3) AS DECIMAL(18,3)) AS inward_weight_mt,
       CAST(ROUND(COALESCE(ie.fpresent, 0)        / 1000, 3) AS DECIMAL(18,3)) AS present_weight_mt,
       CAST(ROUND(COALESCE(ie.in_stock_weight, 0) / 1000, 3) AS DECIMAL(18,3)) AS in_stock_weight_mt,
       CAST(ROUND(COALESCE(ie.allocated_soqty, 0) / 1000, 3) AS DECIMAL(18,3)) AS allocated_mt,
       ie.sono, ie.dreceiveddate, DATEDIFF(CURDATE(), ie.dreceiveddate) AS age_days,
       ie.vlorryno, ie.customerinvoiceno, ie.dinvoicedate, ie.vinvoiceno,
       s.statusname AS status, pc.classification_name AS classification, t.tag_name AS customer,
       p.partyname AS location, ie.ys, ie.uts, ie.el, ie.testcertificatenumber, ie.remarks
  FROM product_tblinwardentry ie
  LEFT JOIN product_tblpartydetails       p  ON p.npartyid           = ie.npartyid
  LEFT JOIN product_tblmatdescription     m  ON m.nmatid             = ie.nmatid
  LEFT JOIN product_material_grades       g  ON g.gradeid            = ie.materialgradeid
  LEFT JOIN product_enduser_tags          t  ON t.tag_id             = ie.enduser_tag_id
  LEFT JOIN product_status                s  ON s.statusid           = ie.vstatus
  LEFT JOIN product_packet_classification pc ON pc.classification_id = ie.packet_classification_id
 WHERE ie.inwardentryid = @inwardId
   AND ie.npartyid      = @partyId;

-- @query coilPackets  (leaf packets only, avoids slit->cut double count)
SELECT pi.instructionid, pr.processname, pi.instructiondate,
       pi.plannedwidth, pi.plannedlength,
       COALESCE(pi.actualweight, pi.plannedweight)          AS weight_kg,
       COALESCE(pi.actualnoofpieces, pi.plannednoofpieces)  AS pieces,
       s.statusname AS packet_status, pc.classification_name, pi.deliveryid, d.vehicleno
  FROM product_instruction pi
  LEFT JOIN product_process               pr ON pr.processid         = pi.processid
  LEFT JOIN product_status                s  ON s.statusid           = pi.status
  LEFT JOIN product_packet_classification pc ON pc.classification_id = pi.packet_classification_id
  LEFT JOIN product_tbl_delivery_details  d  ON d.deliveryid         = pi.deliveryid
 WHERE pi.inwardid = @inwardId
   AND COALESCE(pi.isdeleted, 0) = 0
   AND NOT EXISTS (SELECT 1 FROM product_instruction c
                    WHERE c.parentinstructionid = pi.instructionid AND COALESCE(c.isdeleted, 0) = 0)
 ORDER BY pi.instructionid;


-- -------------------------------------------------------------------------------------
-- 28.9 YARD INFORMATION panel + activity for the date picker
--      Occupied / available stock, coils, inward & dispatch in @fromDate..@toDate
-- -------------------------------------------------------------------------------------
-- @query yardInformation
SELECT
    CAST(ROUND(COALESCE(stk.stock_kg, 0) / 1000, 3) AS DECIMAL(18,3))     AS occupied_mt,
    CAST(ROUND(COALESCE(stk.avail_kg, 0) / 1000, 3) AS DECIMAL(18,3))     AS available_stock_mt,
    COALESCE(stk.coils, 0)                                                AS coils_in_yard,
    COALESCE(stk.materials, 0)                                            AS materials_in_yard,
    CAST(ROUND(COALESCE(inw.inward_kg, 0) / 1000, 3) AS DECIMAL(18,3))    AS inward_mt_period,
    COALESCE(inw.inward_coils, 0)                                         AS inward_coils_period,
    CAST(ROUND(COALESCE(dsp.dispatch_kg, 0) / 1000, 3) AS DECIMAL(18,3))  AS dispatch_mt_period,
    COALESCE(dsp.deliveries, 0)                                           AS deliveries_period,
    COALESCE(inw.inward_vehicles, 0) + COALESCE(dsp.dispatch_vehicles, 0) AS vehicle_movements_period
FROM
    (SELECT SUM(v.stock_kg) AS stock_kg, SUM(v.avail_kg) AS avail_kg,
            COUNT(*) AS coils, COUNT(DISTINCT v.mat_id) AS materials
       FROM yard_stock_base_vw v
      WHERE v.party_id = @partyId) stk
CROSS JOIN
    (SELECT SUM(COALESCE(ie.fquantity, 0))          AS inward_kg,
            COUNT(*)                                AS inward_coils,
            COUNT(DISTINCT NULLIF(ie.vlorryno, '')) AS inward_vehicles
       FROM product_tblinwardentry ie
      WHERE ie.npartyid = @partyId AND COALESCE(ie.isdeleted, 0) = 0
        AND ie.dreceiveddate >= @fromDate
        AND ie.dreceiveddate <  DATE_ADD(@toDate, INTERVAL 1 DAY)) inw
CROSS JOIN
    (SELECT SUM(COALESCE(pi.actualweight, pi.plannedweight, 0)) AS dispatch_kg,
            COUNT(DISTINCT d.deliveryid)                        AS deliveries,
            COUNT(DISTINCT NULLIF(d.vehicleno, ''))             AS dispatch_vehicles
       FROM product_instruction pi
       JOIN product_tbl_delivery_details d ON d.deliveryid     = pi.deliveryid
       JOIN product_tblinwardentry ie      ON ie.inwardentryid = pi.inwardid
      WHERE ie.npartyid = @partyId
        AND COALESCE(pi.isdeleted, 0) = 0 AND COALESCE(d.isdeleted, 0) = 0
        AND d.createdon >= @fromDate
        AND d.createdon <  DATE_ADD(@toDate, INTERVAL 1 DAY)) dsp;


-- =====================================================================================
-- GAPS – page-28 items with no source column in InwardEntry or its child tables
--   * Yard Map / Bay-Grid view / Yard Live / Bay-Grid column / Occupied Locations
--       -> need bay / grid (slot) master + coil-to-slot mapping.
--   * Total Capacity, Utilisation %   -> need a capacity column per location (e.g. on Party).
--   * Avg Loading / Unloading time    -> need gate-in / gate-out timestamps per vehicle.
--   * "vs last month" % on KPI tiles  -> need a daily/monthly stock snapshot
--       (fpresent is a running balance; past stock cannot be rebuilt).
-- =====================================================================================
