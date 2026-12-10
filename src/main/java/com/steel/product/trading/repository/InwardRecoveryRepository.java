package com.steel.product.trading.repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Date;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.steel.product.trading.request.InwardRecovery;

/** The one trading_inward_recovery row of an inward: freight deduction and debit note. */
@Repository
public class InwardRecoveryRepository {

	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
	private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);

	private final JdbcTemplate jdbc;
	private final NamedParameterJdbcTemplate named;

	public InwardRecoveryRepository(JdbcTemplate jdbc, NamedParameterJdbcTemplate named) {
		this.jdbc = jdbc;
		this.named = named;
	}

	/**
	 * Checks the entered values and recalculates every amount. Fields of a section that is
	 * switched off are cleared, so a stale amount is never saved.
	 */
	public static InwardRecovery normalize(InwardRecovery input, boolean deductFreight, boolean raiseDebitNote) {
		InwardRecovery r = input == null ? new InwardRecovery() : input;
		if (deductFreight) {
			r.setFreightQty(positive(r.getFreightQty(), "Enter the freight deduction quantity."));
			r.setFreightRate(positive(r.getFreightRate(), "Enter the freight deduction rate."));
			r.setFreightAmount(money(r.getFreightQty().multiply(r.getFreightRate())));
		} else {
			r.setFreightQty(null); r.setFreightRate(null); r.setFreightAmount(null);
		}
		if (raiseDebitNote) {
			BigDecimal lineTaxRate = r.getTaxRate() == null ? BigDecimal.ZERO : r.getTaxRate();
			if (lineTaxRate.signum() < 0 || lineTaxRate.compareTo(HUNDRED) > 0) throw new IllegalArgumentException("Enter a tax rate between 0 and 100.");
			if (normalizeItems(r, lineTaxRate)) {
				r.setTaxRate(lineTaxRate);
				r.setReason(limit(r.getReason() == null || r.getReason().trim().isEmpty() ? "Material Shortage" : r.getReason().trim(), 255));
				r.setMaterialDescription(limit(r.getMaterialDescription(), 1000));
				r.setDebitRemark(limit(r.getDebitRemark(), 2000));
				r.setOriginalInvoiceNo(limit(r.getOriginalInvoiceNo(), 100));
				r.setTaxName(limit(r.getTaxName(), 100));
				if (r.getDebitNoteDate() == null) r.setDebitNoteDate(new Date());
				return r;
			}
			// One amount for the whole inward. Quantity and rate are optional: the amount can be typed
			// directly. When both are given and no amount is typed, the amount is quantity x rate.
			r.setDebitQty(optional(r.getDebitQty(), "Enter a debit note quantity of 0 or more."));
			r.setDebitRate(optional(r.getDebitRate(), "Enter a debit note rate of 0 or more."));
			String unit = "Per MT".equalsIgnoreCase(r.getDebitRateUnit()) ? "Per MT" : "Per KG";
			r.setDebitRateUnit(unit);
			BigDecimal typed = r.getDebitTaxable();
			if (typed != null && typed.signum() < 0) throw new IllegalArgumentException("Enter a debit note amount of 0 or more.");
			if ((typed == null || typed.signum() == 0) && r.getDebitQty() != null && r.getDebitRate() != null) {
				BigDecimal quantity = "Per MT".equals(unit) ? r.getDebitQty().divide(THOUSAND, 6, RoundingMode.HALF_UP) : r.getDebitQty();
				typed = quantity.multiply(r.getDebitRate());
			}
			if (typed == null || typed.signum() <= 0)
				throw new IllegalArgumentException("Enter the debit note amount, or a quantity and rate.");
			r.setDebitTaxable(money(typed));
			BigDecimal taxRate = r.getTaxRate() == null ? BigDecimal.ZERO : r.getTaxRate();
			if (taxRate.signum() < 0 || taxRate.compareTo(HUNDRED) > 0) throw new IllegalArgumentException("Enter a tax rate between 0 and 100.");
			r.setTaxRate(taxRate);
			r.setTaxAmount(money(r.getDebitTaxable().multiply(taxRate).divide(HUNDRED, 6, RoundingMode.HALF_UP)));
			r.setDebitTotal(money(r.getDebitTaxable().add(r.getTaxAmount())));
			r.setReason(limit(r.getReason() == null || r.getReason().trim().isEmpty() ? "Material Shortage" : r.getReason().trim(), 255));
			r.setMaterialDescription(limit(r.getMaterialDescription(), 1000));
			r.setDebitRemark(limit(r.getDebitRemark(), 2000));
			r.setOriginalInvoiceNo(limit(r.getOriginalInvoiceNo(), 100));
			r.setTaxName(limit(r.getTaxName(), 100));
			if (r.getDebitNoteDate() == null) r.setDebitNoteDate(new Date());
		}
		return r;
	}

	/**
	 * Saves the recovery of an inward. With neither section on, the row is removed.
	 * A debit note keeps the number it was first given.
	 */
	public InwardRecovery save(int inwardId, Integer vendorId, InwardRecovery r, boolean deductFreight, boolean raiseDebitNote, Integer userId) {
		return save(inwardId, vendorId, r, deductFreight, raiseDebitNote, userId, null);
	}

	/**
	 * Saves the recovery, its debit note item lines and the items' cost reduction.
	 * @param childIdsInOrder inward item ids in the order of the request's item list (resolves a line's itemIndex)
	 */
	public InwardRecovery save(int inwardId, Integer vendorId, InwardRecovery r, boolean deductFreight, boolean raiseDebitNote, Integer userId,
			java.util.List<Integer> childIdsInOrder) {
		if (!deductFreight && !raiseDebitNote) {
			jdbc.update("DELETE FROM trading_inward_recovery WHERE inward_id = ?", inwardId);
			jdbc.update("DELETE FROM trading_inward_debit_note_item WHERE inward_id = ?", inwardId);
			recomputeCostReduction(inwardId);
			return null;
		}
		boolean debit = raiseDebitNote;
		String debitBefore = debitSignature(inwardId);
		jdbc.update("INSERT INTO trading_inward_recovery (inward_id, vendor_id, freight_qty, freight_rate, freight_amount, "
				+ "debit_note_date, original_invoice_no, original_invoice_date, reason, material_description, debit_qty, debit_rate, "
				+ "debit_rate_unit, debit_taxable, tax_name, tax_rate, tax_amount, debit_total, debit_remark, created_by, created_on) "
				+ "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NOW()) "
				+ "ON DUPLICATE KEY UPDATE vendor_id = VALUES(vendor_id), freight_qty = VALUES(freight_qty), freight_rate = VALUES(freight_rate), "
				+ "freight_amount = VALUES(freight_amount), debit_note_date = COALESCE(debit_note_date, VALUES(debit_note_date)), "
				+ "original_invoice_no = VALUES(original_invoice_no), original_invoice_date = VALUES(original_invoice_date), reason = VALUES(reason), "
				+ "material_description = VALUES(material_description), debit_qty = VALUES(debit_qty), debit_rate = VALUES(debit_rate), "
				+ "debit_rate_unit = VALUES(debit_rate_unit), debit_taxable = VALUES(debit_taxable), tax_name = VALUES(tax_name), "
				+ "tax_rate = VALUES(tax_rate), tax_amount = VALUES(tax_amount), debit_total = VALUES(debit_total), "
				+ "debit_remark = VALUES(debit_remark), updated_by = VALUES(created_by), updated_on = NOW()",
				inwardId, vendorId, r.getFreightQty(), r.getFreightRate(), r.getFreightAmount(),
				debit ? r.getDebitNoteDate() : null, debit ? r.getOriginalInvoiceNo() : null, debit ? r.getOriginalInvoiceDate() : null,
				debit ? r.getReason() : null, debit ? r.getMaterialDescription() : null, debit ? r.getDebitQty() : null,
				debit ? r.getDebitRate() : null, debit ? r.getDebitRateUnit() : null, debit ? r.getDebitTaxable() : null,
				debit ? r.getTaxName() : null, debit ? r.getTaxRate() : null, debit ? r.getTaxAmount() : null,
				debit ? r.getDebitTotal() : null, debit ? r.getDebitRemark() : null, userId);
		if (debit) {
			jdbc.update("UPDATE trading_inward_recovery SET debit_note_no = CONCAT('DN-', LPAD(recovery_id, 7, '0')) "
					+ "WHERE inward_id = ? AND debit_note_no IS NULL", inwardId);
		} else {
			// Debit note withdrawn: keep only the freight deduction.
			jdbc.update("UPDATE trading_inward_recovery SET debit_note_no = NULL, debit_note_date = NULL WHERE inward_id = ?", inwardId);
		}
		saveItems(inwardId, debit ? r.getItems() : null, childIdsInOrder);
		if (debit && debitBefore != null && !debitBefore.equals(debitSignature(inwardId))) {
			// An edited debit note needs the vendor's approval again.
			jdbc.update("UPDATE trading_inward_recovery SET debit_note_status = 'PENDING', status_updated_by = ?, status_updated_on = NOW() "
					+ "WHERE inward_id = ? AND debit_note_status IN ('ACCEPTED', 'REJECTED')", userId, inwardId);
		}
		recomputeCostReduction(inwardId);
		return load(Collections.singletonList(inwardId)).get(inwardId);
	}

	/**
	 * The debit note's saved values and item lines as one string, to tell whether a save changed it.
	 * Null when the inward has no debit note yet.
	 */
	private String debitSignature(int inwardId) {
		java.util.List<String> head = jdbc.queryForList("SELECT CONCAT_WS('|', original_invoice_no, original_invoice_date, reason, "
				+ "material_description, debit_qty, debit_rate, debit_rate_unit, debit_taxable, tax_name, tax_rate, tax_amount, debit_total, "
				+ "debit_remark) FROM trading_inward_recovery WHERE inward_id = ? AND debit_note_no IS NOT NULL", String.class, inwardId);
		if (head.isEmpty()) return null;
		java.util.List<String> lines = jdbc.queryForList("SELECT CONCAT_WS('|', item_id, item_name, qty_kg, rate, amount, tax_amount, total) "
				+ "FROM trading_inward_debit_note_item WHERE inward_id = ? ORDER BY sort_order", String.class, inwardId);
		return head.get(0) + "#" + String.join(";", lines);
	}

	private void saveItems(int inwardId, java.util.List<com.steel.product.trading.request.DebitNoteItem> lines, java.util.List<Integer> childIdsInOrder) {
		jdbc.update("DELETE FROM trading_inward_debit_note_item WHERE inward_id = ?", inwardId);
		if (lines == null) return;
		java.util.Set<Integer> ownItems = new java.util.HashSet<>(jdbc.queryForList(
				"SELECT itemchild_id FROM trading_inward_items WHERE inwardid = ? AND COALESCE(is_deleted, 0) = 0", Integer.class, inwardId));
		int order = 0;
		for (com.steel.product.trading.request.DebitNoteItem line : lines) {
			Integer childId = line.getItemchildId();
			if ((childId == null || !ownItems.contains(childId)) && line.getItemIndex() != null && childIdsInOrder != null
					&& line.getItemIndex() >= 0 && line.getItemIndex() < childIdsInOrder.size()) {
				childId = childIdsInOrder.get(line.getItemIndex());
			}
			if (childId != null && !ownItems.contains(childId)) childId = null;
			jdbc.update("INSERT INTO trading_inward_debit_note_item (inward_id, itemchild_id, item_id, item_name, qty_kg, rate, amount, "
					+ "tax_amount, total, sort_order) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)", inwardId, childId, line.getItemId(),
					line.getItemName(), line.getQtyKg(), line.getRate(), line.getAmount(), line.getTaxAmount(), line.getTotal(), order++);
		}
	}

	/**
	 * Cost reduction of each inward item: its share of the freight deduction (by shortage KG = invoice -
	 * actual weight; by actual weight when nothing is short) plus, once the vendor has ACCEPTED the debit
	 * note, its debit note lines without tax (a debit note without item lines is shared by shortage KG).
	 * GST is input tax credit, not a cost, so the debit note's tax never lowers the item cost.
	 * Quantity, invoice weight and invoice value are not touched.
	 */
	public void recomputeCostReduction(int inwardId) {
		java.util.List<Object[]> items = jdbc.query("SELECT itemchild_id, COALESCE(invoice_weight, 0) invoice_weight, COALESCE(net_weight, 0) net_weight "
				+ "FROM trading_inward_items WHERE inwardid = ? AND COALESCE(is_deleted, 0) = 0 ORDER BY itemchild_id",
				(rs, i) -> new Object[] { rs.getInt("itemchild_id"), rs.getBigDecimal("invoice_weight"), rs.getBigDecimal("net_weight") }, inwardId);
		if (items.isEmpty()) return;
		java.util.List<Object[]> header = jdbc.query("SELECT COALESCE(i.deduct_freight, 0) deduct_freight, COALESCE(i.raise_debit_note, 0) raise_debit_note, "
				+ "r.freight_amount, COALESCE(r.debit_taxable, r.debit_total - COALESCE(r.tax_amount, 0)) debit_taxable, r.debit_note_no, r.debit_note_status FROM trading_inward i "
				+ "LEFT JOIN trading_inward_recovery r ON r.inward_id = i.inward_id WHERE i.inward_id = ?",
				(rs, i) -> new Object[] { rs.getBoolean("deduct_freight"), rs.getBoolean("raise_debit_note"), rs.getBigDecimal("freight_amount"),
						rs.getBigDecimal("debit_taxable"), rs.getString("debit_note_no"), rs.getString("debit_note_status") }, inwardId);
		BigDecimal freight = BigDecimal.ZERO, debitTaxable = BigDecimal.ZERO;
		boolean debitAccepted = false;
		if (!header.isEmpty()) {
			Object[] h = header.get(0);
			if (Boolean.TRUE.equals(h[0]) && h[2] != null) freight = (BigDecimal) h[2];
			debitAccepted = Boolean.TRUE.equals(h[1]) && h[4] != null && "ACCEPTED".equals(h[5]);
			if (debitAccepted && h[3] != null) debitTaxable = (BigDecimal) h[3];
		}
		Map<Integer, BigDecimal> reduction = new java.util.LinkedHashMap<>();
		java.util.List<Integer> ids = new java.util.ArrayList<>();
		java.util.List<BigDecimal> shortage = new java.util.ArrayList<>();
		java.util.List<BigDecimal> actual = new java.util.ArrayList<>();
		for (Object[] item : items) {
			ids.add((Integer) item[0]);
			reduction.put((Integer) item[0], BigDecimal.ZERO);
			shortage.add(((BigDecimal) item[1]).subtract((BigDecimal) item[2]).max(BigDecimal.ZERO));
			actual.add(((BigDecimal) item[2]).max(BigDecimal.ZERO));
		}
		java.util.List<BigDecimal> weights = shortage.stream().anyMatch(w -> w.signum() > 0) ? shortage : actual;
		share(reduction, ids, weights, freight);
		if (debitAccepted) {
			java.util.List<Object[]> lines = jdbc.query("SELECT itemchild_id, amount FROM trading_inward_debit_note_item WHERE inward_id = ?",
					(rs, i) -> new Object[] { (Integer) rs.getObject("itemchild_id"), rs.getBigDecimal("amount") }, inwardId);
			BigDecimal unassigned = lines.isEmpty() ? debitTaxable : BigDecimal.ZERO;
			for (Object[] line : lines) {
				Integer childId = (Integer) line[0];
				if (childId != null && reduction.containsKey(childId)) reduction.merge(childId, (BigDecimal) line[1], BigDecimal::add);
				else unassigned = unassigned.add((BigDecimal) line[1]);
			}
			share(reduction, ids, weights, unassigned);
		}
		for (Map.Entry<Integer, BigDecimal> entry : reduction.entrySet()) {
			jdbc.update("UPDATE trading_inward_items SET cost_reduction = ? WHERE itemchild_id = ?", money(entry.getValue()), entry.getKey());
		}
	}

	/** Adds {@code amount} to the items in proportion to {@code weights}; the last item takes the rounding. */
	private static void share(Map<Integer, BigDecimal> reduction, java.util.List<Integer> ids, java.util.List<BigDecimal> weights, BigDecimal amount) {
		if (amount == null || amount.signum() == 0) return;
		BigDecimal total = weights.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
		BigDecimal given = BigDecimal.ZERO;
		for (int i = 0; i < ids.size(); i++) {
			BigDecimal part;
			if (i == ids.size() - 1) part = amount.subtract(given);
			else if (total.signum() > 0) part = money(amount.multiply(weights.get(i)).divide(total, 6, RoundingMode.HALF_UP));
			else part = money(amount.divide(BigDecimal.valueOf(ids.size()), 6, RoundingMode.HALF_UP));
			given = given.add(part);
			reduction.merge(ids.get(i), part, BigDecimal::add);
		}
	}

	/** Vendor of a saved, not deleted inward; null when the inward does not exist. */
	public Integer vendorOf(int inwardId) {
		return jdbc.query("SELECT vendor_id FROM trading_inward WHERE inward_id = ? AND COALESCE(is_deleted, 0) = 0",
				rs -> rs.next() ? Integer.valueOf(rs.getInt("vendor_id")) : null, inwardId);
	}

	/** Records on the inward that a debit note was raised. */
	public void markDebitNoteRaised(int inwardId) {
		jdbc.update("UPDATE trading_inward SET raise_debit_note = 1 WHERE inward_id = ?", inwardId);
	}

	public Map<Integer, InwardRecovery> load(Collection<Integer> inwardIds) {
		Map<Integer, InwardRecovery> result = new HashMap<>();
		if (inwardIds == null || inwardIds.isEmpty()) return result;
		named.query("SELECT * FROM trading_inward_recovery WHERE inward_id IN (:ids)",
				new MapSqlParameterSource("ids", inwardIds), rs -> { result.put(rs.getInt("inward_id"), map(rs)); });
		if (result.isEmpty()) return result;
		named.query("SELECT * FROM trading_inward_debit_note_item WHERE inward_id IN (:ids) ORDER BY inward_id, sort_order, debit_note_item_id",
				new MapSqlParameterSource("ids", result.keySet()), rs -> {
					InwardRecovery r = result.get(rs.getInt("inward_id"));
					if (r == null) return;
					com.steel.product.trading.request.DebitNoteItem line = new com.steel.product.trading.request.DebitNoteItem();
					line.setItemchildId((Integer) rs.getObject("itemchild_id"));
					line.setItemId((Integer) rs.getObject("item_id"));
					line.setItemName(rs.getString("item_name"));
					line.setQtyKg(rs.getBigDecimal("qty_kg"));
					line.setRate(rs.getBigDecimal("rate"));
					line.setAmount(rs.getBigDecimal("amount"));
					line.setTaxAmount(rs.getBigDecimal("tax_amount"));
					line.setTotal(rs.getBigDecimal("total"));
					if (r.getItems() == null) r.setItems(new java.util.ArrayList<>());
					r.getItems().add(line);
				});
		return result;
	}

	private static InwardRecovery map(ResultSet rs) throws SQLException {
		InwardRecovery r = new InwardRecovery();
		r.setFreightQty(rs.getBigDecimal("freight_qty"));
		r.setFreightRate(rs.getBigDecimal("freight_rate"));
		r.setFreightAmount(rs.getBigDecimal("freight_amount"));
		r.setDebitNoteNo(rs.getString("debit_note_no"));
		r.setDebitNoteDate(rs.getDate("debit_note_date"));
		r.setOriginalInvoiceNo(rs.getString("original_invoice_no"));
		r.setOriginalInvoiceDate(rs.getDate("original_invoice_date"));
		r.setReason(rs.getString("reason"));
		r.setMaterialDescription(rs.getString("material_description"));
		r.setDebitQty(rs.getBigDecimal("debit_qty"));
		r.setDebitRate(rs.getBigDecimal("debit_rate"));
		r.setDebitRateUnit(rs.getString("debit_rate_unit"));
		r.setDebitTaxable(rs.getBigDecimal("debit_taxable"));
		r.setTaxName(rs.getString("tax_name"));
		r.setTaxRate(rs.getBigDecimal("tax_rate"));
		r.setTaxAmount(rs.getBigDecimal("tax_amount"));
		r.setDebitTotal(rs.getBigDecimal("debit_total"));
		r.setDebitRemark(rs.getString("debit_remark"));
		r.setDebitNoteStatus(rs.getString("debit_note_status"));
		return r;
	}

	private static BigDecimal positive(BigDecimal value, String message) {
		if (value == null || value.signum() <= 0) throw new IllegalArgumentException(message);
		return value;
	}

	/**
	 * Item-wise debit note: each line's amount is typed, or quantity x rate per KG; tax per line; the
	 * header totals become the sum of the lines. Returns false when there are no item lines.
	 */
	private static boolean normalizeItems(InwardRecovery r, BigDecimal taxRate) {
		if (r.getItems() == null) return false;
		java.util.List<com.steel.product.trading.request.DebitNoteItem> lines = new java.util.ArrayList<>();
		for (com.steel.product.trading.request.DebitNoteItem line : r.getItems()) {
			if (line == null) continue;
			BigDecimal qty = optional(line.getQtyKg(), "Enter a debit note quantity of 0 or more.");
			BigDecimal rate = optional(line.getRate(), "Enter a debit note rate of 0 or more.");
			BigDecimal amount = line.getAmount();
			if (amount != null && amount.signum() < 0) throw new IllegalArgumentException("Enter a debit note amount of 0 or more.");
			if ((amount == null || amount.signum() == 0) && qty != null && rate != null) amount = qty.multiply(rate);
			if (amount == null || amount.signum() == 0) continue; // an empty line is dropped
			line.setQtyKg(qty);
			line.setRate(rate);
			line.setAmount(money(amount));
			line.setTaxAmount(money(line.getAmount().multiply(taxRate).divide(HUNDRED, 6, RoundingMode.HALF_UP)));
			line.setTotal(money(line.getAmount().add(line.getTaxAmount())));
			line.setItemName(limit(line.getItemName(), 255));
			lines.add(line);
		}
		if (lines.isEmpty()) {
			r.setItems(null);
			return false;
		}
		r.setItems(lines);
		BigDecimal taxable = BigDecimal.ZERO, tax = BigDecimal.ZERO, qty = BigDecimal.ZERO;
		boolean allQty = true;
		for (com.steel.product.trading.request.DebitNoteItem line : lines) {
			taxable = taxable.add(line.getAmount());
			tax = tax.add(line.getTaxAmount());
			if (line.getQtyKg() == null) allQty = false; else qty = qty.add(line.getQtyKg());
		}
		r.setDebitTaxable(money(taxable));
		r.setTaxAmount(money(tax));
		r.setDebitTotal(money(taxable.add(tax)));
		r.setDebitQty(allQty ? qty : null);
		r.setDebitRate(lines.size() == 1 ? lines.get(0).getRate() : null);
		r.setDebitRateUnit("Per KG");
		return true;
	}

	/** Null stays null (not entered); otherwise must not be negative. */
	private static BigDecimal optional(BigDecimal value, String message) {
		if (value == null || value.signum() == 0) return value == null ? null : value;
		if (value.signum() < 0) throw new IllegalArgumentException(message);
		return value;
	}

	private static BigDecimal money(BigDecimal value) {
		return value.setScale(2, RoundingMode.HALF_UP);
	}

	private static String limit(String value, int max) {
		if (value == null) return null;
		String trimmed = value.trim();
		return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
	}

	// ---- Debit Notes screen ----

	public static final java.util.Set<String> STATUSES = new java.util.HashSet<>(java.util.Arrays.asList("PENDING", "ACCEPTED", "REJECTED", "CANCELLED"));

	private static final String LIST_FROM = " FROM trading_inward_recovery r"
			+ " JOIN trading_inward i ON i.inward_id = r.inward_id AND COALESCE(i.is_deleted, 0) = 0"
			+ " LEFT JOIN trading_vendor_master v ON v.vendor_id = COALESCE(r.vendor_id, i.vendor_id)"
			+ " WHERE r.debit_note_no IS NOT NULL";

	/** Sortable columns of the Debit Notes list and the SQL they order by. */
	private static final Map<String, String> LIST_SORT;
	static {
		Map<String, String> sort = new HashMap<>();
		sort.put("number", "r.recovery_id");
		sort.put("inward", "i.inward_no");
		sort.put("date", "r.debit_note_date");
		sort.put("vendor", "COALESCE(NULLIF(v.vendor_name, ''), v.vendor_nickname)");
		sort.put("qty", "r.debit_qty");
		sort.put("amount", "r.debit_total");
		sort.put("status", "r.debit_note_status");
		LIST_SORT = Collections.unmodifiableMap(sort);
	}

	/** One page of debit notes, newest first unless a listed column is chosen. Filters are optional. */
	public java.util.List<Map<String, Object>> list(String searchText, Integer vendorId, String status, int pageNo, int pageSize) {
		return list(searchText, vendorId, status, pageNo, pageSize, null, null);
	}

	public java.util.List<Map<String, Object>> list(String searchText, Integer vendorId, String status, int pageNo, int pageSize,
			String sortColumn, String sortOrder) {
		String sortSql = sortColumn == null ? null : LIST_SORT.get(sortColumn);
		String orderBy = (sortSql == null ? "" : sortSql + ("ASC".equalsIgnoreCase(sortOrder) ? " ASC, " : " DESC, ")) + "r.recovery_id DESC";
		MapSqlParameterSource p = filters(searchText, vendorId, status)
				.addValue("limit", pageSize).addValue("offset", (pageNo - 1) * pageSize);
		return named.query("SELECT r.inward_id, i.inward_no, r.debit_note_no, r.debit_note_date, COALESCE(r.vendor_id, i.vendor_id) vendor_id,"
				+ " COALESCE(NULLIF(v.vendor_name, ''), v.vendor_nickname) vendor_name, v.gst_number, v.vendor_nickname vendor_code,"
				+ " r.debit_qty, r.debit_total, r.debit_note_status" + LIST_FROM + where(searchText, vendorId, status)
				+ " ORDER BY " + orderBy + " LIMIT :limit OFFSET :offset", p, (rs, n) -> {
					Map<String, Object> row = new java.util.LinkedHashMap<>();
					row.put("inwardId", rs.getInt("inward_id"));
					row.put("inwardNo", rs.getString("inward_no"));
					row.put("debitNoteNo", rs.getString("debit_note_no"));
					row.put("debitNoteDate", rs.getDate("debit_note_date"));
					row.put("vendorId", rs.getObject("vendor_id"));
					row.put("vendorName", rs.getString("vendor_name"));
					row.put("vendorGst", rs.getString("gst_number"));
					row.put("vendorCode", rs.getString("vendor_code"));
					row.put("debitQty", rs.getBigDecimal("debit_qty"));
					row.put("debitTotal", rs.getBigDecimal("debit_total"));
					row.put("status", rs.getString("debit_note_status"));
					return row;
				});
	}

	public long count(String searchText, Integer vendorId, String status) {
		Long total = named.queryForObject("SELECT COUNT(*)" + LIST_FROM + where(searchText, vendorId, status), filters(searchText, vendorId, status), Long.class);
		return total == null ? 0 : total;
	}

	/** Totals for the summary cards: all debit notes except cancelled ones, and per status. */
	public Map<String, Object> summary() {
		Map<String, Object> result = new java.util.LinkedHashMap<>();
		for (String key : new String[] { "pending", "accepted", "rejected" }) result.put(key, bucket(0, BigDecimal.ZERO));
		long count = 0;
		BigDecimal amount = BigDecimal.ZERO;
		java.util.List<Map<String, Object>> rows = jdbc.queryForList("SELECT r.debit_note_status status, COUNT(*) cnt, COALESCE(SUM(r.debit_total), 0) amount"
				+ LIST_FROM + " GROUP BY r.debit_note_status");
		for (Map<String, Object> row : rows) {
			String status = String.valueOf(row.get("status"));
			if ("CANCELLED".equals(status)) continue;
			long rowCount = ((Number) row.get("cnt")).longValue();
			BigDecimal rowAmount = new BigDecimal(String.valueOf(row.get("amount")));
			count += rowCount;
			amount = amount.add(rowAmount);
			String key = status.toLowerCase();
			if (result.containsKey(key)) result.put(key, bucket(rowCount, rowAmount));
		}
		result.put("total", bucket(count, amount));
		return result;
	}

	/**
	 * Sets the status of a debit note; a cancelled one cannot change again. Returns false when not found.
	 * Transactional: the pool runs with auto-commit off, so an update outside a transaction is never committed.
	 */
	@org.springframework.transaction.annotation.Transactional
	public boolean updateStatus(int inwardId, String status, Integer userId) {
		boolean changed = jdbc.update("UPDATE trading_inward_recovery SET debit_note_status = ?, status_updated_by = ?, status_updated_on = NOW()"
				+ " WHERE inward_id = ? AND debit_note_no IS NOT NULL AND debit_note_status <> 'CANCELLED'", status, userId, inwardId) > 0;
		// Only an accepted debit note lowers the items' cost; any other status puts it back.
		if (changed) recomputeCostReduction(inwardId);
		return changed;
	}

	private static Map<String, Object> bucket(long count, BigDecimal amount) {
		Map<String, Object> bucket = new java.util.LinkedHashMap<>();
		bucket.put("count", count);
		bucket.put("amount", amount.setScale(2, RoundingMode.HALF_UP));
		return bucket;
	}

	private static String where(String searchText, Integer vendorId, String status) {
		StringBuilder sql = new StringBuilder();
		if (searchText != null && !searchText.trim().isEmpty()) {
			sql.append(" AND (r.debit_note_no LIKE :search OR i.inward_no LIKE :search OR v.vendor_name LIKE :search OR v.vendor_nickname LIKE :search OR v.gst_number LIKE :search)");
		}
		if (vendorId != null) sql.append(" AND COALESCE(r.vendor_id, i.vendor_id) = :vendorId");
		if (status != null && !status.trim().isEmpty()) sql.append(" AND r.debit_note_status = :status");
		return sql.toString();
	}

	private static MapSqlParameterSource filters(String searchText, Integer vendorId, String status) {
		return new MapSqlParameterSource()
				.addValue("search", "%" + (searchText == null ? "" : searchText.trim()) + "%")
				.addValue("vendorId", vendorId)
				.addValue("status", status == null ? null : status.trim().toUpperCase());
	}
}
