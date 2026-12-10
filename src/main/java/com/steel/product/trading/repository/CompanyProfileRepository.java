package com.steel.product.trading.repository;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** The company's own details for document headers (one row, company_id = 1). */
@Repository
public class CompanyProfileRepository {

	/** Largest logo accepted, in bytes. */
	public static final int MAX_LOGO_BYTES = 300 * 1024;

	private static final Pattern DATA_URL = Pattern.compile("^data:(image/(?:png|jpeg));base64,(.+)$", Pattern.DOTALL);
	private static final Pattern GSTIN = Pattern.compile("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][0-9A-Z]Z[0-9A-Z]$");
	private static final Pattern PAN = Pattern.compile("^[A-Z]{5}[0-9]{4}[A-Z]$");
	private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");
	private static final Pattern PINCODE = Pattern.compile("^[0-9]{6}$");

	/** Text fields: request key, column, longest length. */
	private static final String[][] FIELDS = {
			{ "companyName", "company_name", "200" }, { "address1", "address1", "255" }, { "address2", "address2", "255" },
			{ "city", "city", "100" }, { "state", "state", "100" }, { "pincode", "pincode", "10" }, { "gstNo", "gst_no", "15" },
			{ "panNo", "pan_no", "10" }, { "cinNo", "cin_no", "21" }, { "phone", "phone", "50" }, { "email", "email", "150" },
			{ "website", "website", "150" }, { "dcNote", "dc_note", "1000" } };

	private final JdbcTemplate jdbc;

	public CompanyProfileRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** The saved details (text fields only), or null when none are saved yet. */
	public Map<String, Object> load() {
		List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM trading_company_profile WHERE company_id = 1");
		if (rows.isEmpty()) return null;
		Map<String, Object> row = rows.get(0);
		Map<String, Object> profile = new LinkedHashMap<>();
		for (String[] field : FIELDS) profile.put(field[0], row.get(field[1]));
		profile.put("hasLogo", row.get("logo") != null);
		return profile;
	}

	/** The saved details with the logo as a data URL, for the Masters screen. */
	public Map<String, Object> loadForScreen() {
		Map<String, Object> profile = load();
		if (profile == null) return null;
		Logo logo = logo();
		profile.put("logo", logo == null ? null : "data:" + logo.type + ";base64," + Base64.getEncoder().encodeToString(logo.bytes));
		return profile;
	}

	public static final class Logo {
		public final byte[] bytes;
		public final String type;

		Logo(byte[] bytes, String type) {
			this.bytes = bytes;
			this.type = type;
		}
	}

	/** The logo, or null when none is saved. */
	public Logo logo() {
		List<Logo> logos = jdbc.query("SELECT logo, logo_type FROM trading_company_profile WHERE company_id = 1 AND logo IS NOT NULL",
				(rs, i) -> new Logo(rs.getBytes("logo"), rs.getString("logo_type")));
		return logos.isEmpty() ? null : logos.get(0);
	}

	/**
	 * Checks and saves the details. logo: a PNG / JPEG data URL to replace it, "" to remove it,
	 * absent (null) to keep the saved one.
	 */
	@Transactional
	public Map<String, Object> save(Map<String, Object> input, Integer userId) {
		Map<String, String> values = new LinkedHashMap<>();
		for (String[] field : FIELDS) {
			Object raw = input.get(field[0]);
			String value = raw == null ? null : raw.toString().trim();
			if (value != null && value.isEmpty()) value = null;
			if (value != null && value.length() > Integer.parseInt(field[2]))
				throw new IllegalArgumentException(label(field[0]) + " can be at most " + field[2] + " characters.");
			values.put(field[1], value);
		}
		if (values.get("company_name") == null) throw new IllegalArgumentException("Enter the company name.");
		upper(values, "gst_no");
		upper(values, "pan_no");
		upper(values, "cin_no");
		check(values.get("gst_no"), GSTIN, "Enter a valid 15-character GSTIN.");
		check(values.get("pan_no"), PAN, "Enter a valid 10-character PAN.");
		check(values.get("email"), EMAIL, "Enter a valid email address.");
		check(values.get("pincode"), PINCODE, "Enter a 6-digit pincode.");
		String gst = values.get("gst_no");
		String pan = values.get("pan_no");
		if (gst != null && pan != null && !gst.substring(2, 12).equals(pan))
			throw new IllegalArgumentException("The PAN does not match the GSTIN (characters 3 to 12 of the GSTIN).");

		StringBuilder columns = new StringBuilder("company_id");
		StringBuilder marks = new StringBuilder("1");
		StringBuilder updates = new StringBuilder();
		java.util.List<Object> args = new java.util.ArrayList<>();
		for (Map.Entry<String, String> value : values.entrySet()) {
			columns.append(", ").append(value.getKey());
			marks.append(", ?");
			updates.append(value.getKey()).append(" = VALUES(").append(value.getKey()).append("), ");
			args.add(value.getValue());
		}
		columns.append(", updated_by, updated_on");
		marks.append(", ?, NOW()");
		updates.append("updated_by = VALUES(updated_by), updated_on = NOW()");
		args.add(userId);
		jdbc.update("INSERT INTO trading_company_profile (" + columns + ") VALUES (" + marks + ") ON DUPLICATE KEY UPDATE " + updates,
				args.toArray());

		Object logo = input.get("logo");
		if (logo != null) {
			String text = logo.toString().trim();
			if (text.isEmpty()) {
				jdbc.update("UPDATE trading_company_profile SET logo = NULL, logo_type = NULL WHERE company_id = 1");
			} else if (!text.startsWith("data:")) {
				// The screen sends back the logo it loaded; nothing to change.
			} else {
				Matcher matcher = DATA_URL.matcher(text);
				if (!matcher.matches()) throw new IllegalArgumentException("Upload the logo as a PNG or JPG image.");
				byte[] bytes;
				try {
					bytes = Base64.getDecoder().decode(matcher.group(2).trim());
				} catch (IllegalArgumentException e) {
					throw new IllegalArgumentException("The logo file could not be read. Upload it again.");
				}
				if (bytes.length > MAX_LOGO_BYTES) throw new IllegalArgumentException("Upload a logo of at most 300 KB.");
				jdbc.update("UPDATE trading_company_profile SET logo = ?, logo_type = ? WHERE company_id = 1", bytes, matcher.group(1));
			}
		}
		return loadForScreen();
	}

	private static void upper(Map<String, String> values, String column) {
		String value = values.get(column);
		if (value != null) values.put(column, value.toUpperCase(java.util.Locale.ROOT));
	}

	private static void check(String value, Pattern pattern, String message) {
		if (value != null && !pattern.matcher(value).matches()) throw new IllegalArgumentException(message);
	}

	private static String label(String key) {
		switch (key) {
		case "companyName": return "Company name";
		case "gstNo": return "GSTIN";
		case "panNo": return "PAN";
		case "cinNo": return "CIN";
		case "dcNote": return "Challan note";
		default: return Character.toUpperCase(key.charAt(0)) + key.substring(1);
		}
	}
}
