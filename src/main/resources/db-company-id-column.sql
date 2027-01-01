-- Run together with deploying the build that uses company_id: the old build needs `id`, the new one `company_id`.

-- 1. Check first: any view or routine listed here that uses product_company_details.id must be updated too.
SELECT table_name AS name, 'VIEW' AS type FROM information_schema.views
 WHERE table_schema = DATABASE() AND view_definition LIKE '%product_company_details%'
UNION ALL
SELECT routine_name, routine_type FROM information_schema.routines
 WHERE routine_schema = DATABASE() AND routine_definition LIKE '%product_company_details%';

-- 2. Rename (values and auto increment are kept).
ALTER TABLE product_company_details
    CHANGE COLUMN id company_id INT NOT NULL AUTO_INCREMENT;
