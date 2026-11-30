package com.steel.product.trading.controller;

import com.steel.product.trading.request.BaseRequest;
import com.steel.product.trading.request.DeleteRequest;
import com.steel.product.trading.request.InwardSearchRequest;
import com.steel.product.trading.request.InwardTradingRequest;
import com.steel.product.trading.request.SeqGeneratorRequest;
import com.steel.product.trading.service.InwardTradingService;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.util.Map;
import java.util.List;
import com.steel.product.trading.dto.InwardTradingResponse;
import com.steel.product.trading.service.InwardMrnPdf;
import org.springframework.http.MediaType;
import org.springframework.http.ContentDisposition;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@CrossOrigin
@Tag(name = "Inward Trading", description = "Inward Trading")
public class InwardTradingController {

	@Autowired
	private InwardTradingService inwardTradingService;

    @GetMapping(value = "/inward/{id}/mrn", produces = "application/pdf")
    public ResponseEntity<byte[]> mrn(@PathVariable Integer id) throws com.itextpdf.text.DocumentException {
        InwardSearchRequest request = new InwardSearchRequest();
        request.setInwardId(id); request.setPageNo(1); request.setPageSize(1); request.setSearchText("");
        Object records = inwardTradingService.getInwardList(request).get("content");
        if (!(records instanceof List) || ((List<?>) records).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Inward record not found");
        InwardTradingResponse receipt = (InwardTradingResponse) ((List<?>) records).get(0);
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header("Content-Disposition", ContentDisposition.builder("inline").filename("MRN-" + receipt.getInwardId() + ".pdf").build().toString())
            .body(InwardMrnPdf.render(receipt));
    }

    /** Debit note of a saved inward as a PDF. */
    @GetMapping(value = "/inward/{id}/debit-note", produces = "application/pdf")
    public ResponseEntity<byte[]> debitNote(@PathVariable Integer id) throws com.itextpdf.text.DocumentException {
        InwardSearchRequest request = new InwardSearchRequest();
        request.setInwardId(id); request.setPageNo(1); request.setPageSize(1); request.setSearchText("");
        Object records = inwardTradingService.getInwardList(request).get("content");
        if (!(records instanceof List) || ((List<?>) records).isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Inward record not found");
        InwardTradingResponse inward = (InwardTradingResponse) ((List<?>) records).get(0);
        if (inward.getRecovery() == null || inward.getRecovery().getDebitNoteNo() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No debit note has been raised for this inward");
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
            .header("Content-Disposition", ContentDisposition.builder("inline").filename(inward.getRecovery().getDebitNoteNo() + ".pdf").build().toString())
            .body(com.steel.product.trading.service.DebitNotePdf.render(inward, inward.getRecovery()));
    }

    /** Creates or updates the debit note of a saved inward. Body: { inwardId, userId, recovery }. */
    @PostMapping(value = "/inward/debit-note/save", produces = "application/json")
    public ResponseEntity<Object> saveDebitNote(@RequestBody InwardTradingRequest request) {
        try {
            return ResponseEntity.ok(inwardTradingService.saveDebitNote(request.getInwardId(), request.getRecovery(), request.getUserId()));
        } catch (RuntimeException e) {
            return com.steel.product.trading.exception.TradingErrors.failure("create the debit note", e);
        }
    }

	@PostMapping(value = "/inward/save", produces = "application/json")
	public ResponseEntity<Object> save(@RequestBody InwardTradingRequest inwardTradingRequest) {
		return inwardTradingService.save(inwardTradingRequest);
	}

	@PostMapping(value = "/inward/update", produces = "application/json")
	public ResponseEntity<Object> update(@RequestBody InwardTradingRequest inwardTradingRequest) {
		return inwardTradingService.save(inwardTradingRequest);
	}

	@PostMapping({ "/inward/list" })
	public ResponseEntity<Object> getInwardList(@RequestBody InwardSearchRequest searchPageRequest) {
		Map<String, Object> response = inwardTradingService.getInwardList(searchPageRequest);
		return new ResponseEntity<Object>(response, HttpStatus.OK);
	}

	@PostMapping(value = "/inward/delete", produces = "application/json")
	public ResponseEntity<Object> inwardDelete(@RequestBody DeleteRequest deleteRequest) {
		return inwardTradingService.inwardDelete(deleteRequest);
	}

	@PostMapping(value = "/inward/generateSeq", produces = "application/json")
	public ResponseEntity<Object> generateSeq(@RequestBody SeqGeneratorRequest seqGeneratorRequest) {
		return inwardTradingService.generateSeq(seqGeneratorRequest);
	}

	@PostMapping(value = "/inward/updateSeq", produces = "application/json")
	public ResponseEntity<Object> updateSeq(@RequestBody SeqGeneratorRequest seqGeneratorRequest) {
		return inwardTradingService.updateSeq(seqGeneratorRequest);
	}

	@PostMapping(value = "/document/list", produces = "application/json")
	public ResponseEntity<Object> getDocumentList(BaseRequest req) {
		return inwardTradingService.getDocumentList(req);
	}

	@GetMapping(value = "/inward/purpose/list", produces = "application/json")
	public ResponseEntity<Object> getPurposeList() {
		return inwardTradingService.getPurposeList();
	}

}
