package com.steel.product.trading.service;

import com.itextpdf.text.*;
import com.itextpdf.text.pdf.*;
import com.steel.product.trading.dto.InwardTradingResponse;
import com.steel.product.trading.request.InwardRecovery;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.Date;

/** Debit note to the vendor for a weight shortage on an inward. Quantities in KG, amounts in INR. */
public final class DebitNotePdf {
    private static final BaseColor INK = new BaseColor(35, 45, 60);
    private static final BaseColor MUTED = new BaseColor(100, 110, 125);
    private static final BaseColor LINE = new BaseColor(230, 233, 238);
    private DebitNotePdf() { }

    public static byte[] render(InwardTradingResponse inward, InwardRecovery note) throws DocumentException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 36, 36, 36, 40);
        PdfWriter.getInstance(document, output);
        document.addTitle("Debit Note " + text(note.getDebitNoteNo()));
        document.open();

        Paragraph title = new Paragraph("DEBIT NOTE", font(18, true, INK));
        title.setSpacingAfter(6); document.add(title);
        Paragraph reference = new Paragraph(text(note.getDebitNoteNo()), font(12, true, new BaseColor(0, 110, 230)));
        reference.setSpacingAfter(18); document.add(reference);

        PdfPTable details = new PdfPTable(2); details.setWidthPercentage(100);
        detail(details, "Vendor name", inward.getVendorName()); detail(details, "Vendor ID", inward.getVendorCode());
        detail(details, "Debit note no.", note.getDebitNoteNo()); detail(details, "Debit note date", date(note.getDebitNoteDate()));
        detail(details, "Original invoice no.", note.getOriginalInvoiceNo()); detail(details, "Original invoice date", date(note.getOriginalInvoiceDate()));
        detail(details, "Inward ID", inward.getInwardNo()); detail(details, "Recovery reason", note.getReason());
        details.setSpacingAfter(16); document.add(details);

        Paragraph material = new Paragraph("Material description", font(8, false, MUTED)); document.add(material);
        Paragraph materialName = new Paragraph(text(note.getMaterialDescription()), font(11, true, INK));
        materialName.setSpacingAfter(10); document.add(materialName);

        if (note.getItems() != null && !note.getItems().isEmpty()) {
            // Item-wise debit note: one row per inward item.
            PdfPTable lines = new PdfPTable(new float[] { 2.6f, 1f, 1f, 1.3f, 1.1f, 1.3f }); lines.setWidthPercentage(100);
            cell(lines, "Item", true, false); cell(lines, "Qty (KG)", true, true); cell(lines, "Rate (INR/KG)", true, true);
            cell(lines, "Amount (INR)", true, true); cell(lines, "Tax (INR)", true, true); cell(lines, "Total (INR)", true, true);
            for (com.steel.product.trading.request.DebitNoteItem item : note.getItems()) {
                cell(lines, text(item.getItemName()), false, false); cell(lines, number(item.getQtyKg()), false, true);
                cell(lines, money(item.getRate()), false, true); cell(lines, money(item.getAmount()), false, true);
                cell(lines, money(item.getTaxAmount()), false, true); cell(lines, money(item.getTotal()), false, true);
            }
            lines.setSpacingAfter(12); document.add(lines);
        } else {
            boolean perMt = "Per MT".equals(note.getDebitRateUnit());
            PdfPTable line = new PdfPTable(new float[] { 1.2f, 1.2f, 1.4f }); line.setWidthPercentage(100);
            cell(line, "Quantity (KG)", true, false); cell(line, perMt ? "Rate (INR/MT)" : "Rate (INR/KG)", true, true); cell(line, "Amount (INR)", true, true);
            cell(line, number(note.getDebitQty()), false, false); cell(line, money(note.getDebitRate()), false, true); cell(line, money(note.getDebitTaxable()), false, true);
            line.setSpacingAfter(12); document.add(line);
        }

        PdfPTable totals = new PdfPTable(new float[] { 3f, 1.4f }); totals.setWidthPercentage(100);
        total(totals, "Taxable amount", money(note.getDebitTaxable()), false);
        String tax = note.getTaxName() != null && !note.getTaxName().trim().isEmpty() ? note.getTaxName()
            : "Tax @ " + number(note.getTaxRate()) + "%";
        total(totals, tax, money(note.getTaxAmount()), false);
        total(totals, "Total debit amount", money(note.getDebitTotal()), true);
        totals.setSpacingAfter(16); document.add(totals);

        if (note.getDebitRemark() != null && !note.getDebitRemark().trim().isEmpty()) {
            document.add(new Paragraph("Remark & observation", font(8, false, MUTED)));
            document.add(new Paragraph(note.getDebitRemark(), font(10, false, INK)));
        }
        Paragraph footer = new Paragraph("Generated on " + new SimpleDateFormat("dd MMM yyyy").format(new Date()), font(8, false, MUTED));
        footer.setSpacingBefore(24); document.add(footer);
        document.close();
        return output.toByteArray();
    }

    private static Font font(float size, boolean bold, BaseColor color) { return new Font(Font.FontFamily.HELVETICA, size, bold ? Font.BOLD : Font.NORMAL, color); }
    private static String text(Object value) { return value == null || value.toString().trim().isEmpty() ? "-" : value.toString(); }
    private static String number(BigDecimal value) { return value == null ? "-" : value.stripTrailingZeros().toPlainString(); }
    private static String money(BigDecimal value) { return value == null ? "-" : "INR " + new DecimalFormat("#,##0.00").format(value); }
    private static String date(Date value) { return value == null ? "-" : new SimpleDateFormat("dd MMM yyyy").format(value); }
    private static void detail(PdfPTable table, String label, Object value) {
        PdfPCell cell = new PdfPCell(); cell.setBorder(Rectangle.NO_BORDER); cell.setPadding(7);
        cell.addElement(new Phrase(label, font(8, false, MUTED))); cell.addElement(new Phrase(text(value), font(10, false, INK))); table.addCell(cell);
    }
    private static void cell(PdfPTable table, String value, boolean heading, boolean right) {
        PdfPCell cell = new PdfPCell(new Phrase(text(value), font(9, heading, heading ? MUTED : INK)));
        cell.setPadding(7); cell.setBorderColor(LINE);
        if (right) cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        if (heading) cell.setBackgroundColor(new BaseColor(247, 248, 250));
        table.addCell(cell);
    }
    private static void total(PdfPTable table, String label, String value, boolean strong) {
        PdfPCell name = new PdfPCell(new Phrase(label, font(strong ? 11 : 9, strong, INK)));
        PdfPCell amount = new PdfPCell(new Phrase(value, font(strong ? 11 : 9, strong, INK)));
        for (PdfPCell cell : new PdfPCell[] { name, amount }) {
            cell.setBorder(strong ? Rectangle.TOP : Rectangle.NO_BORDER); cell.setBorderColor(LINE); cell.setPadding(6);
        }
        amount.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(name); table.addCell(amount);
    }
}
