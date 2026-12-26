package com.steel.product.trading.bulkupload;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataValidation;
import org.apache.poi.ss.usermodel.DataValidationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

/** Builds the blank Excel template of a master from its column definitions. */
@Service
public class BulkUploadTemplateService {
    static final String REQUIRED_MARK = " *";
    private static final String LISTS_SHEET = "Lists";

    public byte[] create(BulkUploadType type) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet data = workbook.createSheet(type.getSheetName());
            Sheet help = workbook.createSheet("Instructions");
            Sheet lists = workbook.createSheet(LISTS_SHEET);
            fillData(workbook, data, lists, type.getColumns());
            fillInstructions(workbook, help, type);
            workbook.setSheetHidden(workbook.getSheetIndex(lists), true);
            workbook.setActiveSheet(0);
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Could not create the " + type.getSheetName() + " template", e);
        }
    }

    private void fillData(XSSFWorkbook workbook, Sheet sheet, Sheet lists, List<BulkUploadColumn> columns) {
        CellStyle required = headerStyle(workbook, IndexedColors.DARK_BLUE);
        CellStyle optional = headerStyle(workbook, IndexedColors.GREY_50_PERCENT);
        // Text cells keep leading zeros and long numbers exactly as typed.
        CellStyle text = workbook.createCellStyle();
        text.setDataFormat(workbook.createDataFormat().getFormat("@"));

        Row header = sheet.createRow(0);
        header.setHeightInPoints(22);
        for (int i = 0; i < columns.size(); i++) {
            BulkUploadColumn column = columns.get(i);
            Cell cell = header.createCell(i);
            cell.setCellValue(column.getLabel() + (column.isRequired() ? REQUIRED_MARK : ""));
            cell.setCellStyle(column.isRequired() ? required : optional);
            sheet.setDefaultColumnStyle(i, text);
            sheet.setColumnWidth(i, Math.max(18, column.getLabel().length() + 6) * 256);
            if (!column.getOptions().isEmpty()) {
                addDropdown(sheet, lists, i, column);
            }
        }
        sheet.createFreezePane(0, 1);
    }

    /** Options sit on a hidden sheet because Excel limits a typed-in list to 255 characters. */
    private void addDropdown(Sheet sheet, Sheet lists, int index, BulkUploadColumn column) {
        List<String> options = column.getOptions();
        for (int i = 0; i < options.size(); i++) {
            Row row = lists.getRow(i) == null ? lists.createRow(i) : lists.getRow(i);
            row.createCell(index).setCellValue(options.get(i));
        }
        String letter = CellReference.convertNumToColString(index);
        DataValidationHelper helper = sheet.getDataValidationHelper();
        DataValidation validation = helper.createValidation(
                helper.createFormulaListConstraint(
                        LISTS_SHEET + "!$" + letter + "$1:$" + letter + "$" + options.size()),
                new CellRangeAddressList(1, BulkUploadService.MAX_ROWS, index, index));
        validation.setShowErrorBox(true);
        validation.createErrorBox(column.getLabel(), "Please choose a value from the list.");
        sheet.addValidationData(validation);
    }

    private void fillInstructions(XSSFWorkbook workbook, Sheet sheet, BulkUploadType type) {
        CellStyle header = headerStyle(workbook, IndexedColors.DARK_BLUE);
        CellStyle wrap = workbook.createCellStyle();
        wrap.setWrapText(true);
        wrap.setVerticalAlignment(VerticalAlignment.TOP);
        String[] notes = {
                "Fill the \"" + type.getSheetName() + "\" sheet, one record per row, starting from row 2.",
                "Columns marked * are required. Do not rename the headers.",
                "Up to " + BulkUploadService.MAX_ROWS + " rows per file. Do not use formulas; paste values.",
                "If any row has an error, nothing is saved. Correct the listed rows and upload the file again." };
        int index = 0;
        for (String note : notes) {
            sheet.createRow(index++).createCell(0).setCellValue(note);
        }
        index++;
        row(sheet, index++, header, "Column", "Required", "Rule", "Example");
        for (BulkUploadColumn column : type.getColumns()) {
            row(sheet, index++, wrap, column.getLabel(), column.isRequired() ? "Yes" : "No", column.getRule(),
                    column.getExample());
        }
        int[] widths = { 28, 12, 70, 32 };
        for (int i = 0; i < widths.length; i++) {
            sheet.setColumnWidth(i, widths[i] * 256);
        }
    }

    private void row(Sheet sheet, int index, CellStyle style, String... values) {
        Row row = sheet.createRow(index);
        for (int i = 0; i < values.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(values[i]);
            cell.setCellStyle(style);
        }
    }

    private CellStyle headerStyle(XSSFWorkbook workbook, IndexedColors color) {
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        CellStyle style = workbook.createCellStyle();
        style.setFont(font);
        style.setFillForegroundColor(color.getIndex());
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderRight(BorderStyle.THIN);
        style.setRightBorderColor(IndexedColors.WHITE.getIndex());
        return style;
    }
}
