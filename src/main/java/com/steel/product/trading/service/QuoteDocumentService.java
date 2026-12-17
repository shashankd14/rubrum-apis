package com.steel.product.trading.service;

import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import javax.mail.internet.MimeMessage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.Paragraph;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.Rectangle;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;

/**
 * Customer copy of a quotation / proforma invoice (PDF) and sending it by email.
 * Only what the customer should see: items, rates, amounts, GST, total and terms. Weighted average cost,
 * last selling prices, the internal cost breakdown and internal team notes are never put on it.
 */
@Service
public class QuoteDocumentService {

	private static final BaseColor INK = new BaseColor(35, 45, 60);
	private static final BaseColor MUTED = new BaseColor(100, 110, 125);
	private static final BaseColor LINE = new BaseColor(230, 233, 238);
	private static final Pattern EMAIL = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$");

	private final NamedParameterJdbcTemplate jdbc;
	private final JavaMailSender mail;

	@Value("${spring.mail.username:}")
	private String fromAddress;

	public QuoteDocumentService(NamedParameterJdbcTemplate jdbc, JavaMailSender mail) {
		this.jdbc = jdbc;
		this.mail = mail;
	}

	/** "PI" for a proforma invoice, else "QT". */
	private static String prefix(boolean proforma) {
		return proforma ? "PI" : "QT";
	}

	public static String number(Integer enquiryId, boolean proforma) {
		return prefix(proforma) + String.format("%05d", enquiryId);
	}

	/** Customer email from the customer master, or null. */
	public String customerEmail(Integer enquiryId) {
		List<String> emails = jdbc.query("SELECT c.email_id FROM trading_eqp q LEFT JOIN trading_customer_master c "
				+ "ON c.customer_id = COALESCE(q.quote_customer_id, q.enq_customer_id) WHERE q.enquiry_id = :id",
				new MapSqlParameterSource("id", enquiryId), (rs, i) -> rs.getString(1));
		return emails.isEmpty() ? null : emails.get(0);
	}

	public byte[] pdf(Integer enquiryId, boolean proforma) throws Exception {
		MapSqlParameterSource id = new MapSqlParameterSource("id", enquiryId);
		List<Map<String, Object>> headers = jdbc.queryForList("SELECT q.*, c.customer_name, c.customer_nickname, c.gst_number, "
				+ "c.address1 c_address1, c.address2 c_address2, c.city c_city, c.state c_state, c.pincode c_pincode "
				+ "FROM trading_eqp q LEFT JOIN trading_customer_master c ON c.customer_id = COALESCE(q.quote_customer_id, q.enq_customer_id) "
				+ "WHERE q.enquiry_id = :id AND COALESCE(q.is_deleted, 0) = 0", id);
		if (headers.isEmpty()) throw new IllegalStateException("Quotation not found.");
		Map<String, Object> h = headers.get(0);
		List<Map<String, Object>> termsRows = jdbc.queryForList("SELECT * FROM trading_eqp_quote_terms WHERE enquiryid = :id "
				+ "AND COALESCE(is_deleted, 0) = 0 ORDER BY terms_id DESC LIMIT 1", id);
		if (termsRows.isEmpty()) throw new IllegalStateException("Save the quotation before creating its PDF.");
		Map<String, Object> t = termsRows.get(0);
		List<Map<String, Object>> items = jdbc.queryForList("SELECT e.*, COALESCE(NULLIF(m.display_name, ''), m.item_name) item_name, l.location_name, l.address1 l_address1, "
				+ "l.city l_city, l.state l_state, l.gst_no l_gst FROM trading_eqp_items e "
				+ "LEFT JOIN trading_material_master m ON m.item_id = e.item_id "
				+ "LEFT JOIN trading_location_master l ON l.location_id = e.location_id "
				+ "WHERE e.enquiryid = :id AND COALESCE(e.is_deleted, 0) = 0 AND e.status = :status ORDER BY e.enquiry_child_id",
				id.addValue("status", h.get("current_status")));
		if (items.isEmpty()) throw new IllegalStateException("This quotation has no items.");
		Map<String, Object> first = items.get(0);

		ByteArrayOutputStream output = new ByteArrayOutputStream();
		Document document = new Document(PageSize.A4, 36, 36, 36, 40);
		PdfWriter.getInstance(document, output);
		String no = number(enquiryId, proforma);
		document.addTitle((proforma ? "Proforma Invoice " : "Quotation ") + no);
		document.open();

		PdfPTable top = new PdfPTable(new float[] { 1.3f, 1f });
		top.setWidthPercentage(100);
		PdfPCell from = plain();
		from.addElement(new Paragraph(text(first.get("location_name")), font(13, true, INK)));
		from.addElement(new Paragraph(join(first.get("l_address1"), first.get("l_city"), first.get("l_state")), font(9, false, MUTED)));
		if (has(first.get("l_gst"))) from.addElement(new Paragraph("GSTIN: " + first.get("l_gst"), font(9, false, MUTED)));
		top.addCell(from);
		PdfPCell title = plain();
		Paragraph heading = new Paragraph(proforma ? "PROFORMA INVOICE" : "QUOTATION", font(16, true, INK));
		heading.setAlignment(Element.ALIGN_RIGHT);
		title.addElement(heading);
		Paragraph ref = new Paragraph(no + "   " + date(h.get("quote_enquiry_date")), font(10, true, new BaseColor(0, 110, 230)));
		ref.setAlignment(Element.ALIGN_RIGHT);
		title.addElement(ref);
		if (has(t.get("validity"))) {
			Paragraph valid = new Paragraph("Valid until " + t.get("validity"), font(9, false, MUTED));
			valid.setAlignment(Element.ALIGN_RIGHT);
			title.addElement(valid);
		}
		top.addCell(title);
		top.setSpacingAfter(14);
		document.add(top);

		PdfPTable parties = new PdfPTable(2);
		parties.setWidthPercentage(100);
		String customer = has(h.get("customer_name")) ? text(h.get("customer_name")) : text(h.get("customer_nickname"));
		party(parties, "Bill To", customer, join(h.get("c_address1"), h.get("c_address2"), h.get("c_city"), h.get("c_state"), h.get("c_pincode")),
				has(h.get("gst_number")) ? "GSTIN: " + h.get("gst_number") : "");
		String shipAddress = has(first.get("ship_to_address")) ? text(first.get("ship_to_address"))
				: join(h.get("c_address1"), h.get("c_address2"), h.get("c_city"), h.get("c_state"), h.get("c_pincode"));
		party(parties, "Ship To", customer, shipAddress, "");
		parties.setSpacingAfter(14);
		document.add(parties);

		PdfPTable lines = new PdfPTable(new float[] { 0.5f, 3f, 1.4f, 1.2f, 1.2f, 1.2f, 1.5f });
		lines.setWidthPercentage(100);
		for (String head : new String[] { "#", "Item", "Make", "Qty", "Pieces", "Rate", "Amount" }) cell(lines, head, true, !"Item".equals(head) && !"Make".equals(head) && !"#".equals(head));
		int row = 1;
		for (Map<String, Object> item : items) {
			cell(lines, String.valueOf(row++), false, false);
			String name = text(item.get("item_name"));
			if (has(item.get("item_specs"))) name += "\n" + item.get("item_specs");
			if (has(item.get("estimate_delivery_date"))) name += "\nDelivery: " + item.get("estimate_delivery_date");
			cell(lines, name, false, false);
			cell(lines, text(item.get("make")), false, false);
			cell(lines, qty(item.get("qty1")) + " " + text(item.get("unit1")), false, true);
			cell(lines, has(item.get("qty2")) ? qty(item.get("qty2")) + " " + (has(item.get("unit2")) ? item.get("unit2") : "PC") : "-", false, true);
			String unit = has(item.get("chargeable_unit")) ? text(item.get("chargeable_unit")) : text(item.get("unit1"));
			cell(lines, money(item.get("rate")) + "/" + unit, false, true);
			cell(lines, money(item.get("amount")), false, true);
		}
		lines.setSpacingAfter(10);
		document.add(lines);

		PdfPTable totals = new PdfPTable(new float[] { 3f, 1.4f });
		totals.setWidthPercentage(55);
		totals.setHorizontalAlignment(Element.ALIGN_RIGHT);
		total(totals, "Item total", money(t.get("taxable_amount")), false);
		if (positive(t.get("loadinge200_per_ton"))) total(totals, "Loading charges", money(t.get("loadinge200_per_ton")), false);
		if (positive(t.get("transport_charges"))) total(totals, "Transport charges", money(t.get("transport_charges")), false);
		if (positive(t.get("other_charges"))) total(totals, "Other charges", money(t.get("other_charges")), false);
		total(totals, "Taxable amount", money(t.get("total_taxable_amount")), false);
		BigDecimal gst = decimal(t.get("gst"));
		BigDecimal taxable = decimal(t.get("total_taxable_amount"));
		String rate = taxable.signum() > 0 ? gst.multiply(BigDecimal.valueOf(100)).divide(taxable, 2, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() : null;
		if (interState(text(t.get("tax_method")), first)) {
			total(totals, "Output IGST" + (rate != null ? " @ " + rate + "%" : ""), money(gst), false);
		} else {
			String half = rate != null ? new BigDecimal(rate).divide(BigDecimal.valueOf(2)).stripTrailingZeros().toPlainString() : null;
			BigDecimal halfGst = gst.divide(BigDecimal.valueOf(2), 2, java.math.RoundingMode.HALF_UP);
			total(totals, "Output CGST" + (half != null ? " @ " + half + "%" : ""), money(halfGst), false);
			total(totals, "Output SGST" + (half != null ? " @ " + half + "%" : ""), money(gst.subtract(halfGst)), false);
		}
		if (decimal(t.get("r_o")).signum() != 0) total(totals, "Round off", money(t.get("r_o")), false);
		total(totals, "Grand total", money(h.get("quote_value") != null ? h.get("quote_value") : t.get("total_estimate")), true);
		totals.setSpacingAfter(16);
		document.add(totals);

		document.add(new Paragraph("Terms & Conditions", font(10, true, INK)));
		term(document, "Payment", t.get("payment_method"));
		term(document, "Weight", t.get("weight"));
		if ("YES".equals(t.get("transport_method"))) term(document, "Transport", "Included as above");
		if ("YES".equals(t.get("loading"))) term(document, "Loading", "Included as above");
		if (has(t.get("other_charges_method"))) {
			for (String condition : String.valueOf(t.get("other_charges_method")).split(";\\s*")) {
				if (!condition.trim().isEmpty()) term(document, null, condition.trim());
			}
		}
		term(document, "Remarks", t.get("remarks"));

		Paragraph footer = new Paragraph("This is a computer generated document.", font(8, false, MUTED));
		footer.setSpacingBefore(24);
		document.add(footer);
		document.close();
		return output.toByteArray();
	}

	/** Emails the customer copy; returns a short result for the screen and records the attempt.
	 * Transactional because the pool runs with auto-commit off: without it the log row is never committed. */
	@org.springframework.transaction.annotation.Transactional
	public Map<String, Object> email(Integer enquiryId, boolean proforma, String to, Integer userId) {
		Map<String, Object> result = new LinkedHashMap<>();
		String address = to != null && !to.trim().isEmpty() ? to.trim() : customerEmail(enquiryId);
		if (address == null || address.trim().isEmpty()) {
			result.put("status", "fail");
			result.put("message", "No email on the customer. Add it in Masters > Customer, or type an address.");
			return result;
		}
		for (String one : address.split("[,;]")) {
			if (!EMAIL.matcher(one.trim()).matches()) {
				result.put("status", "fail");
				result.put("message", "\"" + one.trim() + "\" is not a valid email address.");
				return result;
			}
		}
		String no = number(enquiryId, proforma);
		String kind = proforma ? "Proforma Invoice" : "Quotation";
		String status;
		String message;
		try {
			byte[] pdf = pdf(enquiryId, proforma);
			MimeMessage mime = mail.createMimeMessage();
			MimeMessageHelper helper = new MimeMessageHelper(mime, true);
			if (fromAddress != null && !fromAddress.isEmpty()) helper.setFrom(fromAddress);
			helper.setTo(address.split("\\s*[,;]\\s*"));
			helper.setSubject(kind + " " + no);
			helper.setText("<p>Dear Customer,</p><p>Please find attached our " + kind.toLowerCase() + " " + no
					+ ".</p><p>Regards</p>", true);
			helper.addAttachment(no + ".pdf", new ByteArrayResource(pdf), "application/pdf");
			mail.send(mime);
			status = "SENT";
			message = kind + " " + no + " sent to " + address + ".";
		} catch (IllegalStateException e) {
			status = "FAILED";
			message = e.getMessage();
		} catch (Exception e) {
			status = "FAILED";
			message = "The email could not be sent. Check the mail settings and try again.";
			org.slf4j.LoggerFactory.getLogger(QuoteDocumentService.class).error("Quote email failed for {}", no, e);
		}
		jdbc.update("INSERT INTO trading_quote_email_log (enquiry_id, doc_type, sent_to, status, message, sent_by, sent_on) "
				+ "VALUES (:id, :type, :to, :status, :message, :user, NOW())", new MapSqlParameterSource("id", enquiryId)
				.addValue("type", prefix(proforma)).addValue("to", address).addValue("status", status)
				.addValue("message", message.length() > 500 ? message.substring(0, 500) : message).addValue("user", userId));
		result.put("status", "SENT".equals(status) ? "success" : "fail");
		result.put("message", message);
		result.put("sentTo", address);
		return result;
	}

	/** Last emails of a quotation / proforma, newest first. */
	public List<Map<String, Object>> emailLog(Integer enquiryId) {
		return jdbc.queryForList("SELECT doc_type docType, sent_to sentTo, status, message, sent_on sentOn FROM trading_quote_email_log "
				+ "WHERE enquiry_id = :id ORDER BY id DESC LIMIT 10", new MapSqlParameterSource("id", enquiryId));
	}

	/** Inter-state when the tax type says so, else when the Ship To state differs from the godown's. */
	private boolean interState(String taxMethod, Map<String, Object> item) {
		List<String> scopes = jdbc.query("SELECT tax_scope FROM trading_commercial_term_master WHERE term_type = 'TAX_TYPE' AND term_name = :name "
				+ "AND tax_scope IS NOT NULL ORDER BY commercial_term_id DESC LIMIT 1", new MapSqlParameterSource("name", taxMethod), (rs, i) -> rs.getString(1));
		if (!scopes.isEmpty()) return "INTER_STATE".equals(scopes.get(0));
		String upper = taxMethod.toUpperCase();
		if (upper.contains("IGST") || upper.contains("INTER")) return true;
		if (upper.contains("CGST") || upper.contains("SGST") || upper.contains("INTRA")) return false;
		return IndianStates.differ(item.get("ship_to_state"), item.get("l_state"));
	}

	private static void party(PdfPTable table, String label, String name, String address, String extra) {
		PdfPCell cell = new PdfPCell();
		cell.setBorderColor(LINE);
		cell.setPadding(8);
		cell.addElement(new Phrase(label, font(8, false, MUTED)));
		cell.addElement(new Paragraph(name, font(10, true, INK)));
		if (!address.isEmpty()) cell.addElement(new Paragraph(address, font(9, false, INK)));
		if (!extra.isEmpty()) cell.addElement(new Paragraph(extra, font(9, false, MUTED)));
		table.addCell(cell);
	}

	private static void term(Document document, String label, Object value) throws com.itextpdf.text.DocumentException {
		if (!has(value)) return;
		document.add(new Paragraph((label == null ? "• " : label + ": ") + value, font(9, false, INK)));
	}

	private static PdfPCell plain() {
		PdfPCell cell = new PdfPCell();
		cell.setBorder(Rectangle.NO_BORDER);
		return cell;
	}

	private static void cell(PdfPTable table, String value, boolean heading, boolean right) {
		PdfPCell cell = new PdfPCell(new Phrase(value, font(9, heading, heading ? MUTED : INK)));
		cell.setPadding(6);
		cell.setBorderColor(LINE);
		if (right) cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
		if (heading) cell.setBackgroundColor(new BaseColor(247, 248, 250));
		table.addCell(cell);
	}

	private static void total(PdfPTable table, String label, String value, boolean strong) {
		PdfPCell name = new PdfPCell(new Phrase(label, font(strong ? 11 : 9, strong, INK)));
		PdfPCell amount = new PdfPCell(new Phrase(value, font(strong ? 11 : 9, strong, INK)));
		for (PdfPCell c : new PdfPCell[] { name, amount }) {
			c.setBorder(strong ? Rectangle.TOP : Rectangle.NO_BORDER);
			c.setBorderColor(LINE);
			c.setPadding(5);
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

	private static boolean positive(Object value) {
		return decimal(value).signum() > 0;
	}

	private static String text(Object value) {
		return has(value) ? value.toString().trim() : "-";
	}

	private static String join(Object... parts) {
		StringBuilder out = new StringBuilder();
		for (Object part : parts) {
			if (!has(part)) continue;
			if (out.length() > 0) out.append(", ");
			out.append(part.toString().trim());
		}
		return out.toString();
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
		return decimal(value).stripTrailingZeros().toPlainString();
	}

	private static String money(Object value) {
		return "INR " + new DecimalFormat("#,##0.00").format(decimal(value));
	}

	private static String date(Object value) {
		return value instanceof Date ? new SimpleDateFormat("dd MMM yyyy").format((Date) value) : "";
	}
}
