package com.steel.product.trading.repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Stock Register by batch (lot) for a period: opening, inward, outward and closing KG, and the batch's
 * cost per KG without GST. A batch is one inward line (INW-) or one opening-stock entry (OPEN-).
 * Inward = received in the period plus stock added by corrections; outward = stock deducted by corrections
 * plus quantities dispatched on delivery challans (DO allocations of orders at DC stage).
 */
@Repository
public class StockLedgerRepository {

	// Cost of an inward line: item value + its share of the inward charges − freight / accepted debit note
	// reductions. GST is input tax credit, so it is not part of the cost (same as the weighted average cost).
	private static final String BATCHES = "SELECT b.*, m.item_name, COALESCE(NULLIF(m.display_name, ''), m.item_name) display_name, "
			+ "m.item_code material_code, m.brand_name, m.manufacturer_name, m.category_id, c.category_name, m.subcategory_id, "
			+ "s.subcategory_name, l.location_name FROM ("
			+ "SELECT CONCAT('INW-', i.itemchild_id) stock_id, i.item_id, h.inward_no, "
			+ "COALESCE(NULLIF(i.heat_no, ''), NULLIF(h.vendor_batch_no, '')) heat, "
			+ "DATE(COALESCE(h.received_date, h.document_date, h.created_on)) entry_date, h.location_id, "
			+ "COALESCE(i.net_weight, 0) kg, COALESCE(i.actual_noof_pieces, 0) pieces, "
			+ "CASE WHEN COALESCE(i.net_weight, 0) > 0 THEN (COALESCE(i.volume, 0) * (1 + COALESCE((COALESCE(h.freight_charges, 0) "
			+ "+ COALESCE(h.insurance_amount, 0) + COALESCE(h.loading_charges, 0) + COALESCE(h.weightmen_charges, 0) "
			+ "+ COALESCE(h.other_charges, 0)) / NULLIF(h.total_volume, 0), 0)) - COALESCE(i.cost_reduction, 0)) / i.net_weight "
			+ "ELSE 0 END cost_per_kg, NULL opening_name, NULL opening_code, NULL opening_category, NULL opening_maker "
			+ "FROM trading_inward_items i JOIN trading_inward h ON h.inward_id = i.inwardid "
			+ "WHERE COALESCE(i.is_deleted, 0) = 0 AND COALESCE(h.is_deleted, 0) = 0 AND UPPER(h.status) = 'COMPLETED' "
			+ "UNION ALL SELECT CONCAT('OPEN-', o.stock_id), (SELECT mm.item_id FROM trading_material_master mm "
			// Each brand of an item is its own material with the same code: prefer the one whose make matches.
			+ "WHERE mm.item_code = o.material_code AND COALESCE(mm.is_deleted, 0) = 0 ORDER BY CASE WHEN "
			+ "UPPER(TRIM(o.manufacturer)) IN (UPPER(TRIM(COALESCE(mm.brand_name, ''))), UPPER(TRIM(COALESCE(mm.manufacturer_name, '')))) "
			+ "THEN 0 ELSE 1 END, mm.item_id LIMIT 1), NULL, o.heat_no, DATE(o.created_on), o.location_id, "
			+ "COALESCE(o.weight, 0) * 1000, COALESCE(o.pieces, 0), COALESCE(o.rate, 0) / 1000, o.material_name, o.material_code, "
			+ "o.category, o.manufacturer FROM trading_opening_stock o) b "
			+ "LEFT JOIN trading_material_master m ON m.item_id = b.item_id "
			+ "LEFT JOIN trading_category_master c ON c.category_id = m.category_id "
			+ "LEFT JOIN trading_subcategory_master s ON s.subcategory_id = m.subcategory_id "
			+ "LEFT JOIN trading_location_master l ON l.location_id = b.location_id";

	private final NamedParameterJdbcTemplate jdbc;

	public StockLedgerRepository(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** One stock movement of a batch: + adds, − takes away. */
	private static final class Movement {
		final LocalDate date;
		final BigDecimal kg;

		Movement(LocalDate date, BigDecimal kg) {
			this.date = date;
			this.kg = kg;
		}
	}

	/**
	 * Batches with stock in the period (or any movement in it), oldest first.
	 * @param from first day of the period, or null for "from the beginning"
	 * @param to last day of the period (today when null)
	 * @param locationId one godown, or null for all
	 */
	public List<Map<String, Object>> batches(LocalDate from, LocalDate to, Integer locationId) {
		LocalDate end = to == null ? LocalDate.now() : to;
		if (from != null && from.isAfter(end)) throw new IllegalArgumentException("From date must be on or before the To date.");
		MapSqlParameterSource params = new MapSqlParameterSource("end", java.sql.Date.valueOf(end));
		String where = " WHERE x.entry_date <= :end";
		if (locationId != null) {
			where += " AND x.location_id = :locationId";
			params.addValue("locationId", locationId);
		}
		// Movements are read on their own and matched by batch id in Java: the generated INW-/OPEN- ids and the
		// correction / allocation tables can differ in collation.
		Map<String, List<Movement>> added = new HashMap<>();
		Map<String, List<Movement>> taken = new HashMap<>();
		jdbc.query("SELECT stock_id, correction_date, COALESCE(add_kg, 0) add_kg, COALESCE(deduct_kg, 0) deduct_kg "
				+ "FROM trading_stock_correction WHERE correction_date <= :end", params, rs -> {
					LocalDate date = rs.getDate("correction_date").toLocalDate();
					BigDecimal add = rs.getBigDecimal("add_kg");
					BigDecimal deduct = rs.getBigDecimal("deduct_kg");
					if (add.signum() > 0) added.computeIfAbsent(rs.getString("stock_id"), k -> new ArrayList<>()).add(new Movement(date, add));
					if (deduct.signum() > 0) taken.computeIfAbsent(rs.getString("stock_id"), k -> new ArrayList<>()).add(new Movement(date, deduct));
				});
		jdbc.query("SELECT a.stock_id, a.qty_kg, DATE(COALESCE(d.dc_date, q.updated_on)) dispatch_date FROM trading_do_allocation a "
				+ "JOIN trading_eqp q ON q.enquiry_id = a.enquiry_id "
				+ "LEFT JOIN (SELECT enquiryid, MIN(COALESCE(delivery_date, created_on)) dc_date FROM trading_delivery_chalan "
				+ "WHERE COALESCE(is_deleted, 0) = 0 GROUP BY enquiryid) d ON d.enquiryid = a.enquiry_id "
				+ "WHERE COALESCE(a.is_deleted, 0) = 0 AND COALESCE(q.is_deleted, 0) = 0 AND q.current_status = 'DC'", params, rs -> {
					java.sql.Date date = rs.getDate("dispatch_date");
					BigDecimal kg = rs.getBigDecimal("qty_kg");
					if (date == null || kg == null || kg.signum() <= 0 || date.toLocalDate().isAfter(end)) return;
					taken.computeIfAbsent(rs.getString("stock_id"), k -> new ArrayList<>()).add(new Movement(date.toLocalDate(), kg));
				});

		List<Map<String, Object>> rows = new ArrayList<>();
		jdbc.query("SELECT * FROM (" + BATCHES + ") x" + where + " ORDER BY x.entry_date, x.stock_id", params, rs -> {
			String id = rs.getString("stock_id");
			LocalDate entry = rs.getDate("entry_date").toLocalDate();
			BigDecimal kg = nz(rs.getBigDecimal("kg"));
			boolean receivedBefore = from != null && entry.isBefore(from);
			BigDecimal opening = receivedBefore ? kg : BigDecimal.ZERO;
			BigDecimal inward = receivedBefore ? BigDecimal.ZERO : kg;
			BigDecimal outward = BigDecimal.ZERO;
			for (Movement move : added.getOrDefault(id, new ArrayList<>())) {
				if (from != null && move.date.isBefore(from)) opening = opening.add(move.kg);
				else inward = inward.add(move.kg);
			}
			for (Movement move : taken.getOrDefault(id, new ArrayList<>())) {
				if (from != null && move.date.isBefore(from)) opening = opening.subtract(move.kg);
				else outward = outward.add(move.kg);
			}
			BigDecimal closing = opening.add(inward).subtract(outward);
			if (opening.signum() == 0 && inward.signum() == 0 && outward.signum() == 0) return;
			BigDecimal cost = nz(rs.getBigDecimal("cost_per_kg")).max(BigDecimal.ZERO).setScale(4, RoundingMode.HALF_UP);
			int pieces = rs.getInt("pieces");
			Object rawItem = rs.getObject("item_id");
			Integer itemId = rawItem instanceof Number ? ((Number) rawItem).intValue() : null;
			String openingName = rs.getString("opening_name");
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("stockId", id);
			row.put("batchNo", rs.getString("inward_no") != null ? rs.getString("inward_no") : id);
			row.put("heat", rs.getString("heat"));
			row.put("itemId", itemId);
			row.put("itemName", rs.getString("display_name") != null ? rs.getString("display_name") : openingName);
			row.put("itemCode", rs.getString("material_code") != null ? rs.getString("material_code") : rs.getString("opening_code"));
			row.put("brand", firstText(rs.getString("brand_name"), rs.getString("manufacturer_name"), rs.getString("opening_maker")));
			row.put("manufacturer", firstText(rs.getString("manufacturer_name"), rs.getString("opening_maker")));
			row.put("categoryId", rs.getObject("category_id"));
			row.put("categoryName", firstText(rs.getString("category_name"), rs.getString("opening_category")));
			row.put("subcategoryId", rs.getObject("subcategory_id"));
			row.put("subcategoryName", rs.getString("subcategory_name"));
			row.put("locationId", rs.getObject("location_id"));
			row.put("locationName", rs.getString("location_name"));
			row.put("inwardDate", entry.toString());
			row.put("ageDays", ChronoUnit.DAYS.between(entry, end));
			row.put("receivedKg", kg.setScale(3, RoundingMode.HALF_UP));
			row.put("openingKg", opening.setScale(3, RoundingMode.HALF_UP));
			row.put("inwardKg", inward.setScale(3, RoundingMode.HALF_UP));
			row.put("outwardKg", outward.setScale(3, RoundingMode.HALF_UP));
			row.put("closingKg", closing.setScale(3, RoundingMode.HALF_UP));
			row.put("pieces", pieces);
			row.put("closingPieces", pieces > 0 && kg.signum() > 0
					? closing.multiply(BigDecimal.valueOf(pieces)).divide(kg, 0, RoundingMode.HALF_UP).max(BigDecimal.ZERO).intValue() : 0);
			row.put("costPerKg", cost);
			row.put("closingValue", closing.max(BigDecimal.ZERO).multiply(cost).setScale(2, RoundingMode.HALF_UP));
			rows.add(row);
		});
		return rows;
	}

	private static BigDecimal nz(BigDecimal value) {
		return value == null ? BigDecimal.ZERO : value;
	}

	private static String firstText(String... values) {
		for (String value : values) if (value != null && !value.trim().isEmpty()) return value.trim();
		return null;
	}
}
