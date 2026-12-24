package com.steel.product.trading.repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.steel.product.trading.service.InwardAttachmentService;

/**
 * Inward vehicle entries (trading_inward_vehicle): the vehicle, its weighbridge weighment and the invoices it carried.
 * Each invoice is received as a normal inward and linked here once that inward is saved.
 */
@Repository
public class InwardVehicleRepository {

	private static final Pattern VEHICLE = Pattern.compile("^[A-Z0-9]{4,15}$");
	private static final BigDecimal MAX_KG = new BigDecimal("200000");

	private final NamedParameterJdbcTemplate jdbc;

	private final InwardAttachmentService attachments;

	public InwardVehicleRepository(NamedParameterJdbcTemplate jdbc, InwardAttachmentService attachments) {
		this.jdbc = jdbc;
		this.attachments = attachments;
	}

	/** Creates or updates an entry; returns its id. Invoices already received cannot be removed. */
	@Transactional
	public int save(Map<String, Object> input, Integer userId) {
		Integer id = integer(input.get("vehicleEntryId"));
		String vehicle = text(input.get("vehicleNo")).replaceAll("[^A-Za-z0-9]", "").toUpperCase();
		if (!VEHICLE.matcher(vehicle).matches()) throw new IllegalArgumentException("Enter a valid vehicle number.");
		Integer weighbridgeId = integer(input.get("weighbridgeId"));
		if (weighbridgeId == null) throw new IllegalArgumentException("Select the weighbridge.");
		Integer locationId = integer(input.get("locationId"));
		if (locationId == null) throw new IllegalArgumentException("Select the receiving location.");
		BigDecimal gross = kg(input.get("grossKg"), "Gross weight");
		BigDecimal tare = kg(input.get("tareKg"), "Tare weight");
		if (tare.compareTo(gross) >= 0) throw new IllegalArgumentException("Tare weight must be less than the gross weight.");
		BigDecimal net = gross.subtract(tare);
		LocalDateTime when = dateTime(input.get("entryDate"));
		List<String> invoices = invoices(input.get("invoices"));
		if (invoices.isEmpty()) throw new IllegalArgumentException("Add at least one invoice number.");
		// Older clients do not send the slips; the saved ones are then kept.
		List<Map<String, Object>> slips = input.get("weighmentSlipsJson") == null ? null
				: attachments.normalize(String.valueOf(input.get("weighmentSlipsJson")));

		MapSqlParameterSource p = new MapSqlParameterSource("vehicle", vehicle).addValue("weighbridge", weighbridgeId)
				.addValue("location", locationId).addValue("date", Timestamp.valueOf(when)).addValue("gross", gross)
				.addValue("tare", tare).addValue("net", net).addValue("slip", blankToNull(input.get("weighmentSlipNo"), 100))
				.addValue("remarks", blankToNull(input.get("remarks"), 500)).addValue("user", userId);
		if (id == null) {
			GeneratedKeyHolder key = new GeneratedKeyHolder();
			jdbc.update("INSERT INTO trading_inward_vehicle (vehicle_no, weighbridge_id, location_id, entry_date, gross_kg, tare_kg, "
					+ "net_kg, weighment_slip_no, remarks, is_deleted, created_by, created_on) VALUES (:vehicle, :weighbridge, :location, "
					+ ":date, :gross, :tare, :net, :slip, :remarks, b'0', :user, NOW())", p, key, new String[] { "vehicle_entry_id" });
			id = key.getKey().intValue();
		} else {
			int updated = jdbc.update("UPDATE trading_inward_vehicle SET vehicle_no = :vehicle, weighbridge_id = :weighbridge, "
					+ "location_id = :location, entry_date = :date, gross_kg = :gross, tare_kg = :tare, net_kg = :net, "
					+ "weighment_slip_no = :slip, remarks = :remarks, updated_by = :user, updated_on = NOW() "
					+ "WHERE vehicle_entry_id = :id AND is_deleted = b'0'", p.addValue("id", id));
			if (updated == 0) throw new IllegalArgumentException("This vehicle entry no longer exists.");
		}

		// Keep the received invoices; replace the rest with the list sent.
		Map<String, Integer> received = new HashMap<>();
		jdbc.query("SELECT invoice_no, inward_id FROM trading_inward_vehicle_invoice WHERE vehicle_entry_id = :id AND inward_id IS NOT NULL",
				new MapSqlParameterSource("id", id), rs -> {
					received.put(rs.getString("invoice_no").toUpperCase(), rs.getInt("inward_id"));
				});
		Set<String> sent = new LinkedHashSet<>();
		for (String invoice : invoices) sent.add(invoice.toUpperCase());
		for (String done : received.keySet()) {
			if (!sent.contains(done)) throw new IllegalArgumentException("Invoice " + done + " is already received as an inward and cannot be removed.");
		}
		jdbc.update("DELETE FROM trading_inward_vehicle_invoice WHERE vehicle_entry_id = :id AND inward_id IS NULL",
				new MapSqlParameterSource("id", id));
		int order = 0;
		for (String invoice : invoices) {
			order++;
			MapSqlParameterSource line = new MapSqlParameterSource("id", id).addValue("no", invoice).addValue("order", order);
			if (received.containsKey(invoice.toUpperCase())) {
				jdbc.update("UPDATE trading_inward_vehicle_invoice SET sort_order = :order WHERE vehicle_entry_id = :id AND UPPER(invoice_no) = UPPER(:no)", line);
			} else {
				jdbc.update("INSERT INTO trading_inward_vehicle_invoice (vehicle_entry_id, invoice_no, sort_order) VALUES (:id, :no, :order)", line);
			}
		}
		if (slips != null) attachments.replaceVehicleSlips(id, slips, userId);
		return id;
	}

	/** Links a saved inward to one invoice of the entry (adds the invoice when it is not on the list yet). */
	@Transactional
	public void link(int vehicleEntryId, String invoiceNo, int inwardId) {
		String invoice = text(invoiceNo);
		if (invoice.isEmpty()) throw new IllegalArgumentException("Invoice number is required.");
		if (load(vehicleEntryId) == null) throw new IllegalArgumentException("This vehicle entry no longer exists.");
		MapSqlParameterSource p = new MapSqlParameterSource("id", vehicleEntryId).addValue("no", invoice).addValue("inward", inwardId);
		Integer other = jdbc.query("SELECT inward_id FROM trading_inward_vehicle_invoice WHERE vehicle_entry_id = :id "
				+ "AND UPPER(invoice_no) = UPPER(:no)", p, rs -> rs.next() ? (Integer) rs.getObject(1) : null);
		if (other != null && other != inwardId) throw new IllegalArgumentException("Invoice " + invoice + " is already received as another inward.");
		int updated = jdbc.update("UPDATE trading_inward_vehicle_invoice SET inward_id = :inward WHERE vehicle_entry_id = :id "
				+ "AND UPPER(invoice_no) = UPPER(:no)", p);
		if (updated == 0) {
			jdbc.update("INSERT INTO trading_inward_vehicle_invoice (vehicle_entry_id, invoice_no, sort_order, inward_id) SELECT :id, :no, "
					+ "COALESCE(MAX(sort_order), 0) + 1, :inward FROM trading_inward_vehicle_invoice WHERE vehicle_entry_id = :id", p);
		}
	}

	/** One entry with its invoices, each invoice's inward and the weighment reconciliation; null when missing. */
	public Map<String, Object> load(int id) {
		List<Map<String, Object>> rows = jdbc.queryForList(ENTRY + " WHERE v.vehicle_entry_id = :id AND v.is_deleted = b'0'",
				new MapSqlParameterSource("id", id));
		if (rows.isEmpty()) return null;
		Map<String, Object> entry = entry(rows.get(0));
		List<Map<String, Object>> invoices = new ArrayList<>();
		BigDecimal received = BigDecimal.ZERO;
		BigDecimal invoiced = BigDecimal.ZERO;
		int done = 0;
		for (Map<String, Object> row : jdbc.queryForList("SELECT vi.invoice_no, vi.inward_id, h.inward_no, h.status, vm.vendor_name, "
				+ "(SELECT SUM(COALESCE(i.net_weight, 0)) FROM trading_inward_items i WHERE i.inwardid = h.inward_id AND COALESCE(i.is_deleted, 0) = 0) received_kg, "
				+ "(SELECT SUM(COALESCE(i.invoice_weight, i.net_weight, 0)) FROM trading_inward_items i WHERE i.inwardid = h.inward_id AND COALESCE(i.is_deleted, 0) = 0) invoice_kg "
				+ "FROM trading_inward_vehicle_invoice vi LEFT JOIN trading_inward h ON h.inward_id = vi.inward_id AND COALESCE(h.is_deleted, 0) = 0 "
				+ "LEFT JOIN trading_vendor_master vm ON vm.vendor_id = h.vendor_id WHERE vi.vehicle_entry_id = :id ORDER BY vi.sort_order, vi.vehicle_invoice_id",
				new MapSqlParameterSource("id", id))) {
			Map<String, Object> invoice = new LinkedHashMap<>();
			Object inwardNo = row.get("inward_no");
			invoice.put("invoiceNo", row.get("invoice_no"));
			invoice.put("inwardId", inwardNo == null ? null : row.get("inward_id"));
			invoice.put("inwardNo", inwardNo);
			invoice.put("inwardStatus", row.get("status"));
			invoice.put("vendorName", row.get("vendor_name"));
			BigDecimal kg = decimal(row.get("received_kg"));
			invoice.put("receivedKg", inwardNo == null ? null : kg);
			invoice.put("invoiceKg", inwardNo == null ? null : decimal(row.get("invoice_kg")));
			if (inwardNo != null) {
				done++;
				received = received.add(kg);
				invoiced = invoiced.add(decimal(row.get("invoice_kg")));
			}
			invoices.add(invoice);
		}
		entry.put("invoices", invoices);
		entry.put("weighmentSlips", attachments.loadVehicleSlips(id));
		entry.put("receivedInvoices", done);
		entry.put("receivedKg", received.setScale(3, RoundingMode.HALF_UP));
		entry.put("invoiceKg", invoiced.setScale(3, RoundingMode.HALF_UP));
		// Weighbridge net weight against what the invoices' inwards recorded as received.
		entry.put("differenceKg", decimal(entry.get("netKg")).subtract(received).setScale(3, RoundingMode.HALF_UP));
		return entry;
	}

	/** Entries, newest first, with how many of their invoices are received. */
	public Map<String, Object> list(String search, int pageNo, int pageSize) {
		int size = Math.max(1, Math.min(pageSize, 100));
		int page = Math.max(1, pageNo);
		String text = search == null ? "" : search.trim();
		MapSqlParameterSource p = new MapSqlParameterSource("search", "%" + text + "%").addValue("text", text)
				.addValue("limit", size).addValue("offset", (page - 1) * size);
		String where = " WHERE v.is_deleted = b'0' AND (:text = '' OR v.vehicle_no LIKE :search OR EXISTS (SELECT 1 FROM "
				+ "trading_inward_vehicle_invoice s WHERE s.vehicle_entry_id = v.vehicle_entry_id AND s.invoice_no LIKE :search))";
		Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM trading_inward_vehicle v" + where, p, Integer.class);
		List<Map<String, Object>> content = new ArrayList<>();
		for (Map<String, Object> row : jdbc.queryForList(ENTRY + where + " ORDER BY v.entry_date DESC, v.vehicle_entry_id DESC LIMIT :limit OFFSET :offset", p)) {
			Map<String, Object> entry = entry(row);
			entry.put("invoiceCount", row.get("invoice_count"));
			entry.put("receivedInvoices", row.get("received_count"));
			entry.put("invoiceNos", row.get("invoice_nos"));
			content.add(entry);
		}
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("content", content);
		body.put("totalItems", total == null ? 0 : total);
		body.put("currentPage", page);
		body.put("totalPages", total == null ? 0 : (total + size - 1) / size);
		return body;
	}

	@Transactional
	public void delete(int id, Integer userId) {
		Integer received = jdbc.queryForObject("SELECT COUNT(*) FROM trading_inward_vehicle_invoice WHERE vehicle_entry_id = :id AND inward_id IS NOT NULL",
				new MapSqlParameterSource("id", id), Integer.class);
		if (received != null && received > 0) throw new IllegalArgumentException("This vehicle has received invoices; delete their inwards first.");
		jdbc.update("UPDATE trading_inward_vehicle SET is_deleted = b'1', updated_by = :user, updated_on = NOW() WHERE vehicle_entry_id = :id",
				new MapSqlParameterSource("id", id).addValue("user", userId));
	}

	private static final String ENTRY = "SELECT v.*, w.weighbridge_name, l.location_name, "
			+ "(SELECT COUNT(*) FROM trading_inward_vehicle_invoice c WHERE c.vehicle_entry_id = v.vehicle_entry_id) invoice_count, "
			+ "(SELECT COUNT(*) FROM trading_inward_vehicle_invoice c JOIN trading_inward h ON h.inward_id = c.inward_id "
			+ "AND COALESCE(h.is_deleted, 0) = 0 WHERE c.vehicle_entry_id = v.vehicle_entry_id) received_count, "
			+ "(SELECT GROUP_CONCAT(c.invoice_no ORDER BY c.sort_order SEPARATOR ', ') FROM trading_inward_vehicle_invoice c "
			+ "WHERE c.vehicle_entry_id = v.vehicle_entry_id) invoice_nos "
			+ "FROM trading_inward_vehicle v LEFT JOIN trading_weighbridge w ON w.weighbridge_id = v.weighbridge_id "
			+ "LEFT JOIN trading_location_master l ON l.location_id = v.location_id";

	private static Map<String, Object> entry(Map<String, Object> row) {
		Map<String, Object> entry = new LinkedHashMap<>();
		entry.put("vehicleEntryId", row.get("vehicle_entry_id"));
		entry.put("vehicleNo", row.get("vehicle_no"));
		entry.put("weighbridgeId", row.get("weighbridge_id"));
		entry.put("weighbridgeName", row.get("weighbridge_name"));
		entry.put("locationId", row.get("location_id"));
		entry.put("locationName", row.get("location_name"));
		Object date = row.get("entry_date");
		entry.put("entryDate", date instanceof Timestamp ? ((Timestamp) date).toLocalDateTime().toString() : date == null ? null : date.toString());
		entry.put("grossKg", row.get("gross_kg"));
		entry.put("tareKg", row.get("tare_kg"));
		entry.put("netKg", row.get("net_kg"));
		entry.put("weighmentSlipNo", row.get("weighment_slip_no"));
		entry.put("remarks", row.get("remarks"));
		return entry;
	}

	private static List<String> invoices(Object value) {
		List<String> list = new ArrayList<>();
		Set<String> seen = new LinkedHashSet<>();
		if (value instanceof List) {
			for (Object item : (List<?>) value) {
				String invoice = text(item);
				if (invoice.isEmpty()) continue;
				if (invoice.length() > 100) throw new IllegalArgumentException("Invoice number " + invoice.substring(0, 20) + "… is too long.");
				if (!seen.add(invoice.toUpperCase())) throw new IllegalArgumentException("Invoice " + invoice + " is entered twice.");
				list.add(invoice);
			}
		}
		return list;
	}

	private static BigDecimal kg(Object value, String label) {
		BigDecimal kg;
		try {
			kg = new BigDecimal(text(value));
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("Enter the " + label.toLowerCase() + " in kg.");
		}
		if (kg.signum() <= 0 || kg.compareTo(MAX_KG) > 0) throw new IllegalArgumentException(label + " must be between 1 and 2,00,000 kg.");
		return kg.setScale(3, RoundingMode.HALF_UP);
	}

	private static LocalDateTime dateTime(Object value) {
		String text = text(value);
		if (text.isEmpty()) return LocalDateTime.now().withNano(0);
		try {
			if (text.length() <= 10) return LocalDate.parse(text).atStartOfDay();
			return LocalDateTime.parse(text.length() > 19 ? text.substring(0, 19) : text);
		} catch (Exception e) {
			throw new IllegalArgumentException("Entry date is not valid.");
		}
	}

	private static Integer integer(Object value) {
		if (value instanceof Number) return ((Number) value).intValue();
		String text = text(value);
		if (text.isEmpty()) return null;
		try {
			return Integer.valueOf(text);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static BigDecimal decimal(Object value) {
		if (value instanceof BigDecimal) return (BigDecimal) value;
		if (value instanceof Number) return BigDecimal.valueOf(((Number) value).doubleValue());
		return BigDecimal.ZERO;
	}

	private static String text(Object value) {
		return value == null ? "" : String.valueOf(value).trim();
	}

	private static String blankToNull(Object value, int max) {
		String text = text(value);
		if (text.isEmpty()) return null;
		return text.length() > max ? text.substring(0, max) : text;
	}
}
