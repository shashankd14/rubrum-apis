package com.steel.product.trading.controller;

import com.steel.product.trading.dto.StockRegisterResponse;
import com.steel.product.trading.request.OpeningStockRequest;
import com.steel.product.trading.request.StockCorrectionRequest;
import com.steel.product.trading.request.StockSearchRequest;
import com.steel.product.trading.service.StockDocumentService;
import com.steel.product.trading.service.StockRegisterService;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@CrossOrigin
@Tag(name = "Stock Register", description = "Stock register, verification, and adjustments")
public class StockRegisterController {
    private final StockRegisterService service;

    private final StockDocumentService documents;

    private final com.steel.product.trading.repository.StockLedgerRepository ledger;

    public StockRegisterController(StockRegisterService service, StockDocumentService documents,
            com.steel.product.trading.repository.StockLedgerRepository ledger) {
        this.service = service;
        this.documents = documents;
        this.ledger = ledger;
    }

    @PostMapping("/stock/register/list")
    public StockRegisterResponse list(@RequestBody StockSearchRequest request) {
        return service.list(request.getSearchText() == null ? "" : request.getSearchText(),
            request.getLocationId(), request.getPageNo(), request.getPageSize(),
            request.getSortColumn() != null && !request.getSortColumn().isEmpty()
                ? request.getSortColumn() + ":" + ("ASC".equalsIgnoreCase(request.getSortOrder()) ? "asc" : "desc")
                : request.getSort() == null ? "" : request.getSort());
    }

    /**
     * Stock Register by batch for a period. Body: fromDate / toDate (yyyy-MM-dd, optional; To defaults to
     * today), locationId (optional). Grouping by category, item and brand is done on the screen.
     */
    @PostMapping("/stock/register/ledger")
    public Map<String, Object> ledger(@RequestBody Map<String, Object> request) {
        java.time.LocalDate from = date(request.get("fromDate"), "From date");
        java.time.LocalDate to = date(request.get("toDate"), "To date");
        Object location = request.get("locationId");
        Integer locationId = null;
        if (location instanceof Number) locationId = ((Number) location).intValue();
        else if (location != null && !location.toString().trim().isEmpty()) {
            try {
                locationId = Integer.valueOf(location.toString().trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Warehouse is not valid.");
            }
        }
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("fromDate", from == null ? null : from.toString());
        body.put("toDate", (to == null ? java.time.LocalDate.now() : to).toString());
        body.put("batches", ledger.batches(from, to, locationId));
        return body;
    }

    private static java.time.LocalDate date(Object value, String label) {
        if (value == null || value.toString().trim().isEmpty()) return null;
        try {
            return java.time.LocalDate.parse(value.toString().trim().substring(0, Math.min(10, value.toString().trim().length())));
        } catch (java.time.format.DateTimeParseException e) {
            throw new IllegalArgumentException(label + " is not a valid date.");
        }
    }

    @PostMapping("/stock/verification/list")
    public Map<String, Object> verifications(@RequestBody StockSearchRequest request) {
        return documents.list("AUDIT", request);
    }

    @PostMapping("/stock/adjustment/list")
    public Map<String, Object> adjustments(@RequestBody StockSearchRequest request) {
        return documents.list("ADJUSTMENT", request);
    }

    @GetMapping("/stock/locations")
    public List<Map<String, Object>> locations() { return service.locations(); }

    @PostMapping("/stock/opening")
    public Map<String, String> save(@RequestBody OpeningStockRequest request) {
        return service.saveOpening(request);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalid(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Collections.singletonMap("message", exception.getMessage()));
    }

    @PostMapping("/stock/corrections")
    public Map<String, String> correct(@RequestBody StockCorrectionRequest request) {
        return service.correct(request);
    }
}
