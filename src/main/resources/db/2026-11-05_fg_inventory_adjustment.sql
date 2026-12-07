-- FG (cut-to-length) inventory adjustment: reference + status per packet
ALTER TABLE product_instruction
  ADD COLUMN fg_reference_id VARCHAR(50) NULL,
  ADD COLUMN fg_inv_stts VARCHAR(50) NULL;

CREATE INDEX idx_instruction_fg_reference_id ON product_instruction (fg_reference_id);
