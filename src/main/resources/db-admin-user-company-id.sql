-- Run BEFORE deploying: without this column every admin_user query, login included, fails with "Unknown column".
-- Skip it if admin_user already has company_id.
ALTER TABLE admin_user
    ADD COLUMN company_id INT NULL;
