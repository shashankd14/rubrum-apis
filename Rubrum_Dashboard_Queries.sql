/* =====================================================================
   RUBRUM DASHBOARD - REPORT QUERIES (aspen DB, MySQL 8)
   Based on: rubrum dashboard.xlsx  +  Report_Queries_Aspen.txt

   Table/column names verified against rubrum-apis JPA entities
   (InwardEntry, Instruction, PacketClassification, MaterialGrade,
    Material, EndUserTagsEntity, PartDetails).

   Conventions (same as the existing report views):
     - Status ids (InstructionServiceImpl): 1 Received, 2 In progress,
       3 Ready to deliver, 4 Delivered
     - Ready to deliver  = product_instruction.status = 3
     - WIP               = product_instruction.status = 2
     - Finish date       = product_instruction.finished_date
                           (falls back to updatedon for old rows)
     - Parent packets that were re-split (siltcutcnt > 0) are excluded
       (written as NOT EXISTS, same result as "siltcutcnt = 0")
     - Weights are stored in KG; dashboard shows MT (/1000, 3 decimals)
     - Aging buckets: <90 | 90-119 | 120-149 | 150-179 | >=180 days

   Party filter: npartyid IN (36, 37, 38, 39) in every query.
   ===================================================================== */



/* =====================================================================
   1. QUALITY TAB  (Status - Ready to deliver)
      Classification tag series is taken from the 3-digit prefix of
      product_packet_classification.classification_name, e.g. '2xx - ...'
        Process defect  : 200 - 299
        RM defect       : 100 - 199
        Planning defect : 300 only
   ===================================================================== */

-- 1a. Quality summary (rows 7-10 of the sheet)
WITH qc AS (
    SELECT child.instructionid AS packet_id,
           child.actualweight  AS weight_kg,
           CASE WHEN cls.classification_name REGEXP '^[0-9]{3}'
                THEN CAST(LEFT(cls.classification_name, 3) AS UNSIGNED) END AS tag_no
    FROM product_tblinwardentry parent
    JOIN product_instruction child ON parent.inwardentryid = child.inwardid
    LEFT JOIN product_packet_classification cls ON cls.classification_id = child.packet_classification_id
    WHERE child.status in (1,2,3)
      AND child.isdeleted = 0
      AND NOT EXISTS (SELECT 1 FROM product_instruction inss
                      WHERE inss.inwardid = parent.inwardentryid 
                        AND inss.parentgroupid = child.groupid)
      AND parent.npartyid IN (36, 37, 38, 39)
),
qd AS (
    SELECT packet_id, weight_kg,
           CASE WHEN tag_no BETWEEN 200 AND 299 THEN 1     -- Process defect
                WHEN tag_no BETWEEN 100 AND 199 THEN 2     -- RM defect
                WHEN tag_no = 300               THEN 3     -- Planning defect
           END AS sno
    FROM qc
),
agg AS (
    SELECT sno, COUNT(packet_id) AS no_of_pkts, SUM(weight_kg) AS weight_kg
    FROM qd
    WHERE sno IS NOT NULL
    GROUP BY sno
),
rows_list AS (                       -- fixed 4 rows, so every row always shows (0 when empty)
    SELECT 1 AS sno, CAST('Process defect'   AS CHAR(30)) AS defect_type UNION ALL
    SELECT 2,        CAST('RM defect'        AS CHAR(30))                UNION ALL
    SELECT 3,        CAST('Planning defect'  AS CHAR(30))                UNION ALL
    SELECT 4,        CAST('Sum of the above' AS CHAR(30))
)
SELECT r.sno,
       r.defect_type AS `Defect Type`,
       CASE WHEN r.sno = 4 THEN (SELECT COALESCE(SUM(no_of_pkts), 0) FROM agg)
            ELSE COALESCE(a.no_of_pkts, 0) END                              AS `No of Pkts`,
       ROUND(CASE WHEN r.sno = 4 THEN (SELECT COALESCE(SUM(weight_kg), 0) FROM agg)
                  ELSE COALESCE(a.weight_kg, 0) END / 1000, 3)              AS `Net Weight (MT)`
FROM rows_list r
LEFT JOIN agg a ON a.sno = r.sno
ORDER BY r.sno;


-- 1b. RM defect list  (tags 100-199), aggregated by T x W x L, TDC and classification tag
WITH qc AS (
    SELECT child.instructionid AS packet_id,
           CONCAT(ROUND(parent.fthickness, 2), ' x ',
                  ROUND(CASE WHEN child.actualwidth > 0 THEN child.actualwidth ELSE child.plannedwidth END, 2), ' x ',
                  CASE WHEN child.processid = 2 THEN 'COIL'
                       ELSE ROUND(CASE WHEN child.actuallength > 0 THEN child.actuallength ELSE child.plannedlength END, 2) END
           ) AS txwxl,
           (SELECT vdescription FROM product_tblmatdescription m WHERE m.nmatid = parent.nmatid)        AS material_type,
           (SELECT gradename    FROM product_material_grades g WHERE g.gradeid = parent.materialgradeid) AS grade,
           ''                  AS sub_grade,          -- TODO: no sub-grade table/column exists in aspen (checked rubrum-apis entities)
           parent.tdc_no,
           child.actualweight  AS weight_kg,
           cls.classification_name AS classification_tag,
           CASE WHEN cls.classification_name REGEXP '^[0-9]{3}'
                THEN CAST(LEFT(cls.classification_name, 3) AS UNSIGNED) END AS tag_no
    FROM product_tblinwardentry parent
    JOIN product_instruction child ON parent.inwardentryid = child.inwardid
    LEFT JOIN product_packet_classification cls ON cls.classification_id = child.packet_classification_id
    WHERE child.status = 3
      AND child.isdeleted = 0
      AND NOT EXISTS (SELECT 1 FROM product_instruction inss
                      WHERE inss.inwardid = parent.inwardentryid
                        AND inss.status != 4
                        AND inss.parentgroupid = child.groupid)
      AND parent.npartyid IN (36, 37, 38, 39)
)
SELECT txwxl              AS `T x W x L`,
       material_type      AS `Material Type`,
       grade              AS `Grade`,
       sub_grade          AS `Sub grade`,
       tdc_no             AS `TDC`,
       COUNT(packet_id)   AS `No of Pkts`,
       ROUND(SUM(weight_kg) / 1000, 3) AS `Net Weight (MT)`,
       classification_tag AS `Classification Tag`
FROM qc
WHERE tag_no BETWEEN 100 AND 199
GROUP BY txwxl, material_type, grade, sub_grade, tdc_no, classification_tag
ORDER BY classification_tag, txwxl;


-- 1c. Process defect list (tags 200-299) - same as 1b, only the tag range changes
WITH qc AS (
    SELECT child.instructionid AS packet_id,
           CONCAT(ROUND(parent.fthickness, 2), ' x ',
                  ROUND(CASE WHEN child.actualwidth > 0 THEN child.actualwidth ELSE child.plannedwidth END, 2), ' x ',
                  CASE WHEN child.processid = 2 THEN 'COIL'
                       ELSE ROUND(CASE WHEN child.actuallength > 0 THEN child.actuallength ELSE child.plannedlength END, 2) END
           ) AS txwxl,
           (SELECT vdescription FROM product_tblmatdescription m WHERE m.nmatid = parent.nmatid)        AS material_type,
           (SELECT gradename    FROM product_material_grades g WHERE g.gradeid = parent.materialgradeid) AS grade,
           ''                  AS sub_grade,          -- TODO: no sub-grade table/column exists in aspen (checked rubrum-apis entities)
           parent.tdc_no,
           child.actualweight  AS weight_kg,
           cls.classification_name AS classification_tag,
           CASE WHEN cls.classification_name REGEXP '^[0-9]{3}'
                THEN CAST(LEFT(cls.classification_name, 3) AS UNSIGNED) END AS tag_no
    FROM product_tblinwardentry parent
    JOIN product_instruction child ON parent.inwardentryid = child.inwardid
    LEFT JOIN product_packet_classification cls ON cls.classification_id = child.packet_classification_id
    WHERE child.status = 3
      AND child.isdeleted = 0
      AND NOT EXISTS (SELECT 1 FROM product_instruction inss
                      WHERE inss.inwardid = parent.inwardentryid
                        AND inss.status != 4
                        AND inss.parentgroupid = child.groupid)
      AND parent.npartyid IN (36, 37, 38, 39)
)
SELECT txwxl              AS `T x W x L`,
       material_type      AS `Material Type`,
       grade              AS `Grade`,
       sub_grade          AS `Sub grade`,
       tdc_no             AS `TDC`,
       COUNT(packet_id)   AS `No of Pkts`,
       ROUND(SUM(weight_kg) / 1000, 3) AS `Net Weight (MT)`,
       classification_tag AS `Classification Tag`
FROM qc
WHERE tag_no BETWEEN 200 AND 299
GROUP BY txwxl, material_type, grade, sub_grade, tdc_no, classification_tag
ORDER BY classification_tag, txwxl;


-- 1d. Planning defect list (classification tag No 300 ONLY - not a series)
WITH qc AS (
    SELECT child.instructionid AS packet_id,
           CONCAT(ROUND(parent.fthickness, 2), ' x ',
                  ROUND(CASE WHEN child.actualwidth > 0 THEN child.actualwidth ELSE child.plannedwidth END, 2), ' x ',
                  CASE WHEN child.processid = 2 THEN 'COIL'
                       ELSE ROUND(CASE WHEN child.actuallength > 0 THEN child.actuallength ELSE child.plannedlength END, 2) END
           ) AS txwxl,
           (SELECT vdescription FROM product_tblmatdescription m WHERE m.nmatid = parent.nmatid)        AS material_type,
           (SELECT gradename    FROM product_material_grades g WHERE g.gradeid = parent.materialgradeid) AS grade,
           ''                  AS sub_grade,          -- TODO: no sub-grade table/column exists in aspen (checked rubrum-apis entities)
           parent.tdc_no,
           child.actualweight  AS weight_kg,
           cls.classification_name AS classification_tag,
           CASE WHEN cls.classification_name REGEXP '^[0-9]{3}'
                THEN CAST(LEFT(cls.classification_name, 3) AS UNSIGNED) END AS tag_no
    FROM product_tblinwardentry parent
    JOIN product_instruction child ON parent.inwardentryid = child.inwardid
    LEFT JOIN product_packet_classification cls ON cls.classification_id = child.packet_classification_id
    WHERE child.status = 3
      AND child.isdeleted = 0
      AND NOT EXISTS (SELECT 1 FROM product_instruction inss
                      WHERE inss.inwardid = parent.inwardentryid
                        AND inss.status != 4
                        AND inss.parentgroupid = child.groupid)
      AND parent.npartyid IN (36, 37, 38, 39)
)
SELECT txwxl              AS `T x W x L`,
       material_type      AS `Material Type`,
       grade              AS `Grade`,
       sub_grade          AS `Sub grade`,
       tdc_no             AS `TDC`,
       COUNT(packet_id)   AS `No of Pkts`,
       ROUND(SUM(weight_kg) / 1000, 3) AS `Net Weight (MT)`,
       classification_tag AS `Classification Tag`
FROM qc
WHERE tag_no = 300                    -- only tag 300, not 301-399
GROUP BY txwxl, material_type, grade, sub_grade, tdc_no, classification_tag
ORDER BY classification_tag, txwxl;


-- 1e. Yield loss ratios (uses the existing yield_loss_ratio_view)
SELECT
    ROUND(AVG(`Actual Yield Loss %`), 2) AS `Actual yield loss ratio average (%)`,
    ROUND(AVG(CASE WHEN processnames LIKE '%SLITTING%'
                   THEN `Planned Yield Loss %` END), 2) AS `Slitting planned yield loss ratio (%)`
FROM yield_loss_ratio_view
WHERE party_id IN (36, 37, 38, 39);


/* =====================================================================
   2. FG TAB  (Ready to deliver packets, same scope as fg_report_vw:
      status = 3 packets + Sheet inwards with vstatus = 3)
   ===================================================================== */

-- 2a. FG aging by Finish date and by Inward date (two rows, net weight in MT)
WITH fg AS (
    SELECT DATEDIFF(CURDATE(), DATE(COALESCE(child.finished_date, child.updatedon)))  AS age_finish,
           DATEDIFF(CURDATE(), DATE(parent.createdon)) AS age_inward,
           child.actualweight                          AS weight_kg
    FROM product_tblinwardentry parent
    JOIN product_instruction child ON parent.inwardentryid = child.inwardid
    WHERE child.status = 3
      AND child.isdeleted = 0
      AND NOT EXISTS (SELECT 1 FROM product_instruction inss
                      WHERE inss.inwardid = parent.inwardentryid
                        AND inss.status != 4
                        AND inss.parentgroupid = child.groupid)
      AND parent.npartyid IN (36, 37, 38, 39)
    UNION ALL
    SELECT DATEDIFF(CURDATE(), DATE(parent.updatedon)),
           DATEDIFF(CURDATE(), DATE(parent.createdon)),
           parent.grossweight
    FROM product_tblinwardentry parent
    WHERE parent.inward_type = 'Sheet'
      AND parent.vstatus = 3
      AND parent.isdeleted = 0
      AND parent.npartyid IN (36, 37, 38, 39)
)
SELECT 'FG aging (Finish Date to Current date)' AS `Aging Basis`,
       ROUND(SUM(CASE WHEN age_finish < 90                 THEN weight_kg ELSE 0 END) / 1000, 3) AS `<90 days`,
       ROUND(SUM(CASE WHEN age_finish >= 90  AND age_finish < 120 THEN weight_kg ELSE 0 END) / 1000, 3) AS `90 to 120`,
       ROUND(SUM(CASE WHEN age_finish >= 120 AND age_finish < 150 THEN weight_kg ELSE 0 END) / 1000, 3) AS `120 to 150`,
       ROUND(SUM(CASE WHEN age_finish >= 150 AND age_finish < 180 THEN weight_kg ELSE 0 END) / 1000, 3) AS `150 to 180`,
       ROUND(SUM(CASE WHEN age_finish >= 180               THEN weight_kg ELSE 0 END) / 1000, 3) AS `>180`,
       ROUND(SUM(weight_kg) / 1000, 3) AS `Total (MT)`
FROM fg
UNION ALL
SELECT 'FG age (Inward date to Current date)',
       ROUND(SUM(CASE WHEN age_inward < 90                 THEN weight_kg ELSE 0 END) / 1000, 3),
       ROUND(SUM(CASE WHEN age_inward >= 90  AND age_inward < 120 THEN weight_kg ELSE 0 END) / 1000, 3),
       ROUND(SUM(CASE WHEN age_inward >= 120 AND age_inward < 150 THEN weight_kg ELSE 0 END) / 1000, 3),
       ROUND(SUM(CASE WHEN age_inward >= 150 AND age_inward < 180 THEN weight_kg ELSE 0 END) / 1000, 3),
       ROUND(SUM(CASE WHEN age_inward >= 180               THEN weight_kg ELSE 0 END) / 1000, 3),
       ROUND(SUM(weight_kg) / 1000, 3)
FROM fg;


-- 2b. FG packet list, age wise (same packets as 2a; totals of this list = 2a)
WITH fg AS (
    SELECT parent.coilnumber,
           parent.customerbatchid,
           parent.batchnumber,
           CAST(child.instructionid AS CHAR)                         AS packet_id,
           DATE(parent.createdon)                                    AS inward_date,
           DATE(COALESCE(child.finished_date, child.updatedon))      AS finish_date,
           DATEDIFF(CURDATE(), DATE(COALESCE(child.finished_date, child.updatedon))) AS age_finish,
           DATEDIFF(CURDATE(), DATE(parent.createdon))               AS age_inward,
           CONCAT(ROUND(parent.fthickness, 2), ' x ',
                  ROUND(CASE WHEN child.actualwidth > 0 THEN child.actualwidth ELSE child.plannedwidth END, 2), ' x ',
                  CASE WHEN child.processid = 2 THEN 'COIL'
                       ELSE ROUND(CASE WHEN child.actuallength > 0 THEN child.actuallength ELSE child.plannedlength END, 2) END
           )                                                         AS txwxl,
           parent.nmatid, parent.materialgradeid, parent.tdc_no, parent.npartyid,
           child.packet_classification_id                            AS cls_id,
           child.enduser_tag_id                                      AS eu_id,
           CASE WHEN child.processid IN (1, 3)
                THEN COALESCE(child.actualnoofpieces, child.plannednoofpieces) ELSE 0 END AS noofpieces,
           child.actualweight                                        AS weight_kg
    FROM product_tblinwardentry parent
    JOIN product_instruction child ON parent.inwardentryid = child.inwardid
    WHERE child.status = 3
      AND child.isdeleted = 0
      AND NOT EXISTS (SELECT 1 FROM product_instruction inss
                      WHERE inss.inwardid = parent.inwardentryid
                        AND inss.status != 4
                        AND inss.parentgroupid = child.groupid)
      AND parent.npartyid IN (36, 37, 38, 39)
    UNION ALL
    SELECT parent.coilnumber,
           parent.customerbatchid,
           parent.batchnumber,
           CAST(parent.inwardentryid AS CHAR),                      -- Sheet inward: inward id used as packet id (as in fg_report_vw)
           DATE(parent.createdon),
           DATE(parent.updatedon),
           DATEDIFF(CURDATE(), DATE(parent.updatedon)),
           DATEDIFF(CURDATE(), DATE(parent.createdon)),
           CONCAT(ROUND(parent.fthickness, 2), ' x ', ROUND(parent.fwidth, 2), ' x ', ROUND(parent.flength, 2)),
           parent.nmatid, parent.materialgradeid, parent.tdc_no, parent.npartyid,
           parent.packet_classification_id,
           parent.enduser_tag_id,
           COALESCE(parent.noofpieces, 0),
           parent.grossweight
    FROM product_tblinwardentry parent
    WHERE parent.inward_type = 'Sheet'
      AND parent.vstatus = 3
      AND parent.isdeleted = 0
      AND parent.npartyid IN (36, 37, 38, 39)
)
SELECT (SELECT partyname FROM product_tblpartydetails p WHERE p.npartyid = fg.npartyid)            AS `Customer`,
       coilnumber                                   AS `Coil No`,
       customerbatchid                              AS `Customer Batch Id`,
       batchnumber                                  AS `Batch No`,
       packet_id                                    AS `Packet Id`,
       txwxl                                        AS `T x W x L`,
       (SELECT vdescription FROM product_tblmatdescription m WHERE m.nmatid = fg.nmatid)          AS `Material Type`,
       (SELECT gradename    FROM product_material_grades g WHERE g.gradeid = fg.materialgradeid)  AS `Grade`,
       tdc_no                                       AS `TDC`,
       (SELECT classification_name FROM product_packet_classification c WHERE c.classification_id = fg.cls_id) AS `Classification Tag`,
       (SELECT tag_name FROM product_enduser_tags t WHERE t.tag_id = fg.eu_id)                    AS `End User`,
       noofpieces                                   AS `No of Pieces`,
       ROUND(weight_kg / 1000, 3)                   AS `Net Weight (MT)`,
       DATE_FORMAT(inward_date, '%d-%m-%Y')         AS `Inward Date`,
       DATE_FORMAT(finish_date, '%d-%m-%Y')         AS `Finish Date`,
       age_finish                                   AS `FG Age (Finish date, days)`,
       CASE WHEN age_finish IS NULL THEN 'No date'
            WHEN age_finish < 90  THEN '<90 days'
            WHEN age_finish < 120 THEN '90 to 120'
            WHEN age_finish < 150 THEN '120 to 150'
            WHEN age_finish < 180 THEN '150 to 180'
            ELSE '>180' END                         AS `FG Aging Bucket (Finish date)`,
       age_inward                                   AS `FG Age (Inward date, days)`,
       CASE WHEN age_inward IS NULL THEN 'No date'
            WHEN age_inward < 90  THEN '<90 days'
            WHEN age_inward < 120 THEN '90 to 120'
            WHEN age_inward < 150 THEN '120 to 150'
            WHEN age_inward < 180 THEN '150 to 180'
            ELSE '>180' END                         AS `FG Aging Bucket (Inward date)`
FROM fg
ORDER BY age_finish DESC, coilnumber, packet_id;


/* =====================================================================
   3. WIP TAB  (status = 2 packets, planned weight, same as wip_report_vw)
   ===================================================================== */

-- 3a. WIP aging (Inward date to Current date), net weight in MT
WITH wip AS (
    SELECT DATEDIFF(CURDATE(), DATE(parent.createdon)) AS age_inward,
           child.plannedweight                         AS weight_kg
    FROM product_tblinwardentry parent
    JOIN product_instruction child ON parent.inwardentryid = child.inwardid
    WHERE child.status = 2
      AND child.isdeleted = 0
      AND NOT EXISTS (SELECT 1 FROM product_instruction inss
                      WHERE inss.inwardid = parent.inwardentryid
                        AND inss.status != 4
                        AND inss.parentgroupid = child.groupid)
      AND parent.npartyid IN (36, 37, 38, 39)
)
SELECT 'Net weight' AS `Wip aging (Inward date to Current date)`,
       ROUND(SUM(CASE WHEN age_inward < 90                 THEN weight_kg ELSE 0 END) / 1000, 3) AS `<90 days`,
       ROUND(SUM(CASE WHEN age_inward >= 90  AND age_inward < 120 THEN weight_kg ELSE 0 END) / 1000, 3) AS `90 to 120`,
       ROUND(SUM(CASE WHEN age_inward >= 120 AND age_inward < 150 THEN weight_kg ELSE 0 END) / 1000, 3) AS `120 to 150`,
       ROUND(SUM(CASE WHEN age_inward >= 150 AND age_inward < 180 THEN weight_kg ELSE 0 END) / 1000, 3) AS `150 to 180`,
       ROUND(SUM(CASE WHEN age_inward >= 180               THEN weight_kg ELSE 0 END) / 1000, 3) AS `>180`,
       ROUND(SUM(weight_kg) / 1000, 3) AS `Total (MT)`
FROM wip;


/* =====================================================================
   4. END USER TAB
   ===================================================================== */

-- 4a. End user FG aging (Finish Date to Current date), one row per end user
WITH fg AS (
    SELECT (SELECT tag_name FROM product_enduser_tags t WHERE t.tag_id = child.enduser_tag_id) AS end_user,
           DATEDIFF(CURDATE(), DATE(COALESCE(child.finished_date, child.updatedon))) AS age_finish,
           child.actualweight                         AS weight_kg
    FROM product_tblinwardentry parent
    JOIN product_instruction child ON parent.inwardentryid = child.inwardid
    WHERE child.status = 3
      AND child.isdeleted = 0
      AND NOT EXISTS (SELECT 1 FROM product_instruction inss
                      WHERE inss.inwardid = parent.inwardentryid
                        AND inss.status != 4
                        AND inss.parentgroupid = child.groupid)
      AND parent.npartyid IN (36, 37, 38, 39)
    UNION ALL
    SELECT (SELECT tag_name FROM product_enduser_tags t WHERE t.tag_id = parent.enduser_tag_id),
           DATEDIFF(CURDATE(), DATE(parent.updatedon)),
           parent.grossweight
    FROM product_tblinwardentry parent
    WHERE parent.inward_type = 'Sheet'
      AND parent.vstatus = 3
      AND parent.isdeleted = 0
      AND parent.npartyid IN (36, 37, 38, 39)
)
SELECT COALESCE(end_user, '(No end user)') AS `End User`,
       ROUND(SUM(CASE WHEN age_finish < 90                 THEN weight_kg ELSE 0 END) / 1000, 3) AS `<90 days`,
       ROUND(SUM(CASE WHEN age_finish >= 90  AND age_finish < 120 THEN weight_kg ELSE 0 END) / 1000, 3) AS `90 to 120`,
       ROUND(SUM(CASE WHEN age_finish >= 120 AND age_finish < 150 THEN weight_kg ELSE 0 END) / 1000, 3) AS `120 to 150`,
       ROUND(SUM(CASE WHEN age_finish >= 150 AND age_finish < 180 THEN weight_kg ELSE 0 END) / 1000, 3) AS `150 to 180`,
       ROUND(SUM(CASE WHEN age_finish >= 180               THEN weight_kg ELSE 0 END) / 1000, 3) AS `>180`,
       ROUND(SUM(weight_kg) / 1000, 3) AS `Total (MT)`
FROM fg
-- WHERE end_user IN ('Laxmi metal', 'rajsriya')      -- uncomment to show only these end users
GROUP BY end_user
ORDER BY end_user;


-- 4b. End user WIP list (e.g. Laxmi metal) - change the name in the filter for other end users
B