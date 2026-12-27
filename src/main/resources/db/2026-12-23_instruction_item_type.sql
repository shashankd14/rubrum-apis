-- item type per packet, sent as itemType on /instruction/save and /instruction/update
-- run this BEFORE deploying the build that maps the column, otherwise every instruction query fails
ALTER TABLE product_instruction ADD COLUMN item_type VARCHAR(100) NULL;
