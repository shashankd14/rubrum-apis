package com.steel.product.trading.repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import lombok.extern.log4j.Log4j2;

/**
 * Files uploaded in the seller module (trading_seller_attachment). A file belongs to one record, named by
 * module, sub module and that record's id. Files are maps with key, name, size and type; removed ones stay as deleted rows.
 */
@Repository
@Log4j2
public class SellerAttachmentRepository {

	public static final String NOT_SET_UP = "Attachments are not set up on this database yet (run migration V23__inward_weighment_slips.sql).";

	private static final RowMapper<Map<String, Object>> FILE = (rs, row) -> {
		Map<String, Object> file = new LinkedHashMap<>();
		file.put("key", rs.getString("file_key"));
		file.put("name", rs.getString("file_name"));
		long size = rs.getLong("file_size");
		file.put("size", rs.wasNull() ? null : size);
		file.put("type", rs.getString("mime_type"));
		return file;
	};

	private final NamedParameterJdbcTemplate jdbc;

	public SellerAttachmentRepository(NamedParameterJdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** Makes the record's files exactly this list, in this order. */
	public void replace(String module, String subModule, long referenceId, List<Map<String, Object>> files, Integer userId) {
		List<Map<String, Object>> wanted = files == null ? new ArrayList<>() : files;
		MapSqlParameterSource p = record(module, subModule, referenceId).addValue("user", userId);
		try {
			Map<String, Long> saved = new HashMap<>();
			jdbc.query("SELECT attachment_id, file_key FROM trading_seller_attachment" + RECORD + " AND is_deleted = b'0'", p,
					rs -> { saved.put(rs.getString("file_key"), rs.getLong("attachment_id")); });
			for (int i = 0; i < wanted.size(); i++) {
				Map<String, Object> file = wanted.get(i);
				Long id = saved.remove(file.get("key"));
				p.addValue("order", i + 1);
				if (id != null) {
					jdbc.update("UPDATE trading_seller_attachment SET sort_order = :order WHERE attachment_id = :id", p.addValue("id", id));
					continue;
				}
				Object size = file.get("size");
				jdbc.update("INSERT INTO trading_seller_attachment (module, sub_module, reference_id, file_key, file_name, file_size, mime_type, "
						+ "sort_order, is_deleted, created_by, created_on) VALUES (:module, :subModule, :reference, :key, :name, :size, :type, :order, b'0', :user, NOW())",
						p.addValue("key", file.get("key")).addValue("name", file.get("name"))
								.addValue("size", size instanceof Number ? ((Number) size).longValue() : null).addValue("type", file.get("type")));
			}
			if (!saved.isEmpty()) {
				jdbc.update("UPDATE trading_seller_attachment SET is_deleted = b'1', updated_by = :user, updated_on = NOW() WHERE attachment_id IN (:ids)",
						p.addValue("ids", saved.values()));
			}
		} catch (BadSqlGrammarException e) {
			// Before the migration a record without files still saves.
			if (!wanted.isEmpty()) throw new IllegalArgumentException(NOT_SET_UP, e);
		}
	}

	/** Files of one record. */
	public List<Map<String, Object>> load(String module, String subModule, long referenceId) {
		try {
			return jdbc.query("SELECT * FROM trading_seller_attachment" + RECORD + " AND is_deleted = b'0' ORDER BY sort_order, attachment_id",
					record(module, subModule, referenceId), FILE);
		} catch (BadSqlGrammarException e) {
			log.warn(NOT_SET_UP);
			return new ArrayList<>();
		}
	}

	/** Files of many inwards and their items in one query: inwardId and itemchildId (null for the inward's own files) with each file. */
	public List<InwardFile> loadInwards(Collection<Integer> inwardIds) {
		if (inwardIds == null || inwardIds.isEmpty()) return new ArrayList<>();
		String columns = "a.attachment_id, a.sub_module, a.file_key, a.file_name, a.file_size, a.mime_type, a.sort_order ";
		try {
			return jdbc.query("SELECT a.reference_id AS inward_id, NULL AS itemchild_id, " + columns
					+ "FROM trading_seller_attachment a WHERE a.module = 'INWARD' AND a.sub_module <> 'ITEM_IMAGE' AND a.is_deleted = b'0' AND a.reference_id IN (:ids) "
					+ "UNION ALL SELECT c.inwardid, c.itemchild_id, " + columns
					+ "FROM trading_inward_items c JOIN trading_seller_attachment a ON a.reference_id = c.itemchild_id AND a.module = 'INWARD' "
					+ "AND a.sub_module = 'ITEM_IMAGE' AND a.is_deleted = b'0' WHERE c.inwardid IN (:ids) ORDER BY sort_order, attachment_id",
					new MapSqlParameterSource("ids", inwardIds), (rs, row) -> {
						int itemchildId = rs.getInt("itemchild_id");
						return new InwardFile(rs.wasNull() ? null : itemchildId, rs.getInt("inward_id"), rs.getString("sub_module"), FILE.mapRow(rs, row));
					});
		} catch (BadSqlGrammarException e) {
			log.warn(NOT_SET_UP);
			return new ArrayList<>();
		}
	}

	public static final class InwardFile {
		public final Integer itemchildId;
		public final Integer inwardId;
		public final String subModule;
		public final Map<String, Object> file;

		InwardFile(Integer itemchildId, Integer inwardId, String subModule, Map<String, Object> file) {
			this.itemchildId = itemchildId;
			this.inwardId = inwardId;
			this.subModule = subModule;
			this.file = file;
		}
	}

	private static final String RECORD = " WHERE module = :module AND sub_module = :subModule AND reference_id = :reference";

	private static MapSqlParameterSource record(String module, String subModule, long referenceId) {
		return new MapSqlParameterSource("module", module).addValue("subModule", subModule).addValue("reference", referenceId);
	}
}
