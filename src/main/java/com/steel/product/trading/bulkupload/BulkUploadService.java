package com.steel.product.trading.bulkupload;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.NumberToTextConverter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.steel.product.trading.service.SellerMasterExcelImportService;

/**
 * Imports one master from a filled template. All rows are checked first and every error is reported together; then the
 * rows are saved through the same services as the screens. Any error rolls the whole file back.
 */
@Service
public class BulkUploadService {
    public static final int MAX_ROWS = 1000;
    private static final Logger log = LogManager.getLogger(BulkUploadService.class);

    private final SellerMasterExcelImportService importService;

    public BulkUploadService(SellerMasterExcelImportService importService) {
        this.importService = importService;
    }

    @Transactional
    public Map<String, Object> upload(BulkUploadType type, MultipartFile file, Integer userId) {
        if (userId == null || userId <= 0) {
            throw invalid("userId must be a positive integer");
        }
        List<BulkUploadError> errors = new ArrayList<>();
        List<BulkUploadRow> rows = read(type, file, errors);
        if (rows.isEmpty()) {
            throw invalid("The " + type.getSheetName() + " sheet has no data rows. Fill the template before uploading.");
        }
        if (errors.isEmpty()) {
            save(type, rows, userId);
        }
        if (!errors.isEmpty()) {
            throw new BulkUploadException(errors, rows.size());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "success");
        result.put("message", rows.size() + " " + type.getSheetName() + (rows.size() == 1 ? " record" : " records")
                + " imported successfully");
        result.put("totalRows", rows.size());
        result.put("imported", rows.size());
        result.put("errors", Collections.emptyList());
        return result;
    }

    private void save(BulkUploadType type, List<BulkUploadRow> rows, Integer userId) {
        for (BulkUploadRow row : rows) {
            try {
                String rejection = importService.saveRow(type.getSheetName(), type.importValues(row.getValues()), userId);
                if (rejection != null) {
                    row.reject(null, rejection);
                }
            } catch (ResponseStatusException e) {
                row.reject(null, e.getReason());
            } catch (Exception e) {
                log.error("Bulk upload of {} failed", type, e);
                row.reject(null, "could not be saved: invalid data or a conflict with existing data");
                return; // The persistence session is unusable after a database error.
            }
            // A save service marks the transaction after a database error; later rows cannot be checked reliably.
            if (TransactionAspectSupport.currentTransactionStatus().isRollbackOnly()) {
                return;
            }
        }
    }

    private List<BulkUploadRow> read(BulkUploadType type, MultipartFile file, List<BulkUploadError> errors) {
        if (file == null || file.isEmpty() || file.getOriginalFilename() == null
                || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw invalid("Upload a non-empty .xlsx file");
        }
        try (InputStream input = file.getInputStream(); Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheet(type.getSheetName());
            if (sheet == null) {
                throw invalid("Sheet \"" + type.getSheetName() + "\" was not found. Use the " + type.getSheetName()
                        + " template.");
            }
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            Map<Integer, BulkUploadColumn> headers = headers(type, sheet, formatter);
            List<BulkUploadRow> rows = new ArrayList<>();
            for (Row row : sheet) {
                if (row.getRowNum() == 0 || isBlank(row, formatter)) {
                    continue;
                }
                if (rows.size() == MAX_ROWS) {
                    throw invalid("Upload at most " + MAX_ROWS + " rows per file");
                }
                rows.add(readRow(type, row, headers, formatter, errors));
            }
            return rows;
        } catch (ResponseStatusException e) {
            throw e;
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cannot read the Excel file", e);
        }
    }

    private Map<Integer, BulkUploadColumn> headers(BulkUploadType type, Sheet sheet, DataFormatter formatter) {
        Map<String, BulkUploadColumn> missing = new LinkedHashMap<>();
        type.getColumns().forEach(column -> missing.put(headerKey(column.getLabel()), column));
        Map<Integer, BulkUploadColumn> headers = new HashMap<>();
        Row row = sheet.getRow(0);
        if (row == null) {
            throw invalid("The header row is missing. Use the " + type.getSheetName() + " template.");
        }
        for (Cell cell : row) {
            String label = formatter.formatCellValue(cell).trim();
            if (label.isEmpty()) {
                continue;
            }
            BulkUploadColumn column = missing.remove(headerKey(label));
            if (column == null) {
                throw invalid("Unknown or repeated column \"" + label + "\". Use the " + type.getSheetName()
                        + " template.");
            }
            headers.put(cell.getColumnIndex(), column);
        }
        String absent = missing.values().stream().filter(BulkUploadColumn::isRequired).map(BulkUploadColumn::getLabel)
                .collect(Collectors.joining(", "));
        if (!absent.isEmpty()) {
            throw invalid("Missing required columns: " + absent);
        }
        return headers;
    }

    private BulkUploadRow readRow(BulkUploadType type, Row source, Map<Integer, BulkUploadColumn> headers,
            DataFormatter formatter, List<BulkUploadError> errors) {
        BulkUploadRow row = new BulkUploadRow(source.getRowNum() + 1, errors);
        headers.forEach((index, column) -> {
            Cell cell = source.getCell(index);
            if (cell != null && (cell.getCellType() == CellType.FORMULA || cell.getCellType() == CellType.ERROR)) {
                row.reject(column.getLabel(), "contains a formula or error; paste the value instead");
                return;
            }
            String value = text(cell, formatter);
            if (value.isEmpty()) {
                if (column.isRequired()) {
                    row.reject(column.getLabel(), "is required");
                }
                return;
            }
            try {
                row.getValues().put(column.getField(), column.clean(value));
            } catch (IllegalArgumentException e) {
                row.reject(column.getLabel(), e.getMessage());
            }
        });
        for (Cell cell : source) {
            if (!headers.containsKey(cell.getColumnIndex()) && !text(cell, formatter).isEmpty()) {
                row.reject(null, "has data in a column without a header");
                break;
            }
        }
        type.check(row.getValues(), row);
        return row;
    }

    private boolean isBlank(Row row, DataFormatter formatter) {
        for (Cell cell : row) {
            if (!text(cell, formatter).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** Numbers use the stored value, so phone numbers and codes are not shown as 9.87E+09 or with separators. */
    private String text(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.NUMERIC && !DateUtil.isCellDateFormatted(cell)) {
            return NumberToTextConverter.toText(cell.getNumericCellValue());
        }
        return formatter.formatCellValue(cell).trim();
    }

    private static String headerKey(String label) {
        return label.replace("*", "").trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private ResponseStatusException invalid(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
