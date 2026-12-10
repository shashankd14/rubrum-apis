-- Material categories and sub-categories (master data). Safe to re-run: a row is added only if an
-- active one with the same name (and, for a sub-category, the same category) does not exist yet.

INSERT INTO trading_category_master (category_name, is_deleted, created_by, created_on)
SELECT 'Sheets & Plates', b'0', 1, NOW() FROM DUAL WHERE NOT EXISTS (
    SELECT 1 FROM trading_category_master WHERE category_name = 'Sheets & Plates' AND COALESCE(is_deleted, 0) = 0);
INSERT INTO trading_category_master (category_name, is_deleted, created_by, created_on)
SELECT 'Coils', b'0', 1, NOW() FROM DUAL WHERE NOT EXISTS (
    SELECT 1 FROM trading_category_master WHERE category_name = 'Coils' AND COALESCE(is_deleted, 0) = 0);
INSERT INTO trading_category_master (category_name, is_deleted, created_by, created_on)
SELECT 'Sections', b'0', 1, NOW() FROM DUAL WHERE NOT EXISTS (
    SELECT 1 FROM trading_category_master WHERE category_name = 'Sections' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'HR Sheets', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sheets & Plates' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'HR Sheets' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'CR Sheets', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sheets & Plates' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'CR Sheets' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'GP Sheets', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sheets & Plates' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'GP Sheets' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'Coated Sheets', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sheets & Plates' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'Coated Sheets' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'SS Sheets', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sheets & Plates' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'SS Sheets' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'HRPO Sheets', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sheets & Plates' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'HRPO Sheets' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;

INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'HR Coils', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Coils' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'HR Coils' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'CR Coil', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Coils' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'CR Coil' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'GP Coils', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Coils' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'GP Coils' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'HRPO Coils', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Coils' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'HRPO Coils' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'SS Coils', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Coils' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'SS Coils' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'Coated Coils', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Coils' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'Coated Coils' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;

INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'Angles', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sections' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'Angles' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'Channels', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sections' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'Channels' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'I Beams', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sections' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'I Beams' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'Flats', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sections' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'Flats' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'TMT Rebars', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sections' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'TMT Rebars' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'C purlins', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sections' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'C purlins' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'Z Purlins', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sections' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'Z Purlins' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'H beams', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sections' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'H beams' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;
INSERT INTO trading_subcategory_master (subcategory_name, category_id, is_deleted, created_by, created_on)
SELECT 'Wire rods', c.category_id, b'0', 1, NOW() FROM trading_category_master c
WHERE c.category_name = 'Sections' AND COALESCE(c.is_deleted, 0) = 0
  AND NOT EXISTS (SELECT 1 FROM trading_subcategory_master s WHERE s.subcategory_name = 'Wire rods' AND s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0)
ORDER BY c.category_id LIMIT 1;

-- Check:
-- SELECT c.category_name, s.subcategory_name FROM trading_category_master c
-- LEFT JOIN trading_subcategory_master s ON s.category_id = c.category_id AND COALESCE(s.is_deleted, 0) = 0
-- WHERE c.category_name IN ('Sheets & Plates', 'Coils', 'Sections') AND COALESCE(c.is_deleted, 0) = 0 ORDER BY 1, 2;
