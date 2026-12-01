-- Output GST tax types for Quotation / Proforma / DO / DC.
-- A quotation picks ONE tax type. For intra-state that one term carries the full 18% with scope
-- INTRA_STATE; the screens split it into "Output CGST @ 9%" and "Output SGST @ 9%".
-- For inter-state the term has scope INTER_STATE and shows as "Output IGST @ 18%".
-- Safe to re-run: a term is added only if no active term with the same name exists.

INSERT INTO trading_commercial_term_master (term_type, term_name, tax_scope, tax_rate, sort_order, is_deleted, created_by, created_on)
SELECT 'TAX_TYPE', 'Output CGST @9% + Output SGST @9% (Intra-state)', 'INTRA_STATE', 18, 1, b'0', 1, NOW()
FROM DUAL WHERE NOT EXISTS (
    SELECT 1 FROM trading_commercial_term_master
    WHERE term_type = 'TAX_TYPE' AND term_name = 'Output CGST @9% + Output SGST @9% (Intra-state)' AND COALESCE(is_deleted, 0) = 0);

INSERT INTO trading_commercial_term_master (term_type, term_name, tax_scope, tax_rate, sort_order, is_deleted, created_by, created_on)
SELECT 'TAX_TYPE', 'Output IGST @18% (Inter-state)', 'INTER_STATE', 18, 2, b'0', 1, NOW()
FROM DUAL WHERE NOT EXISTS (
    SELECT 1 FROM trading_commercial_term_master
    WHERE term_type = 'TAX_TYPE' AND term_name = 'Output IGST @18% (Inter-state)' AND COALESCE(is_deleted, 0) = 0);

-- Existing tax types without a scope: set it from the name so the split and the auto state check work.
UPDATE trading_commercial_term_master SET tax_scope = 'INTER_STATE'
WHERE term_type = 'TAX_TYPE' AND (tax_scope IS NULL OR tax_scope = '') AND (UPPER(term_name) LIKE '%IGST%' OR UPPER(term_name) LIKE '%INTER%');
UPDATE trading_commercial_term_master SET tax_scope = 'INTRA_STATE'
WHERE term_type = 'TAX_TYPE' AND (tax_scope IS NULL OR tax_scope = '') AND (UPPER(term_name) LIKE '%CGST%' OR UPPER(term_name) LIKE '%SGST%' OR UPPER(term_name) LIKE '%INTRA%');

-- Optional, run by hand after checking: the separate 9% CGST / SGST terms cannot be picked together
-- on a quotation, so hide them once the combined term above is in use.
-- SELECT commercial_term_id, term_name, tax_scope, tax_rate FROM trading_commercial_term_master WHERE term_type = 'TAX_TYPE' AND COALESCE(is_deleted, 0) = 0;
-- UPDATE trading_commercial_term_master SET is_deleted = b'1', updated_on = NOW()
-- WHERE term_type = 'TAX_TYPE' AND tax_rate = 9 AND (term_name LIKE '%CGST%' OR term_name LIKE '%SGST%') AND term_name NOT LIKE '%+%';
