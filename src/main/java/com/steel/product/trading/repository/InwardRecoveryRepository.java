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
			r.setDebitQty(positive(r.getDebitQty(), "Enter the debit note quantity."));
			r.setDebitRate(positive(r.getDebitRate(), "Enter the debit note rate."));
			String unit = "Per MT".equalsIgnoreCase(r.getDebitRateUnit()) ? "Per MT" : "Per KG";
			r.setDebitRateUnit(unit);
			BigDecimal quantity = "Per MT".equals(unit) ? r.getDebitQty().divide(THOUSAND, 6, RoundingMode.HALF_UP) : r.getDebitQty();
			r.setDebitTaxable(money(quantity.multiply(r.getDebitRate())));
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
		if (!deductFreight && !raiseDebitNote) {
			jdbc.update("DELETE FROM trading_inward_recovery WHERE inward_id = ?", inwardId);
			return null;
		}
		boolean debit = raiseDebitNote;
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
		return load(Collections.singletonList(inwardId)).get(inwardId);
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

	/** One page of debit notes, newest first. Filters are optional. */
	public java.util.List<Map<String, Object>> list(String searchText, Integer vendorId, String status, int pageNo, int pageSize) {
		MapSqlParameterSource p = filters(searchText, vendorId, status)
				.addValue("limit", pageSize).addValue("offset", (pageNo - 1) * pageSize);
		return named.query("SELECT r.inward_id, i.inward_no, r.debit_note_no, r.debit_note_date, COALESCE(r.vendor_id, i.vendor_id) vendor_id,"
				+ " COALESCE(NULLIF(v.vendor_name, ''), v.vendor_nickname) vendor_name, v.gst_number, v.vendor_nickname vendor_code,"
				+ " r.debit_qty, r.debit_total, r.debit_note_status" + LIST_FROM + where(searchText, vendorId, status)
				+ " ORDER BY r.recovery_id DESC LIMIT :limit OFFSET :offset", p, (rs, n) -> {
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
		return jdbc.update("UPDATE trading_inward_recovery SET debit_note_status = ?, status_updated_by = ?, status_updated_on = NOW()"
				+ " WHERE inward_id = ? AND debit_note_no IS NOT NULL AND debit_note_status <> 'CANCELLED'", status, userId, inwardId) > 0;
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
