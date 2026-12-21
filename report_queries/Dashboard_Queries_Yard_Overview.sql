-- =====================================================================================
-- JSW Yard Digitisation – PRD page 28 "Yard Overview" (Yard Operation & Live Digital Yard)
-- MySQL 8. Every query reads yard_stock_base_vw (see Dashboard_Queries_Yard.sql, Step 0:
-- inward -> jsw_material_master -> jsw_product_master / jsw_grade_master).
--
-- FILTER BAR (page 28):  Region -> State -> Yard -> Activities   + date picker ("Today")
--   @region      cascades the State and Yard dropdowns only (yard28Regions / yard28States)
--   @state       cascades the Yard dropdown only               (yard28Yards)
--   @partyId     MANDATORY – the selected yard; every widget filters on it
--   @statusId    Activities dropdown (yard28Activities); NULL = "All Activities".
--                Applied to every stock widget.
--   @fromDate / @toDate    date picker; used by movement widgets (active vehicles)
-- WIDGET-ONLY PARAMETERS
--   @searchText  stock table search on coil no / batch ('' = no search)
--   @topN        customer distribution (Top 10 dropdown)
--   @pageNo / @pageSize    stock table paging (pageNo starts at 1)
--
-- NOT AVAILABLE IN THE CURRENT SCHEMA (returned as NULL, need new master tables):
--   Total Capacity, Bays/Grids, Occupied Location, Bay/Grid of a coil, Yard Map cells,
--   Avg Loading / Unloading Time (no gate-in / gate-out timestamps).
-- =====================================================================================

-- @query params_page28 (runnable defaults – replace @partyId with a real yard)
SET @region     = NULL,
    @state      = NULL,
    @partyId    = 1,
    @statusId   = NULL,
    @searchText = '',
    @topN       = 10,
    @pageNo     = 1,
    @pageSize   = 20,
    @fromDate   = CURDATE(),
    @toDate     = CURDATE();

-- =====================================================================================
-- FILTER BAR DROPDOWNS (page 28)
-- =====================================================================================

-- @query yard28Regions   North / West / East / South / Central (+ Unmapped)
SELECT DISTINCT COALESCE(NULLIF(TRIM(p.region), ''), 'Unmapped') AS region
FROM product_tblpartydetails p
WHERE COALESCE(p.isdeleted, 0) = 0
ORDER BY region = 'Unmapped', region;

-- @query yard28States    cascades from @region
SELECT DISTINCT a.state
FROM product_tblpartydetails p
JOIN product_address a ON a.addressid = p.address1
WHERE COALESCE(p.isdeleted, 0) = 0
  AND NULLIF(TRIM(a.state), '') IS NOT NULL
  AND (@region IS NULL OR COALESCE(NULLIF(TRIM(p.region), ''), 'Unmapped') = @region)
ORDER BY a.state;

-- @query yard28Yards     cascades from @region + @state. Yards holding stock come first, so
--                        the UI can default @partyId to the first row (page 28 needs one yard).
SELECT
    p.npartyid                                                   AS party_id,
    p.partyname                                                  AS yard_name,
    a.city,
    a.state,
    COALESCE(NULLIF(TRIM(p.region), ''), 'Unmapped')             AS region,
    COALESCE(s.coils, 0)                                         AS coils_in_stock,
    CAST(ROUND(COALESCE(s.stock_kg, 0) / 1000, 3) AS DECIMAL(18,3)) AS stock_mt
FROM product_tblpartydetails p
LEFT JOIN product_address a ON a.addressid = p.address1
LEFT JOIN (
    SELECT v.party_id, COUNT(*) AS coils, SUM(v.stock_kg) AS stock_kg
    FROM yard_stock_base_vw v
    GROUP BY v.party_id
) s ON s.party_id = p.npartyid
WHERE COALESCE(p.isdeleted, 0) = 0
  AND (@region IS NULL OR COALESCE(NULLIF(TRIM(p.region), ''), 'Unmapped') = @region)
  AND (@state  IS NULL OR a.state = @state)
ORDER BY (COALESCE(s.coils, 0) = 0), p.partyname;

-- @query yard28Activities  "All Activities" + one entry per stock status at the selected
--                          yard (Received / In Progress / Ready to Deliver / Hold ...).
--                          Delivered (4) is excluded: it is never in yard stock.
SELECT NULL AS status_id, 'All Activities' AS activity, COUNT(*) AS coils, 0 AS sort_no
FROM yard_stock_base_vw v
WHERE v.party_id = @partyId
UNION ALL
SELECT s.statusid, s.statusname, COUNT(v.inwardentryid), 1
FROM product_status s
LEFT JOIN yard_stock_base_vw v
       ON v.status_id = s.statusid
      AND v.party_id  = @partyId
WHERE s.statusid <> 4
GROUP BY s.statusid, s.statusname
ORDER BY sort_no, status_id;

-- Date picker (Today / Yesterday / Last 7 days / This month / Custom) needs no query:
-- the UI sets @fromDate / @toDate, e.g. Today = CURDATE()..CURDATE(),
-- Last 7 days = CURDATE() - INTERVAL 6 DAY..CURDATE().

-- -------------------------------------------------------------------------------------
-- 1. YARD HEADER   name | Active | city, state (region) | Yard Manager + phone
--    Total Capacity / Bays-Grids: no columns yet -> NULL.
--    Active Vehicle: use query 8 (active_vehicles).
-- -------------------------------------------------------------------------------------
-- @query yardHeader
SELECT
    p.npartyid                                              AS party_id,
    p.partyname                                             AS yard_name,
    CASE WHEN COALESCE(p.isdeleted, 0) = 0 THEN 'Active' ELSE 'Inactive' END AS yard_status,
    a.city,
    a.state,
    COALESCE(NULLIF(TRIM(p.region), ''), 'Unmapped')        AS region,
    p.contactname                                           AS yard_manager,
    COALESCE(p.contactnumber, p.phone1)                     AS yard_manager_phone,
    CAST(NULL AS DECIMAL(18,3))                             AS total_capacity_mt,   -- TODO: yard capacity master
    CAST(NULL AS SIGNED)                                    AS bays,                -- TODO: bay master
    CAST(NULL AS SIGNED)                                    AS grids                -- TODO: grid master
FROM product_tblpartydetails p
LEFT JOIN product_address a ON a.addressid = p.address1
WHERE p.npartyid = @partyId;

-- -------------------------------------------------------------------------------------
-- 2. KPI CARDS
--    Total Stock (+ % vs last month) | Available Stock (% of total) | Recent (<7 days)
--    Oldest (90+ days) | Occupied Location (NULL) | Customers
--
--    Stock 30 days ago is rebuilt as:  stock_now - inward_last_30d + outward_last_30d
--    inward  = product_tblinwardentry.fquantity received in the last 30 days
--    outward = product_instruction.actualweight on deliveries created in the last 30 days
-- -------------------------------------------------------------------------------------
-- @query yardKpis
WITH cur AS (
    SELECT
        COALESCE(SUM(v.stock_kg), 0)                                   AS stock_kg,
        COALESCE(SUM(v.avail_kg), 0)                                   AS avail_kg,
        COALESCE(SUM(CASE WHEN v.ageing_days <  7 THEN v.stock_kg END), 0) AS recent_kg,
        COALESCE(SUM(CASE WHEN v.ageing_days >= 90 THEN v.stock_kg END), 0) AS oldest_kg,
        COUNT(DISTINCT v.customer_id)                                  AS customers,
        COUNT(*)                                                       AS coils
    FROM yard_stock_base_vw v
    WHERE v.party_id = @partyId
      AND (@statusId   IS NULL OR v.status_id   = @statusId)   -- Activities filter
),
inw AS (
    SELECT COALESCE(SUM(ie.fquantity), 0) AS inward_kg
    FROM product_tblinwardentry ie
    WHERE ie.npartyid = @partyId
      AND COALESCE(ie.isdeleted, 0) = 0
      AND ie.dreceiveddate >= CURDATE() - INTERVAL 30 DAY
),
outw AS (
    SELECT COALESCE(SUM(ins.actualweight), 0) AS outward_kg
    FROM product_instruction ins
    JOIN product_tbl_delivery_details d  ON d.deliveryid     = ins.deliveryid
    JOIN product_tblinwardentry       ie ON ie.inwardentryid = ins.inwardid
    WHERE ie.npartyid = @partyId
      AND COALESCE(ins.isdeleted, 0) = 0
      AND COALESCE(d.isdeleted, 0)   = 0
      AND d.createdon >= CURDATE() - INTERVAL 30 DAY
)
SELECT
    CAST(ROUND(cur.stock_kg / 1000, 3)                            AS DECIMAL(18,3)) AS total_stock_mt,
    CAST(ROUND((cur.stock_kg - inw.inward_kg + outw.outward_kg) / 1000, 3) AS DECIMAL(18,3)) AS last_month_stock_mt,
    CAST(ROUND((inw.inward_kg - outw.outward_kg) * 100
               / NULLIF(cur.stock_kg - inw.inward_kg + outw.outward_kg, 0), 1) AS DECIMAL(7,1)) AS vs_last_month_pct,
    CAST(ROUND(cur.avail_kg / 1000, 3)                            AS DECIMAL(18,3)) AS available_stock_mt,
    CAST(ROUND(cur.avail_kg * 100 / NULLIF(cur.stock_kg, 0), 1)   AS DECIMAL(5,1))  AS available_pct,
    CAST(ROUND(cur.recent_kg / 1000, 3)                           AS DECIMAL(18,3)) AS recent_stock_mt,
    CAST(ROUND(cur.oldest_kg / 1000, 3)                           AS DECIMAL(18,3)) AS oldest_stock_mt,
    CAST(NULL AS SIGNED)                                                            AS occupied_locations, -- TODO: bay/grid master
    cur.customers                                                                   AS active_customers,
    cur.coils                                                                       AS total_coils
FROM cur CROSS JOIN inw CROSS JOIN outw;

-- -------------------------------------------------------------------------------------
-- 3. MATERIAL DISTRIBUTION (donut)  – UI shows top 5 and folds the rest into "Other (+n)"
-- -------------------------------------------------------------------------------------
-- @query yardMaterialDistribution
SELECT
    v.mat_id,
    COALESCE(v.material_desc, 'Unmapped')                                               AS material_desc,
    COUNT(*)                                                                            AS coils,
    CAST(ROUND(SUM(v.stock_kg) / 1000, 3)                               AS DECIMAL(18,3)) AS stock_mt,
    CAST(ROUND(SUM(v.stock_kg) * 100 / NULLIF(SUM(SUM(v.stock_kg)) OVER (), 0), 1) AS DECIMAL(5,1)) AS pct,
    CAST(ROUND(SUM(SUM(v.stock_kg)) OVER () / 1000, 3)                  AS DECIMAL(18,3)) AS grand_total_mt
FROM yard_stock_base_vw v
WHERE v.party_id = @partyId
  AND (@statusId   IS NULL OR v.status_id   = @statusId)   -- Activities filter
GROUP BY v.mat_id, v.material_desc
ORDER BY stock_mt DESC;

-- -------------------------------------------------------------------------------------
-- 4. CUSTOMER DISTRIBUTION  Top N customers + one "Others" row
--    Customer name is joined only on the final <= N+1 rows (view carries customer_id only).
-- -------------------------------------------------------------------------------------
-- @query yardCustomerDistribution
WITH c AS (
    SELECT v.customer_id,
           SUM(v.stock_kg) AS kg
    FROM yard_stock_base_vw v
    WHERE v.party_id = @partyId
      AND (@statusId   IS NULL OR v.status_id   = @statusId)   -- Activities filter
    GROUP BY v.customer_id
),
r AS (
    SELECT c.*,
           ROW_NUMBER() OVER (ORDER BY c.kg DESC) AS rn,
           SUM(c.kg)    OVER ()                   AS total_kg
    FROM c
),
b AS (
    SELECT CASE WHEN rn <= @topN THEN customer_id END   AS customer_id,
           CASE WHEN rn <= @topN THEN rn ELSE @topN + 1 END AS sort_no,
           CASE WHEN rn <= @topN THEN 0 ELSE 1 END     AS is_others,
           kg,
           total_kg
    FROM r
)
SELECT
    b.customer_id,
    CASE WHEN b.is_others = 1 THEN 'Others'
         ELSE COALESCE(t.tag_name, 'Unmapped') END                          AS customer,
    CAST(ROUND(SUM(b.kg) / 1000, 3)                     AS DECIMAL(18,3))   AS stock_mt,
    CAST(ROUND(SUM(b.kg) * 100 / NULLIF(MAX(b.total_kg), 0), 1) AS DECIMAL(5,1)) AS pct
FROM b
LEFT JOIN product_enduser_tags t ON t.tag_id = b.customer_id
GROUP BY b.sort_no, b.is_others, b.customer_id, t.tag_name
ORDER BY b.sort_no;

-- -------------------------------------------------------------------------------------
-- 5. STOCK AGEING   <7 | 8-30 | 31-90 | 90+ days (zero-filled)
-- -------------------------------------------------------------------------------------
-- @query yardStockAgeing
WITH buckets AS (
    SELECT 1 AS sort_no, '<7 Days' AS bucket, 0 AS min_d, 6 AS max_d UNION ALL
    SELECT 2, '8-30 Days',   7,    30 UNION ALL
    SELECT 3, '31-90 Days', 31,    89 UNION ALL
    SELECT 4, '90+ Days',   90, 99999
),
stk AS (
    SELECT v.ageing_days, v.stock_kg
    FROM yard_stock_base_vw v
    WHERE v.party_id = @partyId
      AND (@statusId   IS NULL OR v.status_id   = @statusId)   -- Activities filter
)
SELECT
    b.bucket,
    COUNT(s.stock_kg)                                                        AS coils,
    CAST(ROUND(COALESCE(SUM(s.stock_kg), 0) / 1000, 3) AS DECIMAL(18,3))     AS stock_mt,
    CAST(ROUND(COALESCE(SUM(s.stock_kg), 0) * 100
               / NULLIF(SUM(SUM(s.stock_kg)) OVER (), 0), 1) AS DECIMAL(5,1)) AS pct
FROM buckets b
LEFT JOIN stk s ON s.ageing_days BETWEEN b.min_d AND b.max_d
GROUP BY b.sort_no, b.bucket
ORDER BY b.sort_no;

-- -------------------------------------------------------------------------------------
-- 6. QUALITY / STATUS   one row per product_status (Received / In Progress / Ready to
--    Deliver / Hold ...). UI maps names to Released / Hold / Quarantine / Other.
-- -------------------------------------------------------------------------------------
-- @query yardStatusDistribution
SELECT
    v.status_id,
    COALESCE(v.status, 'Unmapped')                                                      AS status,
    COUNT(*)                                                                            AS coils,
    CAST(ROUND(SUM(v.stock_kg) / 1000, 3)                               AS DECIMAL(18,3)) AS stock_mt,
    CAST(ROUND(SUM(v.stock_kg) * 100 / NULLIF(SUM(SUM(v.stock_kg)) OVER (), 0), 1) AS DECIMAL(5,1)) AS pct
FROM yard_stock_base_vw v
WHERE v.party_id = @partyId
  AND (@statusId   IS NULL OR v.status_id   = @statusId)   -- Activities filter
GROUP BY v.status_id, v.status
ORDER BY stock_mt DESC;

-- -------------------------------------------------------------------------------------
-- 7. STOCK DETAILS table (paged)
--    Coil No | Material | Grade | Size | Weight MT | Age (Days) | Bay/Grid | Status | View
--    total_rows = rows matching the filters (for the pager).
-- -------------------------------------------------------------------------------------
-- @query yardStockDetails
SELECT *
FROM (
    SELECT
        v.inwardentryid,
        v.coilnumber,
        v.customerbatchid,
        v.mm_id,
        v.material_desc,
        v.grade,
        CONCAT_WS(' x ',
                  NULLIF(TRIM(TRAILING '.' FROM TRIM(TRAILING '0' FROM CAST(v.fthickness AS CHAR))), '0'),
                  NULLIF(TRIM(TRAILING '.' FROM TRIM(TRAILING '0' FROM CAST(v.fwidth     AS CHAR))), '0'),
                  NULLIF(TRIM(TRAILING '.' FROM TRIM(TRAILING '0' FROM CAST(v.flength    AS CHAR))), '0')) AS size,
        CAST(ROUND(v.stock_kg / 1000, 3) AS DECIMAL(18,3))  AS weight_mt,
        CAST(ROUND(v.avail_kg / 1000, 3) AS DECIMAL(18,3))  AS available_mt,
        v.ageing_days,
        v.customer_id,
        CAST(NULL AS CHAR(30))                              AS bay_grid,   -- TODO: bay/grid master
        v.status_id,
        v.status,
        v.dreceiveddate,
        COUNT(*)     OVER ()                                AS total_rows,
        ROW_NUMBER() OVER (ORDER BY v.dreceiveddate DESC, v.inwardentryid DESC) AS rn
    FROM yard_stock_base_vw v
    WHERE v.party_id = @partyId
      AND (@statusId   IS NULL OR v.status_id   = @statusId)   -- Activities filter
      AND (COALESCE(@searchText, '') = ''
           OR v.coilnumber      LIKE CONCAT('%', @searchText, '%')
           OR v.customerbatchid LIKE CONCAT('%', @searchText, '%'))
) x
WHERE x.rn >  (@pageNo - 1) * @pageSize
  AND x.rn <=  @pageNo      * @pageSize
ORDER BY x.rn;

-- -------------------------------------------------------------------------------------
-- 8. YARD INFORMATION panel (+ "Active Vehicle" in the header)
--    Occupied = current stock. Total Capacity / Available / Bays / Grids / Avg loading &
--    unloading time need new masters or gate timestamps -> NULL.
--    Active vehicles = distinct lorries that unloaded (inward vlorryno) or loaded
--    (delivery vehicleno) at this yard between @fromDate and @toDate.
-- -------------------------------------------------------------------------------------
-- @query yardInformation
WITH stock AS (
    SELECT COALESCE(SUM(v.stock_kg), 0) AS stock_kg
    FROM yard_stock_base_vw v
    WHERE v.party_id = @partyId
),
veh AS (
    SELECT UPPER(REPLACE(TRIM(ie.vlorryno), ' ', '')) AS vehicle_no, 'UNLOADING' AS movement
    FROM product_tblinwardentry ie
    WHERE ie.npartyid = @partyId
      AND COALESCE(ie.isdeleted, 0) = 0
      AND ie.dreceiveddate >= @fromDate
      AND ie.dreceiveddate <  @toDate + INTERVAL 1 DAY
      AND NULLIF(TRIM(ie.vlorryno), '') IS NOT NULL
    UNION
    SELECT UPPER(REPLACE(TRIM(d.vehicleno), ' ', '')), 'LOADING'
    FROM product_tbl_delivery_details d
    JOIN product_instruction    ins ON ins.deliveryid   = d.deliveryid
    JOIN product_tblinwardentry ie  ON ie.inwardentryid = ins.inwardid
    WHERE ie.npartyid = @partyId
      AND COALESCE(d.isdeleted, 0) = 0
      AND d.createdon >= @fromDate
      AND d.createdon <  @toDate + INTERVAL 1 DAY
      AND NULLIF(TRIM(d.vehicleno), '') IS NOT NULL
)
SELECT
    CAST(NULL AS DECIMAL(18,3))                                  AS total_capacity_mt,     -- TODO
    CAST(ROUND(stock.stock_kg / 1000, 3) AS DECIMAL(18,3))       AS occupied_mt,
    CAST(NULL AS DECIMAL(18,3))                                  AS available_capacity_mt, -- capacity - occupied
    CAST(NULL AS SIGNED)                                         AS bays,                  -- TODO
    CAST(NULL AS SIGNED)                                         AS grids,                 -- TODO
    (SELECT COUNT(DISTINCT vehicle_no) FROM veh)                 AS active_vehicles,
    (SELECT COUNT(DISTINCT vehicle_no) FROM veh WHERE movement = 'UNLOADING') AS unloading_vehicles,
    (SELECT COUNT(DISTINCT vehicle_no) FROM veh WHERE movement = 'LOADING')   AS loading_vehicles,
    CAST(NULL AS SIGNED)                                         AS avg_loading_mins,      -- TODO: gate timestamps
    CAST(NULL AS SIGNED)                                         AS avg_unloading_mins     -- TODO: gate timestamps
FROM stock;
