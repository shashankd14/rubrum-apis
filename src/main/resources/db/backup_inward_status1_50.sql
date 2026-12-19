-- =====================================================================
-- Backup: 50 inward entries with status = 1 + their child instructions
-- DB     : MySQL (schema `aspen`)
--
-- Tables (from JPA entities):
--   product_tblinwardentry   PK inwardentryid, status FK column = vstatus
--   product_instruction      PK instructionid, FK inwardid -> inwardentryid,
--                            self FK parentinstructionid, groupid/parentgroupid
--   product_instruction_group PK groupid (referenced by instruction.groupid/parentgroupid)
--
-- NOTE: InwardEntry maps its status to column `vstatus`. If your DB really
--       has a `status` column, replace `vstatus` with `status` below.
-- =====================================================================

-- ---------------------------------------------------------------------
-- 1. DDL : backup tables (same structure + indexes as the source tables)
-- ---------------------------------------------------------------------
DROP TABLE IF EXISTS bkp_product_tblinwardentry;
DROP TABLE IF EXISTS bkp_product_instruction;
DROP TABLE IF EXISTS bkp_product_instruction_group;

CREATE TABLE bkp_product_tblinwardentry    LIKE product_tblinwardentry;
CREATE TABLE bkp_product_instruction       LIKE product_instruction;
CREATE TABLE bkp_product_instruction_group LIKE product_instruction_group;

-- ---------------------------------------------------------------------
-- 2. Parent data : 50 inward entries with status = 1
-- ---------------------------------------------------------------------
INSERT INTO bkp_product_tblinwardentry
SELECT ie.*
  FROM product_tblinwardentry ie
 WHERE ie.vstatus = 1
 ORDER BY ie.inwardentryid DESC
 LIMIT 50;

-- ---------------------------------------------------------------------
-- 3. Child data : all instructions belonging to those 50 inward entries
-- ---------------------------------------------------------------------
INSERT INTO bkp_product_instruction
SELECT pi.*
  FROM product_instruction pi
  JOIN bkp_product_tblinwardentry b ON b.inwardentryid = pi.inwardid;

-- ---------------------------------------------------------------------
-- 4. Instruction groups referenced by those instructions
-- ---------------------------------------------------------------------
INSERT INTO bkp_product_instruction_group
SELECT g.*
  FROM product_instruction_group g
 WHERE g.groupid IN (SELECT groupid       FROM bkp_product_instruction WHERE groupid       IS NOT NULL
                     UNION
                     SELECT parentgroupid FROM bkp_product_instruction WHERE parentgroupid IS NOT NULL);

-- ---------------------------------------------------------------------
-- 5. Verify
-- ---------------------------------------------------------------------
SELECT 'inwardentry'       AS tbl, COUNT(*) AS cnt FROM bkp_product_tblinwardentry
UNION ALL
SELECT 'instruction',              COUNT(*)        FROM bkp_product_instruction
UNION ALL
SELECT 'instruction_group',        COUNT(*)        FROM bkp_product_instruction_group;

-- Full source DDL, if you need it in the backup file as well:
-- SHOW CREATE TABLE product_tblinwardentry;
-- SHOW CREATE TABLE product_instruction;
-- SHOW CREATE TABLE product_instruction_group;

-- =====================================================================
-- RESTORE (only if needed) – puts the backed-up rows back
-- =====================================================================
-- SET FOREIGN_KEY_CHECKS = 0;
-- REPLACE INTO product_tblinwardentry    SELECT * FROM bkp_product_tblinwardentry;
-- REPLACE INTO product_instruction_group SELECT * FROM bkp_product_instruction_group;
-- REPLACE INTO product_instruction       SELECT * FROM bkp_product_instruction;
-- SET FOREIGN_KEY_CHECKS = 1;
