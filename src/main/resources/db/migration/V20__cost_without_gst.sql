-- GST is input tax credit, not a cost. From this version the item cost (and the weighted average cost)
-- leaves out the inward's CGST/SGST/IGST (done in the costing query, no data change needed) and an
-- accepted debit note lowers the cost only by its taxable amount.
--
-- This script fixes cost_reduction already saved for accepted debit notes, which included the
-- debit note's tax. Run it once, after deploying the API. Safe to inspect first with the SELECT at the end.

-- 1) Debit notes with item lines: take each line's tax back out of its item.
UPDATE trading_inward_items child
JOIN (
    SELECT dn.itemchild_id, SUM(COALESCE(dn.tax_amount, 0)) tax
    FROM trading_inward_debit_note_item dn
    JOIN trading_inward i ON i.inward_id = dn.inward_id AND COALESCE(i.raise_debit_note, 0) = 1
    JOIN trading_inward_recovery r ON r.inward_id = dn.inward_id
        AND r.debit_note_no IS NOT NULL AND r.debit_note_status = 'ACCEPTED'
    WHERE dn.itemchild_id IS NOT NULL
    GROUP BY dn.itemchild_id
) fix ON fix.itemchild_id = child.itemchild_id
SET child.cost_reduction = GREATEST(COALESCE(child.cost_reduction, 0) - fix.tax, 0);

-- 2) Debit notes without item lines: the tax was shared by shortage KG (by actual weight when
--    nothing was short); take the same share back out.
UPDATE trading_inward_items child
JOIN (
    SELECT c.itemchild_id,
           ROUND(r.tax_amount * CASE WHEN w.short_kg > 0 THEN GREATEST(COALESCE(c.invoice_weight, 0) - COALESCE(c.net_weight, 0), 0) / w.short_kg
                                     WHEN w.net_kg > 0 THEN GREATEST(COALESCE(c.net_weight, 0), 0) / w.net_kg
                                     ELSE 1 / w.items END, 2) tax
    FROM trading_inward_items c
    JOIN trading_inward i ON i.inward_id = c.inwardid AND COALESCE(i.raise_debit_note, 0) = 1
    JOIN trading_inward_recovery r ON r.inward_id = c.inwardid
        AND r.debit_note_no IS NOT NULL AND r.debit_note_status = 'ACCEPTED' AND COALESCE(r.tax_amount, 0) > 0
    JOIN (
        SELECT inwardid,
               SUM(GREATEST(COALESCE(invoice_weight, 0) - COALESCE(net_weight, 0), 0)) short_kg,
               SUM(GREATEST(COALESCE(net_weight, 0), 0)) net_kg,
               COUNT(*) items
        FROM trading_inward_items WHERE COALESCE(is_deleted, 0) = 0 GROUP BY inwardid
    ) w ON w.inwardid = c.inwardid
    WHERE COALESCE(c.is_deleted, 0) = 0
      AND NOT EXISTS (SELECT 1 FROM trading_inward_debit_note_item dn WHERE dn.inward_id = c.inwardid)
) fix ON fix.itemchild_id = child.itemchild_id
SET child.cost_reduction = GREATEST(COALESCE(child.cost_reduction, 0) - fix.tax, 0);

-- Check: items of accepted debit notes and their cost reduction now.
-- SELECT r.inward_id, r.debit_note_no, r.debit_taxable, r.tax_amount, c.itemchild_id, c.cost_reduction
-- FROM trading_inward_recovery r JOIN trading_inward_items c ON c.inwardid = r.inward_id AND COALESCE(c.is_deleted, 0) = 0
-- WHERE r.debit_note_status = 'ACCEPTED' ORDER BY r.inward_id, c.itemchild_id;
