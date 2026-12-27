-- finished weight (KG) of a packet at the moment its finish was cancelled (FGtoWIP); the cancel overwrites actualweight
-- run this BEFORE deploying the build that maps the column, otherwise every instruction query fails
ALTER TABLE product_instruction ADD COLUMN fg_reversal_weight FLOAT NULL;
