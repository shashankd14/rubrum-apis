package com.steel.product.trading.controller;

import com.steel.product.trading.request.DeleteRequest;
import com.steel.product.trading.request.DeliveryChalanRequest;
import com.steel.product.trading.request.DeliveryOrderRequest;
import com.steel.product.trading.service.DeliveryTradingService;

import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@CrossOrigin
@Tag(name = "Delivery Trading Details", description = "Delivery Trading Details")
public class DeliveryTradingController {

	@Autowired
	private DeliveryTradingService deliveryTradingService;

	@Autowired
	private com.steel.product.trading.service.DoAllocationService allocationService;

	/** Delivery order straight from godown stock (no enquiry / quotation / proforma). */
	@PostMapping(value = "/do/direct", produces = "application/json")
	public ResponseEntity<Object> direct(@RequestBody com.steel.product.trading.request.DirectDoRequest request) {
		return deliveryTradingService.directSave(request);
	}

	/**
	 * Stock lots of the given items, oldest first, with what is still free to allocate.
	 * Body: { itemIds: [..], locationId?: godown, enquiryId?: order being edited (its own allocations stay free) }.
	 */
	@PostMapping(value = "/dispatch/stock-lots", produces = "application/json")
	public ResponseEntity<Object> stockLots(@RequestBody java.util.Map<String, Object> body) {
		java.util.List<Integer> itemIds = new java.util.ArrayList<>();
		Object ids = body.get("itemIds");
		if (ids instanceof java.util.Collection) {
			for (Object id : (java.util.Collection<?>) ids) {
				if (id instanceof Number) itemIds.add(((Number) id).intValue());
			}
		}
		Integer locationId = body.get("locationId") instanceof Number ? ((Number) body.get("locationId")).intValue() : null;
		Integer enquiryId = body.get("enquiryId") instanceof Number ? ((Number) body.get("enquiryId")).intValue() : null;
		try {
			return ResponseEntity.ok(allocationService.lots(itemIds, locationId, enquiryId));
		} catch (Exception e) {
			// Logged with the cause; the screen shows a short message.
			return com.steel.product.trading.exception.TradingErrors.failure("load the godown stock", e);
		}
	}

	@PostMapping(value = "/do/save", produces = "application/json")
	public ResponseEntity<Object> save(@RequestBody DeliveryOrderRequest eqpRequest) {
		return deliveryTradingService.save(eqpRequest);
	}

	@PostMapping(value = "/do/update", produces = "application/json")
	public ResponseEntity<Object> update(@RequestBody DeliveryOrderRequest eqpRequest) {
		return deliveryTradingService.save(eqpRequest);
	}

	@PostMapping(value = "/do/delete", produces = "application/json")
	public ResponseEntity<Object> doDelete(@RequestBody DeleteRequest deleteRequest) {
		return deliveryTradingService.doDelete(deleteRequest);
	}
	
	// Delivery Chalan
	@PostMapping(value = "/dc/save", produces = "application/json")
	public ResponseEntity<Object> dcSave(@RequestBody DeliveryChalanRequest eqpRequest) {
		return deliveryTradingService.dcSave(eqpRequest);
	}

	@PostMapping(value = "/dc/update", produces = "application/json")
	public ResponseEntity<Object> dcUpdate(@RequestBody DeliveryChalanRequest eqpRequest) {
		return deliveryTradingService.dcSave(eqpRequest);
	}

	@PostMapping(value = "/dc/delete", produces = "application/json")
	public ResponseEntity<Object> dcDelete(@RequestBody DeleteRequest deleteRequest) {
		return deliveryTradingService.dcDelete(deleteRequest);
	}
}
