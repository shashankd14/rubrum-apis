package com.steel.product.trading.controller;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.steel.product.trading.exception.TradingErrors;
import com.steel.product.trading.repository.InwardVehicleRepository;

import io.swagger.v3.oas.annotations.tags.Tag;

/** Inward vehicle entry: vehicle, weighbridge weighment and the invoices it carried (each received as an inward). */
@RestController
@CrossOrigin
@Tag(name = "Inward vehicle entry", description = "Weighbridge-first inward: vehicle, gross / tare weight and its invoices")
public class InwardVehicleController {

	private static final String NOT_SET_UP = "Vehicle entry is not set up on this database yet (run migration V22__inward_vehicle_entry.sql).";

	private final InwardVehicleRepository vehicles;

	public InwardVehicleController(InwardVehicleRepository vehicles) {
		this.vehicles = vehicles;
	}

	/** Body: vehicleEntryId (to update), vehicleNo, weighbridgeId, locationId, entryDate, grossKg, tareKg,
	 * weighmentSlipNo, weighmentSlipsJson (uploaded slips), remarks, invoices (list of invoice numbers), userId. */
	@PostMapping(value = "/inward/vehicle/save", produces = "application/json")
	public ResponseEntity<Object> save(@RequestBody Map<String, Object> body) {
		try {
			int id = vehicles.save(body, userId(body));
			Map<String, Object> result = new LinkedHashMap<>();
			result.put("status", "success");
			result.put("message", "Vehicle entry saved.");
			result.put("entry", vehicles.load(id));
			return ResponseEntity.ok(result);
		} catch (BadSqlGrammarException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, NOT_SET_UP, null);
		} catch (Exception e) {
			return TradingErrors.failure("save the vehicle entry", e);
		}
	}

	@GetMapping(value = "/inward/vehicle/{id}", produces = "application/json")
	public ResponseEntity<Object> load(@PathVariable Integer id) {
		try {
			Map<String, Object> entry = vehicles.load(id);
			if (entry == null) return TradingErrors.body(HttpStatus.NOT_FOUND, "This vehicle entry does not exist.", null);
			return ResponseEntity.ok(entry);
		} catch (BadSqlGrammarException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, NOT_SET_UP, null);
		} catch (Exception e) {
			return TradingErrors.failure("load the vehicle entry", e);
		}
	}

	/** Body: searchText (vehicle or invoice number), pageNo, pageSize. */
	@PostMapping(value = "/inward/vehicle/list", produces = "application/json")
	public ResponseEntity<Object> list(@RequestBody Map<String, Object> body) {
		try {
			return ResponseEntity.ok(vehicles.list(body.get("searchText") == null ? "" : String.valueOf(body.get("searchText")),
					number(body.get("pageNo"), 1), number(body.get("pageSize"), 10)));
		} catch (BadSqlGrammarException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, NOT_SET_UP, null);
		} catch (Exception e) {
			return TradingErrors.failure("load the vehicle entries", e);
		}
	}

	/** Body: vehicleEntryId, invoiceNo, inwardId — called after the invoice's inward is saved. */
	@PostMapping(value = "/inward/vehicle/link", produces = "application/json")
	public ResponseEntity<Object> link(@RequestBody Map<String, Object> body) {
		try {
			int id = number(body.get("vehicleEntryId"), 0);
			int inwardId = number(body.get("inwardId"), 0);
			if (id <= 0 || inwardId <= 0) throw new IllegalArgumentException("Vehicle entry and inward are required.");
			vehicles.link(id, body.get("invoiceNo") == null ? "" : String.valueOf(body.get("invoiceNo")), inwardId);
			Map<String, Object> result = new LinkedHashMap<>();
			result.put("status", "success");
			result.put("entry", vehicles.load(id));
			return ResponseEntity.ok(result);
		} catch (BadSqlGrammarException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, NOT_SET_UP, null);
		} catch (Exception e) {
			return TradingErrors.failure("link the inward to the vehicle", e);
		}
	}

	@PostMapping(value = "/inward/vehicle/delete", produces = "application/json")
	public ResponseEntity<Object> delete(@RequestBody Map<String, Object> body) {
		try {
			int id = number(body.get("vehicleEntryId"), 0);
			if (id <= 0) throw new IllegalArgumentException("Vehicle entry is required.");
			vehicles.delete(id, userId(body));
			Map<String, Object> result = new LinkedHashMap<>();
			result.put("status", "success");
			result.put("message", "Vehicle entry deleted.");
			return ResponseEntity.ok(result);
		} catch (BadSqlGrammarException e) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, NOT_SET_UP, null);
		} catch (Exception e) {
			return TradingErrors.failure("delete the vehicle entry", e);
		}
	}

	private static Integer userId(Map<String, Object> body) {
		return body.get("userId") instanceof Number ? ((Number) body.get("userId")).intValue() : null;
	}

	private static int number(Object value, int fallback) {
		if (value instanceof Number) return ((Number) value).intValue();
		try {
			return value == null ? fallback : Integer.parseInt(String.valueOf(value).trim());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}
}
