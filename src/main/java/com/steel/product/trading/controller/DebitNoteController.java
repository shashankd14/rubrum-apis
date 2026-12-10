package com.steel.product.trading.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.steel.product.trading.exception.TradingErrors;
import com.steel.product.trading.repository.InwardRecoveryRepository;
import com.steel.product.trading.request.DebitNoteRequest;

import io.swagger.v3.oas.annotations.tags.Tag;

/** Debit notes raised on inwards: list with summary, status change and cancel. Create / edit happen on the inward. */
@RestController
@CrossOrigin
@Tag(name = "Debit Notes", description = "Debit notes raised to vendors")
public class DebitNoteController {

	private final InwardRecoveryRepository repository;

	public DebitNoteController(InwardRecoveryRepository repository) {
		this.repository = repository;
	}

	@PostMapping(value = "/debit-note/list", produces = "application/json")
	public ResponseEntity<Object> list(@RequestBody DebitNoteRequest request) {
		try {
			int pageNo = request.getPageNo() == null || request.getPageNo() < 1 ? 1 : request.getPageNo();
			int pageSize = request.getPageSize() == null || request.getPageSize() < 1 ? 10 : Math.min(request.getPageSize(), 100);
			long total = repository.count(request.getSearchText(), request.getVendorId(), request.getStatus());
			Map<String, Object> body = new LinkedHashMap<>();
			body.put("content", repository.list(request.getSearchText(), request.getVendorId(), request.getStatus(), pageNo, pageSize,
					request.getSortColumn(), request.getSortOrder()));
			body.put("totalItems", total);
			body.put("totalPages", (total + pageSize - 1) / pageSize);
			body.put("currentPage", pageNo);
			body.put("summary", repository.summary());
			return ResponseEntity.ok(body);
		} catch (RuntimeException e) {
			return TradingErrors.failure("load debit notes", e);
		}
	}

	/** Marks a debit note PENDING, ACCEPTED or REJECTED. */
	@PostMapping(value = "/debit-note/status", produces = "application/json")
	public ResponseEntity<Object> status(@RequestBody DebitNoteRequest request) {
		String status = request.getStatus() == null ? "" : request.getStatus().trim().toUpperCase();
		if (!InwardRecoveryRepository.STATUSES.contains(status) || "CANCELLED".equals(status)) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, "Choose Pending, Accepted or Rejected.", null);
		}
		return change(request, status, "Debit note marked " + status.toLowerCase() + ".");
	}

	/** Cancels a debit note. It stays in the list as Cancelled and cannot change again. */
	@PostMapping(value = "/debit-note/cancel", produces = "application/json")
	public ResponseEntity<Object> cancel(@RequestBody DebitNoteRequest request) {
		return change(request, "CANCELLED", "Debit note cancelled.");
	}

	private ResponseEntity<Object> change(DebitNoteRequest request, String status, String message) {
		if (request.getInwardId() == null) return TradingErrors.body(HttpStatus.BAD_REQUEST, "Select a debit note.", null);
		try {
			if (!repository.updateStatus(request.getInwardId(), status, request.getUserId())) {
				return TradingErrors.body(HttpStatus.CONFLICT, "This debit note was not found or is already cancelled.", null);
			}
			Map<String, Object> body = new LinkedHashMap<>();
			body.put("status", "success");
			body.put("message", message);
			return ResponseEntity.ok(body);
		} catch (RuntimeException e) {
			return TradingErrors.failure("update the debit note", e);
		}
	}
}
