package com.steel.product.trading.controller;

import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.steel.product.trading.exception.TradingErrors;
import com.steel.product.trading.repository.CompanyProfileRepository;
import com.steel.product.trading.service.DeliveryChallanPdf;

import io.swagger.v3.oas.annotations.tags.Tag;

/** Masters > Company (details printed on documents) and the delivery challan PDF. */
@RestController
@CrossOrigin
@Tag(name = "Company and challan", description = "Company details for document headers; delivery challan PDF")
public class CompanyDocumentController {

	private static final String NOT_SET_UP = "Company details are not set up on this database yet (run migration V21__company_profile.sql).";

	private final CompanyProfileRepository profiles;
	private final DeliveryChallanPdf challans;

	public CompanyDocumentController(CompanyProfileRepository profiles, DeliveryChallanPdf challans) {
		this.profiles = profiles;
		this.challans = challans;
	}

	/** The saved company details with the logo as a data URL; "profile" is null when nothing is saved yet. */
	@GetMapping(value = "/company-profile", produces = "application/json")
	public ResponseEntity<Object> profile() {
		try {
			Map<String, Object> body = new java.util.LinkedHashMap<>();
			body.put("profile", profiles.loadForScreen());
			return ResponseEntity.ok(body);
		} catch (BadSqlGrammarException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, NOT_SET_UP, null);
		} catch (Exception e) {
			return TradingErrors.failure("load the company details", e);
		}
	}

	/** Body: the company fields, userId, and logo (PNG/JPEG data URL to replace, "" to remove, absent to keep). */
	@PostMapping(value = "/company-profile/save", produces = "application/json")
	public ResponseEntity<Object> save(@RequestBody Map<String, Object> body) {
		Integer userId = body.get("userId") instanceof Number ? ((Number) body.get("userId")).intValue() : null;
		try {
			Map<String, Object> result = new java.util.LinkedHashMap<>();
			result.put("status", "success");
			result.put("message", "Company details saved.");
			result.put("profile", profiles.save(body, userId));
			return ResponseEntity.ok(result);
		} catch (BadSqlGrammarException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, NOT_SET_UP, null);
		} catch (Exception e) {
			return TradingErrors.failure("save the company details", e);
		}
	}

	/** The delivery challan of an order (enquiry id) as a PDF. */
	@GetMapping("/dc/{enquiryId}/pdf")
	public ResponseEntity<Object> challanPdf(@PathVariable Integer enquiryId) {
		try {
			byte[] body = challans.pdf(enquiryId);
			String number = challans.challanNumber(enquiryId);
			return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
					.header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + (number == null ? "delivery-challan" : number) + ".pdf\"")
					.body(body);
		} catch (IllegalStateException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, e.getMessage(), null);
		} catch (BadSqlGrammarException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, NOT_SET_UP, null);
		} catch (Exception e) {
			return TradingErrors.failure("create the delivery challan PDF", e);
		}
	}
}
