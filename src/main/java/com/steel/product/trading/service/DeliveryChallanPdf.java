package com.steel.product.trading.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.Rectangle;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import com.steel.product.trading.repository.CompanyProfileRepository;

/**
 * Delivery challan PDF: the company header from Masters > Company, the challan and transport details,
 * Bill To / Ship To, the loaded items and weights, and signature boxes. Rates and amounts are printed
 * only when the customer master allows rates on the DC.
 */
@Service
public class DeliveryChallanPdf {

	private static final BaseColor INK = new BaseColor(35, 45, 60);
	private static final BaseColor MUTED = new BaseColor(100, 110, 125);
	private static final BaseColor LINE = new BaseColor(220, 224, 230);
	private static final BaseColor SHADE = new BaseColor(247, 248, 250);

	private final NamedParameterJdbcTemplate jdbc;
	private final CompanyProfileRepository company;

	public DeliveryChallanPdf(NamedParameterJdbcTemplate jdbc, CompanyProfileRepository company) {
		this.jdbc = jdbc;
		this.company = company;
	}

	public static String number(Object dcId) {
		return "DC-" + dcId;
	}

	/** Number of the order's saved challan, or null when it has none. */
	public String challanNumber(Integer enquiryId) {
		List<Object> ids = jdbc.query("SELECT dc_id FROM trading_delivery_chalan WHERE enquiryid = :id AND COALESCE(is_deleted, 0) = 0 "
				+ "ORDER BY dc_id DESC LIMIT 1", new MapSqlParameterSource("id", enquiryId), (rs, i) -> rs.getObject(1));
		return ids.isEmpty() ? null : number(ids.get(0));
	}

	public byte[] pdf(Integer enquiryId) throws Exception {
		MapSqlParameterSource id = new MapSqlParameterSource("id", enquiryId);
		List<Map<String, Object>> orders = jdbc.queryForList("SELECT q.*, c.customer_name, c.customer_nickname, c.gst_number, "
				+ "c.include_ratesin_dc, c.address1 c_address1, c.address2 c_address2, c.city c_city, c.state c_state, c.pincode c_pincode "
				+ "FROM trading_eqp q LEFT JOIN trading_customer_master c ON c.customer_id = COALESCE(q.quote_customer_id, q.enq_customer_id) "
				+ "WHERE q.enquiry_id = :id AND COALESCE(q.is_deleted, 0) = 0", id);
		if (orders.isEmpty()) throw new IllegalStateException("Order not found.");
		Map<String, Object> order = orders.get(0);
		List<Map<String, Object>> challans = jdbc.queryForList("SELECT * FROM trading_delivery_chalan WHERE enquiryid = :id "
				+ "AND COALESCE(is_deleted, 0) = 0 ORDER BY dc_id DESC LIMIT 1", id);
		if (challans.isEmpty()) throw new IllegalStateException("Save the delivery challan before downloading its PDF.");
		Map<String, Object> dc = challans.get(0);
		List<Map<String, Object>> deliveryOrders = jdbc.queryForList("SELECT * FROM trading_delivery_order WHERE enquiryid = :id "
				+ "AND COALESCE(is_deleted, 0) = 0 ORDER BY do_id DESC LIMIT 1", id);
		Map<String, Object> deliveryOrder = deliveryOrders.isEmpty() ? new HashMap<>() : deliveryOrders.get(0);
		List<Map<String, Object>> items = new java.util.ArrayList<>();
		// The order's item rows of its current stage; older orders may keep them under the DO or proforma stage.
		for (Object stage : new Object[] { order.get("current_status"), "DC", "DO", "PROFORMA" }) {
			if (!items.isEmpty() || stage == null) break;
			items = items(enquiryId, stage);
		}
		if (items.isEmpty()) throw new IllegalStateException("This challan has no items.");
		Object fromId = has(dc.get("dispatch_from_id")) ? dc.get("dispatch_from_id") : items.get(0).get("location_id");
		List<Map<String, Object>> godowns = jdbc.queryForList("SELECT * FROM trading_location_master WHERE location_id = :id",
				new MapSqlParameterSource("id", fromId));
		Map<String, Object> godown = godowns.isEmpty() ? new HashMap<>() : godowns.get(0);
		List<Map<String, Object>> termsRows = jdbc.queryForList("SELECT * FROM trading_eqp_quote_terms WHERE enquiryid = :id "
				+ "AND COALESCE(is_deleted, 0) = 0 ORDER BY terms_id DESC LIMIT 1", id);
		Map<String, Object> terms = termsRows.isEmpty() ? new HashMap<>() : termsRows.get(0);
		String ratesFlag = text(order.get("include_ratesin_dc")).toUpperCase();
		boolean showRates = !(ratesFlag.equals("N") || ratesFlag.equals("NO") || ratesFlag.equals("FALSE") || ratesFlag.equals("0"));
		Map<String, Object> profile = company.load();

		ByteArrayOutputStream output = new ByteArrayOutputStream();
		Document document = new Document(PageSize.A4, 32, 32, 32, 36);
		PdfWriter.getInstance(document, output);
		String no = number(dc.get("dc_id"));
		document.addTitle("Delivery Challan " + no);
		document.open();

		document.add(header(profile, godown));

		PdfPTable title = new PdfPTable(new float[] { 1f, 1f });
		title.setWidthPercentage(100);
		title.setSpacingBefore(8);
		PdfPCell heading = new PdfPCell(new Phrase("DELIVERY CHALLAN", font(14, true, INK)));
		heading.setColspan(2);
		heading.setHorizontalAlignment(Element.ALIGN_CENTER);
		heading.setPadding(6);
		heading.setBorderColor(LINE);
		heading.setBackgroundColor(SHADE);
		title.addCell(heading);
		detail(title, "Challan No.", no, "Challan Date", date(first(dc.get("delivery_date"), dc.get("created_on"))));
		detail(title, "DO No.", textOrDash(deliveryOrder.get("do_no")), "DO Date", date(deliveryOrder.get("do_date")));
		detail(title, "Order Ref.", "PI" + String.format("%05d", enquiryId), "E-way Bill No.", textOrDash(dc.get("eway_bill_no")));
		detail(title, "Vehicle No.", textOrDash(first(dc.get("vehicle_no"), deliveryOrder.get("vehicle_no"))), "Driver No.",
				textOrDash(deliveryOrder.get("driver_number")));
		detail(title, "Transport Doc.", textOrDash(dc.get("transport_doc")), "Place of Supply",
				textOrDash(first(dc.get("place_of_supply"), dc.get("ship_to_state"), first(items.get(0).get("ship_to_state"), order.get("c_state")))));
		title.setSpacingAfter(8);
		document.add(title);

		PdfPTable parties = new PdfPTable(3);
		parties.setWidthPercentage(100);
		String customer = has(order.get("customer_name")) ? text(order.get("customer_name")) : text(order.get("customer_nickname"));
		String billAddress = join(order.get("c_address1"), order.get("c_address2"), order.get("c_city"), order.get("c_state"), order.get("c_pincode"));
		party(parties, "Dispatch From", text(godown.get("location_name")),
				join(godown.get("address1"), godown.get("address2"), godown.get("city"), godown.get("state"), godown.get("pincode")),
				has(godown.get("gst_no")) ? "GSTIN: " + godown.get("gst_no") : "");
		party(parties, "Bill To", customer, billAddress, has(order.get("gst_number")) ? "GSTIN: " + order.get("gst_number") : "");
		String shipAddress = has(dc.get("ship_to_address")) ? text(dc.get("ship_to_address"))
				: has(deliveryOrder.get("ship_to_address")) ? text(deliveryOrder.get("ship_to_address"))
				: has(items.get(0).get("ship_to_address")) ? text(items.get(0).get("ship_to_address")) : billAddress;
		party(parties, "Ship To", customer, shipAddress, "");
		parties.setSpacingAfter(8);
		document.add(parties);

		PdfPTable lines = showRates ? new PdfPTable(new float[] { 0.45f, 3.2f, 1f, 1.3f, 0.9f, 1.3f, 1.5f })
				: new PdfPTable(new float[] { 0.45f, 4f, 1.2f, 1.5f, 1f });
		lines.setWidthPercentage(100);
		String[] heads = showRates ? new String[] { "#", "Item", "HSN", "Qty", "Pieces", "Rate", "Amount" }
				: new String[] { "#", "Item", "HSN", "Qty", "Pieces" };
		for (String head : heads) cell(lines, head, true, !"Item".equals(head) && !"#".equals(head) && !"HSN".equals(head));
		int row = 1;
		BigDecimal totalKg = BigDecimal.ZERO;
		BigDecimal totalPieces = BigDecimal.ZERO;
		for (Map<String, Object> item : items) {
			cell(lines, String.valueOf(row++), false, false);
			StringBuilder name = new StringBuilder(text(item.get("item_name")));
			if (has(item.get("item_code"))) name.append(" (").append(item.get("item_code")).append(")");
			if (has(item.get("make"))) name.append("\nMake: ").append(item.get("make"));
			if (has(item.get("item_specs"))) name.append("\n").append(item.get("item_specs"));
			cell(lines, name.toString(), false, false);
			cell(lines, textOrDash(item.get("item_hsn_code")), false, false);
			boolean loaded = decimal(item.get("loaded_kg")).signum() > 0;
			BigDecimal qty = loaded ? decimal(item.get("loaded_kg")) : decimal(item.get("qty1"));
			String unit = loaded ? "KG" : text(item.get("unit1"));
			if ("KG".equalsIgnoreCase(unit)) totalKg = totalKg.add(qty);
			cell(lines, qty(qty) + " " + unit, false, true);
			Object pieces = loaded && has(item.get("loaded_pieces")) ? item.get("loaded_pieces") : item.get("qty2");
			if (has(pieces)) totalPieces = totalPieces.add(decimal(pieces));
			cell(lines, has(pieces) ? qty(pieces) : "-", false, true);
			if (showRates) {
				String rateUnit = has(item.get("chargeable_unit")) ? text(item.get("chargeable_unit")) : text(item.get("unit1"));
				cell(lines, money(item.get("rate")) + "/" + rateUnit, false, true);
				cell(lines, money(item.get("amount")), false, true);
			}
		}
		PdfPCell totalLabel = new PdfPCell(new Phrase("Total", font(9, true, INK)));
		totalLabel.setColspan(3);
		totalLabel.setPadding(5);
		totalLabel.setBorderColor(LINE);
		lines.addCell(totalLabel);
		cell(lines, totalKg.signum() > 0 ? qty(totalKg) + " KG" : "", true, true);
		cell(lines, totalPieces.signum() > 0 ? qty(totalPieces) : "", true, true);
		if (showRates) {
			cell(lines, "", true, true);
			cell(lines, money(terms.containsKey("taxable_amount") ? terms.get("taxable_amount") : sum(items, "amount")), true, true);
		}
		lines.setSpacingAfter(8);
		document.add(lines);

		PdfPTable bottom = new PdfPTable(new float[] { 1f, 1f });
		bottom.setWidthPercentage(100);
		PdfPCell weights = box();
		weights.addElement(new Phrase("Weighment", font(8, true, MUTED)));
		weights.addElement(new Paragraph("Gross: " + weight(dc.get("gross_weight")) + "    Tare: " + weight(dc.get("tare_weight"))
				+ "    Net: " + weight(dc.get("net_weight")), font(9, false, INK)));
		if (has(dc.get("purpose"))) weights.addElement(new Paragraph("Purpose: " + dc.get("purpose"), font(9, false, INK)));
		bottom.addCell(weights);
		PdfPCell amounts = box();
		if (showRates && !terms.isEmpty()) {
			PdfPTable totals = new PdfPTable(new float[] { 2f, 1.3f });
			totals.setWidthPercentage(100);
			if (positive(terms.get("loadinge200_per_ton"))) total(totals, "Loading charges", money(terms.get("loadinge200_per_ton")), false);
			if (positive(terms.get("transport_charges"))) total(totals, "Transport charges", money(terms.get("transport_charges")), false);
			if (positive(terms.get("other_charges"))) total(totals, "Other charges", money(terms.get("other_charges")), false);
			total(totals, "Taxable amount", money(terms.get("total_taxable_amount")), false);
			BigDecimal gst = decimal(terms.get("gst"));
			if (interState(text(terms.get("tax_method")), godown, first(dc.get("ship_to_state"), items.get(0).get("ship_to_state")))) {
				total(totals, "IGST", money(gst), false);
			} else {
				BigDecimal half = gst.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
				total(totals, "CGST", money(half), false);
				total(totals, "SGST", money(gst.subtract(half)), false);
			}
			if (decimal(terms.get("r_o")).signum() != 0) total(totals, "Round off", money(terms.get("r_o")), false);
			total(totals, "Grand total", money(first(order.get("quote_value"), terms.get("total_estimate"))), true);
			amounts.addElement(totals);
		} else {
			amounts.addElement(new Phrase("Not for sale. Goods sent for delivery against the order above.", font(9, false, MUTED)));
		}
		bottom.addCell(amounts);
		bottom.setSpacingAfter(8);
		document.add(bottom);

		if (profile != null && has(profile.get("dcNote"))) {
			Paragraph note = new Paragraph(text(profile.get("dcNote")), font(8, false, MUTED));
			note.setSpacingAfter(8);
			document.add(note);
		}

		PdfPTable signs = new PdfPTable(3);
		signs.setWidthPercentage(100);
		sign(signs, "DC Issued By", first(dc.get("dc_issued_by"), deliveryOrder.get("dc_issued_by")));
		sign(signs, "Store / Loading In-charge", first(dc.get("store_loading_incharge"), deliveryOrder.get("store_loading_incharge"),
				deliveryOrder.get("loading_by")));
		sign(signs, "Receiver's Signature", dc.get("receiver_signatures"));
		document.add(signs);

		String companyName = profile == null ? null : text(profile.get("companyName"));
		Paragraph footer = new Paragraph((companyName == null || companyName.isEmpty() ? "" : "For " + companyName + "  ·  ")
				+ "This is a computer generated document.", font(8, false, MUTED));
		footer.setSpacingBefore(10);
		document.add(footer);
		document.close();
		return output.toByteArray();
	}

	private List<Map<String, Object>> items(Integer enquiryId, Object stage) {
		return jdbc.queryForList("SELECT e.*, COALESCE(NULLIF(m.display_name, ''), m.item_name) item_name, "
				+ "m.item_code, m.item_hsn_code, a.loaded_kg, a.loaded_pieces FROM trading_eqp_items e "
				+ "LEFT JOIN trading_material_master m ON m.item_id = e.item_id "
				+ "LEFT JOIN (SELECT enquiry_child_id, SUM(qty_kg) loaded_kg, SUM(pieces) loaded_pieces FROM trading_do_allocation "
				+ "WHERE enquiry_id = :id AND COALESCE(is_deleted, 0) = 0 GROUP BY enquiry_child_id) a ON a.enquiry_child_id = e.enquiry_child_id "
				+ "WHERE e.enquiryid = :id AND COALESCE(e.is_deleted, 0) = 0 AND e.status = :status ORDER BY e.enquiry_child_id",
				new MapSqlParameterSource("id", enquiryId).addValue("status", stage));
	}

	/** Company logo, name, address and registration numbers; the godown when no company details are saved. */
	private PdfPTable header(Map<String, Object> profile, Map<String, Object> godown) {
		CompanyProfileRepository.Logo logo = profile != null && Boolean.TRUE.equals(profile.get("hasLogo")) ? company.logo() : null;
		Image image = null;
		if (logo != null) {
			try {
				image = Image.getInstance(logo.bytes);
				image.scaleToFit(110, 55);
			} catch (Exception e) {
				image = null; // An unreadable logo leaves the header without it.
			}
		}
		PdfPTable table = image == null ? new PdfPTable(1) : new PdfPTable(new float[] { 1f, 3.6f });
		table.setWidthPercentage(100);
		if (image != null) {
			PdfPCell logoCell = new PdfPCell(image, false);
			logoCell.setBorder(Rectangle.NO_BORDER);
			logoCell.setVerticalAlignment(Element.ALIGN_MIDDLE);
			table.addCell(logoCell);
		}
		PdfPCell details = new PdfPCell();
		details.setBorder(Rectangle.NO_BORDER);
		if (profile != null) {
			details.addElement(new Paragraph(text(profile.get("companyName")), font(15, true, INK)));
			String address = join(profile.get("address1"), profile.get("address2"), profile.get("city"), profile.get("state"), profile.get("pincode"));
			if (!address.isEmpty()) details.addElement(new Paragraph(address, font(9, false, MUTED)));
			String ids = joinWith("   ", label("GSTIN", profile.get("gstNo")), label("PAN", profile.get("panNo")), label("CIN", profile.get("cinNo")));
			if (!ids.isEmpty()) details.addElement(new Paragraph(ids, font(9, false, INK)));
			String contacts = joinWith("   ", label("Ph", profile.get("phone")), label("Email", profile.get("email")), text(profile.get("website")));
			if (!contacts.isEmpty()) details.addElement(new Paragraph(contacts, font(9, false, MUTED)));
		} else {
			details.addElement(new Paragraph(text(godown.get("location_name")), font(15, true, INK)));
			String address = join(godown.get("address1"), godown.get("address2"), godown.get("city"), godown.get("state"), godown.get("pincode"));
			if (!address.isEmpty()) details.addElement(new Paragraph(address, font(9, false, MUTED)));
			if (has(godown.get("gst_no"))) details.addElement(new Paragraph("GSTIN: " + godown.get("gst_no"), font(9, false, INK)));
		}
		table.addCell(details);
		return table;
	}

	/** Inter-state when the tax type says so, else when the Ship To state differs from the godown's. */
	private boolean interState(String taxMethod, Map<String, Object> godown, Object shipToState) {
		List<String> scopes = jdbc.query("SELECT tax_scope FROM trading_commercial_term_master WHERE term_type = 'TAX_TYPE' AND term_name = :name "
				+ "AND tax_scope IS NOT NULL ORDER BY commercial_term_id DESC LIMIT 1", new MapSqlParameterSource("name", taxMethod),
				(rs, i) -> rs.getString(1));
		if (!scopes.isEmpty()) return "INTER_STATE".equals(scopes.get(0));
		String upper = taxMethod.toUpperCase();
		if (upper.contains("IGST") || upper.contains("INTER")) return true;
		if (upper.contains("CGST") || upper.contains("SGST") || upper.contains("INTRA")) return false;
		return has(shipToState) && has(godown.get("state"))
				&& !String.valueOf(shipToState).trim().equalsIgnoreCase(String.valueOf(godown.get("state")).trim());
	}

	private static void detail(PdfPTable table, String label1, String value1, String label2, String value2) {
		for (String[] pair : new String[][] { { label1, value1 }, { label2, value2 } }) {
			PdfPCell cell = new PdfPCell();
			cell.setBorderColor(LINE);
			cell.setPadding(5);
			Phrase phrase = new Phrase();
			phrase.add(new Phrase(pair[0] + ": ", font(9, false, MUTED)));
			phrase.add(new Phrase(pair[1], font(9, true, INK)));
			cell.addElement(phrase);
			table.addCell(cell);
		}
	}

	private static void party(PdfPTable table, String label, String name, String address, String extra) {
		PdfPCell cell = box();
		cell.addElement(new Phrase(label, font(8, true, MUTED)));
		cell.addElement(new Paragraph(name, font(10, true, INK)));
		if (!address.isEmpty()) cell.addElement(new Paragraph(address, font(9, false, INK)));
		if (!extra.isEmpty()) cell.addElement(new Paragraph(extra, font(9, false, MUTED)));
		table.addCell(cell);
	}

	private static void sign(PdfPTable table, String label, Object name) {
		PdfPCell cell = box();
		cell.setMinimumHeight(62);
		cell.addElement(new Phrase(label, font(8, true, MUTED)));
		if (has(name)) cell.addElement(new Paragraph(text(name), font(9, false, INK)));
		table.addCell(cell);
	}

	private static PdfPCell box() {
		PdfPCell cell = new PdfPCell();
		cell.setBorderColor(LINE);
		cell.setPadding(7);
		return cell;
	}

	private static void cell(PdfPTable table, String value, boolean heading, boolean right) {
		PdfPCell cell = new PdfPCell(new Phrase(value, font(9, heading, heading ? MUTED : INK)));
		cell.setPadding(5);
		cell.setBorderColor(LINE);
		if (right) cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
		if (heading) cell.setBackgroundColor(SHADE);
		table.addCell(cell);
	}

	private static void total(PdfPTable table, String label, String value, boolean strong) {
		PdfPCell name = new PdfPCell(new Phrase(label, font(strong ? 10 : 9, strong, INK)));
		PdfPCell amount = new PdfPCell(new Phrase(value, font(strong ? 10 : 9, strong, INK)));
		for (PdfPCell c : new PdfPCell[] { name, amount }) {
			c.setBorder(strong ? Rectangle.TOP : Rectangle.NO_BORDER);
			c.setBorderColor(LINE);
			c.setPadding(3);
		}
		amount.setHorizontalAlignment(Element.ALIGN_RIGHT);
		table.addCell(name);
		table.addCell(amount);
	}

	private static Font font(float size, boolean bold, BaseColor color) {
		return new Font(Font.FontFamily.HELVETICA, size, bold ? Font.BOLD : Font.NORMAL, color);
	}

	private static boolean has(Object value) {
		return value != null && !value.toString().trim().isEmpty();
	}

	private static Object first(Object... values) {
		for (Object value : values) if (has(value)) return value;
		return null;
	}

	private static boolean positive(Object value) {
		return decimal(value).signum() > 0;
	}

	private static String text(Object value) {
		return has(value) ? value.toString().trim() : "";
	}

	private static String textOrDash(Object value) {
		return has(value) ? value.toString().trim() : "-";
	}

	private static String label(String name, Object value) {
		return has(value) ? name + ": " + value.toString().trim() : "";
	}

	private static String join(Object... parts) {
		return joinWith(", ", parts);
	}

	private static String joinWith(String separator, Object... parts) {
		StringBuilder out = new StringBuilder();
		for (Object part : parts) {
			if (!has(part)) continue;
			if (out.length() > 0) out.append(separator);
			out.append(part.toString().trim());
		}
		return out.toString();
	}

	private static BigDecimal sum(List<Map<String, Object>> rows, String key) {
		BigDecimal total = BigDecimal.ZERO;
		for (Map<String, Object> row : rows) total = total.add(decimal(row.get(key)));
		return total;
	}

	private static BigDecimal decimal(Object value) {
		if (value == null) return BigDecimal.ZERO;
		if (value instanceof BigDecimal) return (BigDecimal) value;
		try {
			return new BigDecimal(value.toString());
		} catch (NumberFormatException e) {
			return BigDecimal.ZERO;
		}
	}

	private static String qty(Object value) {
		return new DecimalFormat("#,##0.###").format(decimal(value));
	}

	private static String weight(Object value) {
		return has(value) ? qty(value) + " KG" : "-";
	}

	private static String money(Object value) {
		return "INR " + new DecimalFormat("#,##0.00").format(decimal(value));
	}

	private static String date(Object value) {
		return value instanceof Date ? new SimpleDateFormat("dd MMM yyyy").format((Date) value) : "-";
	}
}
