package com.steel.product.trading.repository;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import com.steel.product.trading.request.InwardWeighment;

/** Weighbridge weighment of an inward (trading_inward_weighment), at most one row per inward. */
@Repository
public class InwardWeighmentRepository {

	public static final String NOT_SET_UP = "Weighment details are not set up on this database yet (run migration V23__inward_weighment_slips.sql).";
	private static final BigDecimal MAX_KG = new BigDecimal("200000");

	private final NamedParameterJdbcTemplate jdbc;

	public InwardWeighmentRepository(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Checks what a client sent and returns it cleaned, with the net weight worked out here. */
	public static InwardWeighment normalize(InwardWeighment sent) {
		InwardWeighment result = new InwardWeighment();
		result.setWeighbridgeId(sent.getWeighbridgeId());
		if ((sent.getGrossKg() == null) != (sent.getTareKg() == null)) {
			throw new IllegalArgumentException("Enter both the gross and the tare weight, or leave both empty.");
		}
		if (sent.getGrossKg() != null) {
			result.setGrossKg(kg(sent.getGrossKg(), "Gross weight"));
			result.setTareKg(kg(sent.getTareKg(), "Tare weight"));
			if (result.getTareKg().compareTo(result.getGrossKg()) >= 0) {
				throw new IllegalArgumentException("Tare weight must be less than the gross weight.");
			}
			result.setNetKg(result.getGrossKg().subtract(result.getTareKg()));
		}
		String slip = sent.getSlipNo() == null ? "" : sent.getSlipNo().trim();
		if (slip.length() > 100) throw new IllegalArgumentException("Weighment slip number must be at most 100 characters.");
		result.setSlipNo(slip.isEmpty() ? null : slip);
		return result;
	}

	/** Replaces the inward's weighment; an empty one removes it. */
	public void replace(int inwardId, InwardWeighment weighment) {
		boolean empty = weighment.getWeighbridgeId() == null && weighment.getGrossKg() == null && weighment.getSlipNo() == null;
		MapSqlParameterSource p = new MapSqlParameterSource("id", inwardId).addValue("weighbridge", weighment.getWeighbridgeId())
				.addValue("gross", weighment.getGrossKg()).addValue("tare", weighment.getTareKg())
				.addValue("net", weighment.getNetKg()).addValue("slip", weighment.getSlipNo());
		try {
			jdbc.update("DELETE FROM trading_inward_weighment WHERE inward_id = :id", p);
			if (empty) return;
			jdbc.update("INSERT INTO trading_inward_weighment (inward_id, weighbridge_id, gross_kg, tare_kg, net_kg, slip_no) "
					+ "VALUES (:id, :weighbridge, :gross, :tare, :net, :slip)", p);
		} catch (BadSqlGrammarException e) {
			// Before the migration an inward without weighment details still saves.
			if (!empty) throw new IllegalArgumentException(NOT_SET_UP, e);
		}
	}

	/** Weighments of many inwards in one query, keyed by inward id. */
	public Map<Integer, InwardWeighment> load(Collection<Integer> inwardIds) {
		Map<Integer, InwardWeighment> result = new HashMap<>();
		if (inwardIds == null || inwardIds.isEmpty()) return result;
		try {
			jdbc.query("SELECT m.*, w.weighbridge_name FROM trading_inward_weighment m "
					+ "LEFT JOIN trading_weighbridge w ON w.weighbridge_id = m.weighbridge_id WHERE m.inward_id IN (:ids)",
					new MapSqlParameterSource("ids", inwardIds), rs -> {
						InwardWeighment row = new InwardWeighment();
						int weighbridgeId = rs.getInt("weighbridge_id");
						row.setWeighbridgeId(rs.wasNull() ? null : weighbridgeId);
						row.setWeighbridgeName(rs.getString("weighbridge_name"));
						row.setGrossKg(rs.getBigDecimal("gross_kg"));
						row.setTareKg(rs.getBigDecimal("tare_kg"));
						row.setNetKg(rs.getBigDecimal("net_kg"));
						row.setSlipNo(rs.getString("slip_no"));
						result.put(rs.getInt("inward_id"), row);
					});
		} catch (BadSqlGrammarException e) {
			return new HashMap<>(); // Table not created yet: the inward list still works.
		}
		return result;
	}

	private static BigDecimal kg(BigDecimal value, String label) {
		if (value.signum() <= 0 || value.compareTo(MAX_KG) > 0) {
			throw new IllegalArgumentException(label + " must be more than 0 and at most 2,00,000 kg.");
		}
		return value.setScale(3, RoundingMode.HALF_UP);
	}
}
