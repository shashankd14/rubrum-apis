package com.steel.product.trading.repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.steel.product.trading.dto.StockLot;
import com.steel.product.trading.request.DoAllocationLine;

/**
 * Lot-wise stock allocation for delivery orders (trading_do_allocation).
 * A lot is free to allocate for its register balance minus what open orders (DO / DC) already hold.
 */
@Repository
public class DoAllocationRepository {

	private final NamedParameterJdbcTemplate jdbc;

	public DoAllocationRepository(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/**
	 * Lots of the given materials, oldest first (FIFO). Opening-stock lots have no item id and are
	 * matched to the material by item code. locationId null = every godown; no items = every item
	 * (only with a godown).
	 */
	public List<StockLot> lots(Collection<Integer> itemIds, Integer locationId, Integer excludeEnquiryId) {
		List<StockLot> lots = new ArrayList<>();
		boolean allItems = itemIds == null || itemIds.isEmpty();
		if (allItems && locationId == null) return lots;
		MapSqlParameterSource params = new MapSqlParameterSource();
		StringBuilder where = new StringBuilder(" WHERE l.item_id IS NOT NULL");
		if (!allItems) {
			where.append(" AND l.item_id IN (:itemIds)");
			params.addValue("itemIds", itemIds);
		}
		if (locationId != null) {
			where.append(" AND l.location_id = :locationId");
			params.addValue("locationId", locationId);
		}
		String sql = "SELECT l.* FROM (SELECT s.id stock_id, "
				+ "COALESCE(s.item_id, (SELECT MIN(mm.item_id) FROM trading_material_master mm WHERE mm.item_code = s.code)) item_id, "
				+ "s.name, s.code, s.heat, s.location_id, s.location, s.entry_date, s.balance * 1000 balance_kg, "
				+ "s.incoming * 1000 incoming_kg, s.pieces FROM (" + StockRegisterRepository.REGISTER + ") s) l"
				+ where + " ORDER BY l.entry_date, l.stock_id";
		// Held quantities are read separately and matched in Java, so the lot ids never meet in a SQL join
		// (the generated INW-/OPEN- ids and the allocation table can differ in collation).
		Map<String, BigDecimal> held = heldByLot(excludeEnquiryId);
		jdbc.query(sql, params, rs -> {
			StockLot lot = new StockLot();
			lot.setStockId(rs.getString("stock_id"));
			lot.setItemId(integer(rs.getObject("item_id")));
			lot.setItemName(rs.getString("name"));
			lot.setItemCode(rs.getString("code"));
			lot.setHeatNo(rs.getString("heat"));
			lot.setLocationId(integer(rs.getObject("location_id")));
			lot.setLocationName(rs.getString("location"));
			java.sql.Date date = rs.getDate("entry_date");
			lot.setReceivedDate(date == null ? "" : date.toLocalDate().toString());
			BigDecimal balance = scale(rs.getBigDecimal("balance_kg"));
			BigDecimal taken = scale(held.get(lot.getStockId()));
			lot.setBalanceKg(balance);
			lot.setAllocatedKg(taken);
			lot.setAvailableKg(balance.subtract(taken).max(BigDecimal.ZERO));
			BigDecimal pieceCount = rs.getBigDecimal("pieces");
			int pieces = pieceCount == null ? 0 : pieceCount.intValue();
			lot.setPieces(pieces);
			BigDecimal incoming = rs.getBigDecimal("incoming_kg");
			if (pieces > 0 && incoming != null && incoming.signum() > 0) {
				lot.setKgPerPiece(incoming.divide(BigDecimal.valueOf(pieces), 4, RoundingMode.HALF_UP));
			}
			lots.add(lot);
		});
		return lots;
	}

	/** KG held per lot by live orders (DO / DC) other than the one being edited. */
	private Map<String, BigDecimal> heldByLot(Integer excludeEnquiryId) {
		Map<String, BigDecimal> held = new HashMap<>();
		jdbc.query("SELECT a.stock_id, SUM(a.qty_kg) held FROM trading_do_allocation a "
				+ "JOIN trading_eqp q ON q.enquiry_id = a.enquiry_id "
				+ "WHERE COALESCE(a.is_deleted, 0) = 0 AND COALESCE(q.is_deleted, 0) = 0 "
				+ "AND q.current_status IN ('DO', 'DC') AND a.enquiry_id <> :exclude GROUP BY a.stock_id",
				new MapSqlParameterSource("exclude", excludeEnquiryId == null ? -1 : excludeEnquiryId),
				rs -> {
					held.put(rs.getString("stock_id"), rs.getBigDecimal("held"));
				});
		return held;
	}

	private static Integer integer(Object value) {
		return value instanceof Number ? ((Number) value).intValue() : null;
	}

	/**
	 * KG per material held on orders still at DO stage (not yet on a challan), other than :exclude.
	 * Challans are already deducted from item-level availability, so only DO-stage holds are added here.
	 */
	public Map<Integer, BigDecimal> heldOnOpenOrders(Collection<Integer> itemIds, Integer excludeEnquiryId) {
		Map<Integer, BigDecimal> held = new HashMap<>();
		if (itemIds == null || itemIds.isEmpty()) return held;
		jdbc.query("SELECT a.item_id, SUM(a.qty_kg) held FROM trading_do_allocation a "
				+ "JOIN trading_eqp q ON q.enquiry_id = a.enquiry_id "
				+ "WHERE COALESCE(a.is_deleted, 0) = 0 AND COALESCE(q.is_deleted, 0) = 0 AND q.current_status = 'DO' "
				+ "AND a.enquiry_id <> :exclude AND a.item_id IN (:itemIds) GROUP BY a.item_id",
				new MapSqlParameterSource("itemIds", itemIds).addValue("exclude", excludeEnquiryId == null ? -1 : excludeEnquiryId),
				rs -> {
					held.put(rs.getInt("item_id"), scale(rs.getBigDecimal("held")));
				});
		return held;
	}

	public List<DoAllocationLine> forEnquiry(Integer enquiryId) {
		return jdbc.query("SELECT enquiry_child_id, item_id, stock_id, location_id, qty_kg, pieces FROM trading_do_allocation "
				+ "WHERE enquiry_id = :id AND COALESCE(is_deleted, 0) = 0 ORDER BY allocation_id",
				new MapSqlParameterSource("id", enquiryId), (rs, i) -> {
					DoAllocationLine line = new DoAllocationLine();
					line.setEnquiryChildId(integer(rs.getObject("enquiry_child_id")));
					line.setItemId(integer(rs.getObject("item_id")));
					line.setStockId(rs.getString("stock_id"));
					line.setLocationId(integer(rs.getObject("location_id")));
					line.setQtyKg(scale(rs.getBigDecimal("qty_kg")));
					line.setPieces(integer(rs.getObject("pieces")));
					return line;
				});
	}

	/** Replaces the order's allocation rows with the given lines. */
	public void replace(Integer enquiryId, List<DoAllocationLine> lines, Integer userId) {
		jdbc.update("UPDATE trading_do_allocation SET is_deleted = 1 WHERE enquiry_id = :id AND COALESCE(is_deleted, 0) = 0",
				new MapSqlParameterSource("id", enquiryId));
		for (DoAllocationLine line : lines) {
			jdbc.update("INSERT INTO trading_do_allocation (enquiry_id, enquiry_child_id, item_id, stock_id, location_id, "
					+ "qty_kg, pieces, is_deleted, created_by, created_on) VALUES (:enquiryId, :childId, :itemId, :stockId, "
					+ ":locationId, :qtyKg, :pieces, 0, :userId, NOW())",
					new MapSqlParameterSource("enquiryId", enquiryId).addValue("childId", line.getEnquiryChildId())
							.addValue("itemId", line.getItemId()).addValue("stockId", line.getStockId())
							.addValue("locationId", line.getLocationId()).addValue("qtyKg", line.getQtyKg())
							.addValue("pieces", line.getPieces()).addValue("userId", userId));
		}
	}

	/** Frees the lots held by these orders (their DO was deleted). */
	public void release(Collection<Integer> enquiryIds) {
		if (enquiryIds == null || enquiryIds.isEmpty()) return;
		jdbc.update("UPDATE trading_do_allocation SET is_deleted = 1 WHERE enquiry_id IN (:ids) AND COALESCE(is_deleted, 0) = 0",
				new MapSqlParameterSource("ids", enquiryIds));
	}

	public void setParent(Integer enquiryId, Integer parentEnquiryId) {
		jdbc.update("UPDATE trading_eqp SET parent_enquiry_id = :parent WHERE enquiry_id = :id",
				new MapSqlParameterSource("id", enquiryId).addValue("parent", parentEnquiryId));
	}

	/** Proforma an order was split from, or null. */
	public Integer parentOf(Integer enquiryId) {
		List<Integer> parent = jdbc.query("SELECT parent_enquiry_id FROM trading_eqp WHERE enquiry_id = :id",
				new MapSqlParameterSource("id", enquiryId), (rs, i) -> integer(rs.getObject(1)));
		return parent.isEmpty() ? null : parent.get(0);
	}

	/** State of a godown, upper-cased; null when unknown. */
	public String locationState(Integer locationId) {
		if (locationId == null) return null;
		List<String> state = jdbc.query("SELECT state FROM trading_location_master WHERE location_id = :id",
				new MapSqlParameterSource("id", locationId), (rs, i) -> rs.getString(1));
		return state.isEmpty() ? null : normalize(state.get(0));
	}

	/** State of a customer, upper-cased; null when unknown. */
	public String customerState(Integer customerId) {
		if (customerId == null) return null;
		List<String> state = jdbc.query("SELECT state FROM trading_customer_master WHERE customer_id = :id",
				new MapSqlParameterSource("id", customerId), (rs, i) -> rs.getString(1));
		return state.isEmpty() ? null : normalize(state.get(0));
	}

	public boolean customerExists(Integer customerId) {
		if (customerId == null) return false;
		Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM trading_customer_master WHERE customer_id = :id AND COALESCE(is_deleted, 0) = 0",
				new MapSqlParameterSource("id", customerId), Integer.class);
		return count != null && count > 0;
	}

	/** Item name, specs line and manufacturer of a material, for an order line raised from stock. */
	public Map<String, String> material(Integer itemId) {
		Map<String, String> material = new HashMap<>();
		jdbc.query("SELECT item_name, manufacturer_name, item_grade FROM trading_material_master WHERE item_id = :id",
				new MapSqlParameterSource("id", itemId), rs -> {
					material.put("name", rs.getString("item_name"));
					material.put("make", rs.getString("manufacturer_name"));
					material.put("grade", rs.getString("item_grade"));
				});
		return material;
	}

	private static String normalize(String value) {
		return value == null || value.trim().isEmpty() ? null : value.trim().toUpperCase();
	}

	static BigDecimal scale(BigDecimal value) {
		return (value == null ? BigDecimal.ZERO : value).setScale(3, RoundingMode.HALF_UP);
	}

}
