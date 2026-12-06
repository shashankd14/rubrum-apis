package com.steel.product.trading.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.steel.product.trading.exception.TradingErrors;
import com.steel.product.trading.service.QuoteDocumentService;

import io.swagger.v3.oas.annotations.tags.Tag;

/** Customer copy of a quotation / proforma invoice: PDF and email. */
@RestController
@CrossOrigin
@Tag(name = "Quote document", description = "Quotation / proforma PDF and email to the customer")
public class QuoteDocumentController {

	private final QuoteDocumentService documents;

	public QuoteDocumentController(QuoteDocumentService documents) {
		this.documents = documents;
	}

	/** type = quote (default) or proforma. */
	@GetMapping("/quote/{enquiryId}/pdf")
	public ResponseEntity<Object> pdf(@PathVariable Integer enquiryId, @RequestParam(defaultValue = "quote") String type) {
		boolean proforma = "proforma".equalsIgnoreCase(type);
		try {
			byte[] body = documents.pdf(enquiryId, proforma);
			return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
					.header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + QuoteDocumentService.number(enquiryId, proforma) + ".pdf\"")
					.body(body);
		} catch (IllegalStateException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, e.getMessage(), null);
		} catch (Exception e) {
			return TradingErrors.failure("create the PDF", e);
		}
	}

	/** Body: { type: quote | proforma, to?: "a@b.com, c@d.com", userId }. Without "to" the customer master email is used. */
	@PostMapping(value = "/quote/{enquiryId}/email", produces = "application/json")
	public ResponseEntity<Object> email(@PathVariable Integer enquiryId, @RequestBody Map<String, Object> body) {
		boolean proforma = "proforma".equalsIgnoreCase(String.valueOf(body.get("type")));
		String to = body.get("to") == null ? null : String.valueOf(body.get("to"));
		Integer userId = body.get("userId") instanceof Number ? ((Number) body.get("userId")).intValue() : null;
		try {
			return ResponseEntity.ok(documents.email(enquiryId, proforma, to, userId));
		} catch (Exception e) {
			return TradingErrors.failure("send the email", e);
		}
	}

	/** Customer email (from the master) and the last emails sent for this quotation / proforma. */
	@GetMapping(value = "/quote/{enquiryId}/email", produces = "application/json")
	public ResponseEntity<Object> emailInfo(@PathVariable Integer enquiryId) {
		try {
			Map<String, Object> body = new LinkedHashMap<>();
			body.put("customerEmail", documents.customerEmail(enquiryId));
			List<Map<String, Object>> log = documents.emailLog(enquiryId);
			body.put("log", log);
			return ResponseEntity.ok(body);
		} catch (Exception e) {
			return TradingErrors.failure("load the email details", e);
		}
	}
}
