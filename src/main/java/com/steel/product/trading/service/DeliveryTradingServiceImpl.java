package com.steel.product.trading.service;

import com.steel.product.trading.exception.TradingErrors;
import com.steel.product.trading.entity.DCEntity;
import com.steel.product.trading.entity.DOEntity;
import com.steel.product.trading.entity.EQPEntity;
import com.steel.product.trading.repository.DCRepository;
import com.steel.product.trading.repository.DORepository;
import com.steel.product.trading.repository.EQPChildRepository;
import com.steel.product.trading.repository.EQPRepository;
import com.steel.product.trading.request.DcItemQuantity;
import com.steel.product.trading.request.DeleteRequest;
import com.steel.product.trading.request.DeliveryChalanRequest;
import com.steel.product.trading.request.DeliveryOrderRequest;
import com.steel.product.trading.request.DoAllocationLine;
import com.steel.product.trading.entity.EQPChildEntity;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.log4j.Log4j2;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Service
@Log4j2
public class DeliveryTradingServiceImpl implements DeliveryTradingService {

	@Autowired
	DORepository doRepository;
	
	@Autowired
	DCRepository dcRepository;

	@Autowired
	EQPRepository eqpRepository;
	
	@Autowired
	EQPChildRepository childRepository;

	@Autowired
	DoAllocationService allocationService;

	@Autowired
	com.steel.product.trading.repository.DoAllocationRepository allocationRepository;

	@Autowired
	com.steel.product.trading.repository.CommercialTermMasterRepository termRepository;

	@Autowired
	com.steel.product.trading.repository.StockRegisterRepository stockRegister;

	@Override
	@Transactional
	public ResponseEntity<Object> save(DeliveryOrderRequest request) {
		log.debug("In DeliveryTradingServiceImpl.save page ");
		ResponseEntity<Object> response = null;
		HttpHeaders header = new HttpHeaders();
		header.set("Content-Type", "application/json");
		String message = "Delivery Order Details saved successfully..!";
		try {

			EQPEntity eqpEntity = new EQPEntity();
			Optional<EQPEntity> kk1 = eqpRepository.findForDispatchUpdate(request.getEnquiryId());
			if (kk1.isPresent()) {
				eqpEntity = kk1.get();
			} else {
				return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Please enter valid enquiry data\"}", header, HttpStatus.BAD_REQUEST);
			}
			
			// A DO is created from a pushed proforma and edited only while it is still a DO (not after its challan).
			boolean pushedProforma = "PROFORMA".equals(eqpEntity.getCurrentStatus()) && "PENDING_DO".equals(eqpEntity.getProformaStatus());
			if (Boolean.TRUE.equals(eqpEntity.getIsDeleted()) || !(pushedProforma || "DO".equals(eqpEntity.getCurrentStatus()))) {
				String reason = "DC".equals(eqpEntity.getCurrentStatus())
						? "A delivery challan exists for this order. Delete the challan before editing the delivery order."
						: "Push the proforma to dispatch before creating a delivery order.";
				return TradingErrors.body(HttpStatus.CONFLICT, reason, null);
			}

			// Stock allocation: a new DO must pick lots for every item; lots in several godowns split the
			// proforma into one order (and one DO) per godown. An issued DO keeps its godown.
			List<DoAllocationLine> lines = request.getAllocations();
			boolean newOrder = pushedProforma;
			List<EQPEntity> splitOrders = new ArrayList<>();
			Map<Integer, List<DoAllocationLine>> linesByGodown = new HashMap<>();
			EQPEntity balanceOrder = null;
			boolean allocating = (lines != null && !lines.isEmpty()) || newOrder
					|| !allocationService.forEnquiry(eqpEntity.getEnquiryId()).isEmpty();
			if (allocating) {
				String problem = checkAllocationItems(eqpEntity, lines, newOrder);
				if (problem == null) {
					problem = allocationService.validate(lines, eqpEntity.getEnquiryId(), newOrder ? null : request.getFromLocationId());
				}
				if (problem != null) {
					TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
					return TradingErrors.body(HttpStatus.BAD_REQUEST, problem, null);
				}
				// Partial DO: what is not allocated now stays pending in a balance proforma.
				if (newOrder) {
					Map<Integer, BigDecimal> allocatedNow = new HashMap<>();
					for (DoAllocationLine line : lines) allocatedNow.merge(line.getEnquiryChildId(), line.getQtyKg(), BigDecimal::add);
					balanceOrder = allocationService.splitBalance(eqpEntity, allocatedNow,
							tolerancePercent(eqpEntity.getTerms() == null ? null : eqpEntity.getTerms().getWeight()), request.getUserId());
				}
				List<Integer> godowns = allocationService.godowns(lines);
				Integer primary = godowns.contains(request.getFromLocationId()) ? request.getFromLocationId() : godowns.get(0);
				request.setFromLocationId(primary);
				if (godowns.size() > 1) {
					Map<Integer, BigDecimal> perChild = new HashMap<>();
					for (DoAllocationLine line : lines) perChild.merge(line.getEnquiryChildId(), line.getQtyKg(), BigDecimal::add);
					BigDecimal gstPercent = allocationService.gstRate(eqpEntity);
					for (Integer godown : godowns) {
						if (godown.equals(primary)) continue;
						splitOrders.add(allocationService.splitOff(eqpEntity, godown, lines, perChild, request.getUserId()));
					}
					allocationService.keepShare(eqpEntity, primary, lines, perChild, request.getUserId());
					allocationService.reprice(eqpEntity, gstPercent);
				} else {
					for (EQPChildEntity child : eqpEntity.getItemsList()) {
						if (!Boolean.TRUE.equals(child.getIsDeleted())) child.setLocationId(primary);
					}
				}
				eqpRepository.save(eqpEntity);
				for (DoAllocationLine line : lines) linesByGodown.computeIfAbsent(line.getLocationId(), k -> new ArrayList<>()).add(line);
			}

			DOEntity dummydoEntity = new DOEntity();
			List<DOEntity> oldDOEntity = doRepository.findAllEnqIds(request.getEnquiryId());
			if (oldDOEntity!= null && oldDOEntity.size()> 0 ) {
				dummydoEntity = oldDOEntity.get(0);
			}

			DOEntity doEntity = new DOEntity();
			BeanUtils.copyProperties(request, doEntity);
			doEntity.setIsDeleted(false);

			if (dummydoEntity.getDoId() != null && dummydoEntity.getDoId() > 0) {
				doEntity.setDoId( dummydoEntity.getDoId());

				if (dummydoEntity != null && dummydoEntity.getDoId() > 0) {
					doEntity.setUpdatedBy(request.getUserId());
					doEntity.setUpdatedOn(new Date());
					doEntity.setCreatedBy(dummydoEntity.getCreatedBy());
					doEntity.setCreatedOn(dummydoEntity.getCreatedOn());
					doEntity.setEnquiryId(eqpEntity);
					message = "Delivery Order details updated successfully..! ";
				} else {
					return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Please enter valid data\"}", header, HttpStatus.BAD_REQUEST);
				}
			} else {
				if (eqpEntity.getCurrentStatus() == null || (!"PROFORMA".equals(eqpEntity.getCurrentStatus()) || !"PENDING_DO".equals(eqpEntity.getProformaStatus()))) {
					return new ResponseEntity<>( "{\"status\": \"fail\", \"message\": \"Please enter valid enquiry data\"}", header, HttpStatus.BAD_REQUEST);
				}
				doEntity.setCreatedBy(request.getUserId());
				doEntity.setCreatedOn(new Date());
				doEntity.setEnquiryId(eqpEntity);
			}
			// Editing logistics requires a fresh loading approval.
			if ("DO".equals(eqpEntity.getCurrentStatus())) {
				eqpEntity.setdOStatus("DO");
				eqpRepository.save(eqpEntity);
			}
			doEntity.setFromLocationId(request.getFromLocationId());
			doRepository.save(doEntity);
			List<Integer> ids = new ArrayList<>();
			ids.add(eqpEntity.getEnquiryId());
			eqpRepository.updateDOStatus(ids, request.getUserId());
			childRepository.updateChildDOStatus(eqpEntity.getEnquiryId(), request.getUserId());
			if (allocating) {
				allocationService.save(eqpEntity.getEnquiryId(), linesByGodown.getOrDefault(request.getFromLocationId(), new ArrayList<>()),
						request.getUserId());
			}
			// One DO per extra godown, with the same transport details.
			StringBuilder splitNos = new StringBuilder();
			for (EQPEntity order : splitOrders) {
				Integer godown = order.getItemsList().iterator().next().getLocationId();
				DOEntity splitDo = new DOEntity();
				BeanUtils.copyProperties(request, splitDo, "doId");
				splitDo.setDoNo("DO-" + order.getEnquiryId());
				splitDo.setFromLocationId(godown);
				splitDo.setIsDeleted(false);
				splitDo.setCreatedBy(request.getUserId());
				splitDo.setCreatedOn(new Date());
				splitDo.setEnquiryId(order);
				doRepository.save(splitDo);
				List<Integer> splitIds = new ArrayList<>();
				splitIds.add(order.getEnquiryId());
				eqpRepository.updateDOStatus(splitIds, request.getUserId());
				childRepository.updateChildDOStatus(order.getEnquiryId(), request.getUserId());
				allocationService.save(order.getEnquiryId(), linesByGodown.getOrDefault(godown, new ArrayList<>()), request.getUserId());
				splitNos.append(splitNos.length() == 0 ? "" : ", ").append(splitDo.getDoNo());
			}
			if (splitNos.length() > 0) {
				message = "Delivery order saved. Stock comes from " + (splitOrders.size() + 1)
						+ " godowns, so a separate DO was created for each: " + splitNos + ".";
			}
			if (balanceOrder != null) {
				message += " Items without enough stock moved to pending proforma BALANCE PI-"
						+ DoAllocationService.rootNumber(balanceOrder) + " (order " + balanceOrder.getEnquiryId() + ").";
			}
			response = new ResponseEntity<>("{\"status\": \"success\", \"message\": \"" + message + " \", \"enquiryId\": "
					+ eqpEntity.getEnquiryId() + "}", new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
			response = TradingErrors.failure("save the delivery order", e);
		}
		return response;
	}

	private ResponseEntity<Object> invalidDispatchIds(DeleteRequest request, String stage, String label) {
		if (request.getIds() == null || request.getIds().isEmpty()) {
			return TradingErrors.body(HttpStatus.BAD_REQUEST, "Select a " + label + " to delete.", null);
		}
		List<EQPEntity> records = eqpRepository.findAllById(request.getIds());
		if (records.size() != new HashSet<>(request.getIds()).size()
				|| records.stream().anyMatch(r -> Boolean.TRUE.equals(r.getIsDeleted()) || !stage.equals(r.getCurrentStatus()))) {
			String hint = "DO".equals(stage) ? " Delete its delivery challan first if one exists." : "";
			return TradingErrors.body(HttpStatus.BAD_REQUEST, "Only an existing " + label + " can be deleted." + hint + " Refresh the list and try again.", null);
		}
		return null;
	}

	@Override
	@Transactional
	public ResponseEntity<Object> doDelete(DeleteRequest deleteRequest) {
		log.debug("In doDelete page ");
		try {
			ResponseEntity<Object> invalid = invalidDispatchIds(deleteRequest, "DO", "delivery order");
			if (invalid != null) return invalid;
			doRepository.deleteDOMainData(deleteRequest.getIds(), deleteRequest.getUserId());
			allocationService.release(deleteRequest.getIds());
			eqpRepository.deleteDOMainData(deleteRequest.getIds(), deleteRequest.getUserId());
			childRepository.deleteDOChildData(deleteRequest.getIds(), deleteRequest.getUserId());
			return new ResponseEntity<>("{\"status\": \"success\", \"message\": \"Delivery order deleted. The proforma is back in Pending Proformas.\"}", new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
			return TradingErrors.failure("delete the delivery order", e);
		}
	}

	@Override
	@Transactional
	public ResponseEntity<Object> dcDelete(DeleteRequest deleteRequest) {
		log.debug("In dcDelete page ");
		try {
			ResponseEntity<Object> invalid = invalidDispatchIds(deleteRequest, "DC", "delivery challan");
			if (invalid != null) return invalid;
			dcRepository.deleteDCMainData(deleteRequest.getIds(), deleteRequest.getUserId());
			eqpRepository.deleteDCMainData(deleteRequest.getIds(), deleteRequest.getUserId());
			childRepository.deleteDCChildData(deleteRequest.getIds(), deleteRequest.getUserId());
			return new ResponseEntity<>("{\"status\": \"success\", \"message\": \"Delivery challan deleted. The order is back in Delivery Orders.\"}", new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
			return TradingErrors.failure("delete the delivery challan", e);
		}
	}

	@Override
	@Transactional
	public ResponseEntity<Object> dcSave(DeliveryChalanRequest request) {
		log.debug("In DeliveryTradingServiceImpl.dcSave page ");
		ResponseEntity<Object> response = null;
		HttpHeaders header = new HttpHeaders();
		header.set("Content-Type", "application/json");
		String message = "Delivery Chalan Details saved successfully..!";
		try {

			EQPEntity eqpEntity = new EQPEntity();
			Optional<EQPEntity> kk1 = eqpRepository.findForDispatchUpdate(request.getEnquiryId());
			if (kk1.isPresent()) {
				eqpEntity = kk1.get();
			} else {
				return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Please enter valid enquiry data\"}", header, HttpStatus.BAD_REQUEST);
			}
			
			DCEntity dummydoEntity = new DCEntity();
			List<DCEntity> oldDOEntity = dcRepository.findAllEnqIds(request.getEnquiryId());
			if (oldDOEntity!= null && oldDOEntity.size()> 0 ) {
				dummydoEntity = oldDOEntity.get(0);
			}

			DCEntity doEntity = new DCEntity();
			BeanUtils.copyProperties(request, doEntity);
			doEntity.setIsDeleted(false);

			if (dummydoEntity.getDcId() != null && dummydoEntity.getDcId() > 0) {
				doEntity.setDcId( dummydoEntity.getDcId());

				if (dummydoEntity != null && dummydoEntity.getDcId() > 0) {
					doEntity.setUpdatedBy(request.getUserId());
					doEntity.setUpdatedOn(new Date());
					doEntity.setCreatedBy(dummydoEntity.getCreatedBy());
					doEntity.setCreatedOn(dummydoEntity.getCreatedOn());
					doEntity.setEnquiryId(eqpEntity);
					message = "Delivery Chalan details updated successfully..! ";
				} else {
					return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Please enter valid data\"}", header, HttpStatus.BAD_REQUEST);
				}
			} else {
				if (!"DO".equals(eqpEntity.getCurrentStatus()) || !"APPROVED".equals(eqpEntity.getdOStatus())) {
					return new ResponseEntity<>( "{\"status\": \"fail\", \"message\": \"Approve delivery order loading before creating a challan.\"}", header, HttpStatus.CONFLICT);
				}
				doEntity.setCreatedBy(request.getUserId());
				doEntity.setCreatedOn(new Date());
				doEntity.setEnquiryId(eqpEntity);
			}
			if (request.getItems() != null) {
				for (DcItemQuantity item : request.getItems()) {
					if (item == null || item.getEnquiryChildId() == null || item.getQty1() == null || item.getQty1().signum() <= 0
							|| (item.getQty2() != null && item.getQty2().signum() < 0)) {
						TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
						return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Enter a quantity greater than 0 for every item.\"}", header, HttpStatus.BAD_REQUEST);
					}
				}
			}
			dcRepository.save(doEntity);
			List<Integer> ids = new ArrayList<>();
			ids.add(eqpEntity.getEnquiryId());
			eqpRepository.updateDCStatus(ids, request.getUserId());
			childRepository.updateChildDCStatus(eqpEntity.getEnquiryId(), request.getUserId());
			if (request.getItems() != null) {
				for (DcItemQuantity item : request.getItems()) {
					if (childRepository.updateDcQuantity(eqpEntity.getEnquiryId(), item.getEnquiryChildId(), item.getQty1(), item.getQty2(), request.getUserId()) == 0) {
						TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
						return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"An item on this challan was not found in the enquiry.\"}", header, HttpStatus.BAD_REQUEST);
					}
				}
			}
			response = new ResponseEntity<>("{\"status\": \"success\", \"message\": \"" + message + " \"}", new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
			response = TradingErrors.failure("save the delivery challan", e);
		}
		return response;
	}

	/** Every allocation must point at a live item of the order, and every live item needs stock. */
	/**
	 * @param partialAllowed a new DO may leave items (or part of them) unallocated: they go to a balance proforma
	 */
	private String checkAllocationItems(EQPEntity order, List<DoAllocationLine> lines, boolean partialAllowed) {
		if (lines == null || lines.isEmpty())
			return partialAllowed ? "Allocate stock for at least one item before generating the DO."
					: "Allocate stock from a godown for every item before generating the DO.";
		Map<Integer, EQPChildEntity> live = new HashMap<>();
		for (EQPChildEntity child : order.getItemsList()) {
			if (!Boolean.TRUE.equals(child.getIsDeleted())) live.put(child.getEnquiryChildId(), child);
		}
		Map<Integer, BigDecimal> allocated = new HashMap<>();
		for (DoAllocationLine line : lines) {
			EQPChildEntity child = line == null ? null : live.get(line.getEnquiryChildId());
			if (child == null) return "An allocated item is not on this order. Refresh and try again.";
			line.setItemId(child.getItemId());
			if (line.getQtyKg() != null) allocated.merge(child.getEnquiryChildId(), line.getQtyKg(), BigDecimal::add);
		}
		BigDecimal tolerance = tolerancePercent(order.getTerms() == null ? null : order.getTerms().getWeight());
		for (EQPChildEntity child : live.values()) {
			BigDecimal total = allocated.getOrDefault(child.getEnquiryChildId(), BigDecimal.ZERO);
			if (total.signum() <= 0) {
				if (partialAllowed) continue;
				return "Allocate stock for every item (item " + child.getItemId() + " has none).";
			}
			BigDecimal ordered = DoAllocationService.weightKg(child);
			if (ordered.signum() > 0) {
				BigDecimal limit = ordered.multiply(BigDecimal.ONE.add(tolerance.movePointLeft(2)));
				if (total.compareTo(limit.add(new BigDecimal("0.001"))) > 0)
					return "Allocated " + total.stripTrailingZeros().toPlainString() + " KG for item " + child.getItemId()
							+ " is more than ordered " + ordered.stripTrailingZeros().toPlainString() + " KG + "
							+ tolerance.stripTrailingZeros().toPlainString() + "%.";
			}
		}
		return null;
	}

	/** Tolerance % from the order's weight restriction text (e.g. "±0.5%"); 1% when none is written. */
	static BigDecimal tolerancePercent(String weightTerm) {
		java.util.regex.Matcher match = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*%").matcher(weightTerm == null ? "" : weightTerm);
		return match.find() ? new BigDecimal(match.group(1)) : BigDecimal.ONE;
	}

	/**
	 * Delivery order straight from stock: creates the order (items at the given selling rate, priced with
	 * the tax type) and then its DO through the normal DO save, so approval, DC and stock follow as usual.
	 */
	@Override
	@Transactional
	public ResponseEntity<Object> directSave(com.steel.product.trading.request.DirectDoRequest request) {
		try {
			if (!allocationRepository.customerExists(request.getBillToCustomerId()))
				return TradingErrors.body(HttpStatus.BAD_REQUEST, "Select the bill-to customer.", null);
			if (request.getFromLocationId() == null || !stockRegister.locationExists(request.getFromLocationId()))
				return TradingErrors.body(HttpStatus.BAD_REQUEST, "Select the dispatch godown.", null);
			if (request.getItems() == null || request.getItems().isEmpty())
				return TradingErrors.body(HttpStatus.BAD_REQUEST, "Add at least one item from stock.", null);
			if (request.getDeliveryDate() == null)
				return TradingErrors.body(HttpStatus.BAD_REQUEST, "Enter the delivery date.", null);

			List<DoAllocationLine> lines = new ArrayList<>();
			for (com.steel.product.trading.request.DirectDoRequest.Line item : request.getItems()) {
				if (item == null || item.getItemId() == null)
					return TradingErrors.body(HttpStatus.BAD_REQUEST, "Pick an item for every line.", null);
				if (item.getRate() == null || item.getRate().signum() <= 0)
					return TradingErrors.body(HttpStatus.BAD_REQUEST, "Enter a rate per KG greater than 0 for every item.", null);
				DoAllocationLine line = new DoAllocationLine();
				line.setItemId(item.getItemId());
				line.setStockId(item.getStockId());
				line.setQtyKg(item.getQtyKg());
				line.setPieces(item.getPieces());
				lines.add(line);
			}
			String problem = allocationService.validate(lines, null, request.getFromLocationId());
			if (problem != null) return TradingErrors.body(HttpStatus.BAD_REQUEST, problem, null);

			com.steel.product.trading.entity.CommercialTermMasterEntity tax = taxTerm(request);
			if (tax == null)
				return TradingErrors.body(HttpStatus.BAD_REQUEST, "Select the tax type (add an active TAX_TYPE term with a rate).", null);

			Date now = new Date();
			Integer userId = request.getUserId();
			EQPEntity order = new EQPEntity();
			order.setEnqCustomerId(request.getBillToCustomerId());
			order.setQuoteCustomerId(request.getBillToCustomerId());
			order.setEnqEnquiryFrom("DIRECT DO");
			order.setQuoteEnquiryFrom("DIRECT DO");
			order.setEnqEnquiryDate(now);
			order.setQuoteEnquiryDate(now);
			order.setEnqValue(BigDecimal.ZERO);
			order.setEnqStatus("ENQUIRY");
			order.setQuoteStatus("QUOTE");
			order.setProformaStatus("PENDING_DO");
			order.setCurrentStatus("PROFORMA");
			order.setIsDeleted(false);
			order.setCreatedBy(userId);
			order.setCreatedOn(now);
			order.setProformaCreatedBy(userId);
			order.setProformaCreatedOn(now);
			String deliveryDate = new java.text.SimpleDateFormat("yyyy-MM-dd").format(request.getDeliveryDate());
			List<EQPChildEntity> children = new ArrayList<>();
			for (int index = 0; index < lines.size(); index++) {
				DoAllocationLine line = lines.get(index);
				com.steel.product.trading.request.DirectDoRequest.Line item = request.getItems().get(index);
				Map<String, String> material = allocationRepository.material(line.getItemId());
				EQPChildEntity child = new EQPChildEntity();
				child.setItemId(line.getItemId());
				child.setItemSpecs(material.get("grade") == null ? "" : "Grade: " + material.get("grade"));
				child.setMake(material.get("make") == null ? "" : material.get("make"));
				child.setAltMake("");
				child.setQty1(line.getQtyKg());
				child.setUnit1("KG");
				if (line.getPieces() != null) {
					child.setQty2(BigDecimal.valueOf(line.getPieces()));
					child.setUnit2("PC");
				}
				child.setRate(item.getRate());
				child.setChargeableUnit("KG");
				child.setAmount(line.getQtyKg().multiply(item.getRate()).setScale(2, java.math.RoundingMode.HALF_UP));
				child.setLocationId(request.getFromLocationId());
				child.setEstimateDeliveryDate(deliveryDate);
				child.setRemarks(item.getRemarks() == null ? "" : item.getRemarks().trim());
				child.setShipToKey(request.getShipToKey());
				child.setShipToAddress(request.getShipToAddress());
				child.setShipToState(request.getShipToState());
				child.setStatus("PROFORMA");
				child.setIsDeleted(false);
				child.setCreatedBy(userId);
				child.setCreatedOn(now);
				child.setProformaCreatedBy(userId);
				child.setProformaCreatedOn(now);
				order.addItem(child);
				children.add(child);
			}
			com.steel.product.trading.entity.EQPTermsEntity terms = new com.steel.product.trading.entity.EQPTermsEntity();
			BigDecimal loading = request.getLoadingCharges() == null ? BigDecimal.ZERO : request.getLoadingCharges().max(BigDecimal.ZERO);
			BigDecimal transport = request.getTransportCharges() == null ? BigDecimal.ZERO : request.getTransportCharges().max(BigDecimal.ZERO);
			terms.setPaymentMethod("");
			terms.setWeight("");
			terms.setLoading(loading.signum() > 0 ? "YES" : "NO");
			terms.setTransportMethod(transport.signum() > 0 ? "YES" : "NO");
			terms.setOtherChargesMethod("");
			terms.setTaxMethod(tax.getTermName());
			terms.setValidity("");
			terms.setRemarks(request.getRemarks() == null ? "" : request.getRemarks().trim());
			terms.setLoadinge200PerTon(loading);
			terms.setLoadingQty(BigDecimal.ZERO);
			terms.setLoadingRate(BigDecimal.ZERO);
			terms.setTransportCharges(transport);
			terms.setTransportQty(BigDecimal.ZERO);
			terms.setTransportRate(BigDecimal.ZERO);
			terms.setOtherCharges(BigDecimal.ZERO);
			terms.setStatus("PROFORMA");
			terms.setIsDeleted(false);
			terms.setProformaCreatedBy(userId);
			terms.setProformaCreatedOn(now);
			terms.setEnquiryId(order);
			order.setTerms(terms);
			allocationService.reprice(order, tax.getTaxRate() == null ? BigDecimal.ZERO : tax.getTaxRate());
			order.setEnqQty(order.getQuoteQty());
			EQPEntity saved = eqpRepository.save(order);
			for (int index = 0; index < lines.size(); index++) lines.get(index).setEnquiryChildId(children.get(index).getEnquiryChildId());

			DeliveryOrderRequest delivery = new DeliveryOrderRequest();
			BeanUtils.copyProperties(request, delivery, "allocations", "doId");
			delivery.setEnquiryId(saved.getEnquiryId());
			if (delivery.getDoNo() == null || delivery.getDoNo().trim().isEmpty()) delivery.setDoNo("DO-" + saved.getEnquiryId());
			if (delivery.getDoDate() == null) delivery.setDoDate(now);
			delivery.setAllocations(lines);
			ResponseEntity<Object> result = save(delivery);
			if (!result.getStatusCode().is2xxSuccessful()) {
				TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
				return result;
			}
			return new ResponseEntity<>("{\"status\": \"success\", \"message\": \"Delivery order " + delivery.getDoNo()
					+ " created from stock.\", \"enquiryId\": " + saved.getEnquiryId() + "}", new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
			return TradingErrors.failure("create the delivery order", e);
		}
	}

	/** The chosen tax type, else the active one whose scope matches the godown and customer states. */
	private com.steel.product.trading.entity.CommercialTermMasterEntity taxTerm(com.steel.product.trading.request.DirectDoRequest request) {
		if (request.getTaxTermId() != null) {
			return termRepository.findById(request.getTaxTermId())
					.filter(t -> "TAX_TYPE".equals(t.getTermType()) && !Boolean.TRUE.equals(t.getIsDeleted())).orElse(null);
		}
		String from = allocationRepository.locationState(request.getFromLocationId());
		// Ship To state when a delivery location was picked, else the customer's own state.
		String to = request.getShipToState() != null && !request.getShipToState().trim().isEmpty()
				? request.getShipToState().trim().toUpperCase()
				: allocationRepository.customerState(request.getBillToCustomerId());
		if (from == null || to == null) return null;
		String scope = from.equals(to) ? "INTRA_STATE" : "INTER_STATE";
		return termRepository.findAll().stream()
				.filter(t -> "TAX_TYPE".equals(t.getTermType()) && !Boolean.TRUE.equals(t.getIsDeleted()) && scope.equals(t.getTaxScope()))
				.sorted(java.util.Comparator.comparing(t -> t.getSortOrder() == null ? Integer.MAX_VALUE : t.getSortOrder()))
				.findFirst().orElse(null);
	}

}
