package com.steel.product.trading.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import com.steel.product.trading.dto.StockLot;
import com.steel.product.trading.entity.EQPChildEntity;
import com.steel.product.trading.entity.EQPEntity;
import com.steel.product.trading.entity.EQPTermsEntity;
import com.steel.product.trading.repository.DoAllocationRepository;
import com.steel.product.trading.repository.EQPRepository;
import com.steel.product.trading.repository.StockRegisterRepository;
import com.steel.product.trading.request.DoAllocationLine;

/**
 * Lot-wise allocation of stock to a delivery order, and the godown-wise split of a proforma whose
 * stock is picked from more than one godown (one order, and so one DO, per godown).
 */
@Service
public class DoAllocationService {

	private static final BigDecimal TOLERANCE_KG = new BigDecimal("0.001");
	private static final BigDecimal THOUSAND = BigDecimal.valueOf(1000);
	private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

	private final DoAllocationRepository allocations;
	private final StockRegisterRepository stock;
	private final EQPRepository enquiries;

	public DoAllocationService(DoAllocationRepository allocations, StockRegisterRepository stock, EQPRepository enquiries) {
		this.allocations = allocations;
		this.stock = stock;
		this.enquiries = enquiries;
	}

	public List<StockLot> lots(Collection<Integer> itemIds, Integer locationId, Integer excludeEnquiryId) {
		return allocations.lots(itemIds, locationId, excludeEnquiryId);
	}

	public List<DoAllocationLine> forEnquiry(Integer enquiryId) {
		return allocations.forEnquiry(enquiryId);
	}

	public void release(Collection<Integer> enquiryIds) {
		allocations.release(enquiryIds);
	}

	/**
	 * Checks the lines against the lots and fills in each line's item, godown and pieces from its lot.
	 * Returns a message for the user when something is wrong, else null.
	 *
	 * @param onlyLocationId when set, every lot must be in this godown (direct DO / an issued DO)
	 */
	public String validate(List<DoAllocationLine> lines, Integer excludeEnquiryId, Integer onlyLocationId) {
		if (lines == null || lines.isEmpty()) return "Allocate stock from a godown for every item.";
		Set<Integer> itemIds = new HashSet<>();
		for (DoAllocationLine line : lines) {
			if (line == null || line.getStockId() == null || line.getStockId().trim().isEmpty())
				return "Pick a stock lot for every allocation.";
			if (line.getQtyKg() == null || line.getQtyKg().signum() <= 0)
				return "Enter an allocated quantity greater than 0 KG for every lot.";
			if (line.getItemId() != null) itemIds.add(line.getItemId());
		}
		if (itemIds.isEmpty()) return "Pick the item for every allocation.";
		Map<String, StockLot> lots = new HashMap<>();
		for (StockLot lot : allocations.lots(itemIds, null, excludeEnquiryId)) lots.put(lot.getStockId(), lot);

		Map<String, BigDecimal> perLot = new LinkedHashMap<>();
		Map<Integer, BigDecimal> perItem = new LinkedHashMap<>();
		for (DoAllocationLine line : lines) {
			StockLot lot = lots.get(line.getStockId().trim());
			if (lot == null || !lot.getItemId().equals(line.getItemId()))
				return "Stock lot " + line.getStockId() + " is not available for this item. Refresh the stock and try again.";
			if (onlyLocationId != null && !onlyLocationId.equals(lot.getLocationId()))
				return "Lot " + lot.getStockId() + " is in " + lot.getLocationName() + ". Allocate stock from the dispatch godown only.";
			line.setStockId(lot.getStockId());
			line.setLocationId(lot.getLocationId());
			line.setQtyKg(line.getQtyKg().setScale(3, RoundingMode.HALF_UP));
			if (line.getPieces() == null && lot.getKgPerPiece() != null && lot.getKgPerPiece().signum() > 0) {
				line.setPieces(Math.max(1, line.getQtyKg().divide(lot.getKgPerPiece(), 0, RoundingMode.HALF_UP).intValue()));
			}
			perLot.merge(lot.getStockId(), line.getQtyKg(), BigDecimal::add);
			perItem.merge(line.getItemId(), line.getQtyKg(), BigDecimal::add);
		}
		for (Map.Entry<String, BigDecimal> entry : perLot.entrySet()) {
			StockLot lot = lots.get(entry.getKey());
			if (entry.getValue().compareTo(lot.getAvailableKg().add(TOLERANCE_KG)) > 0)
				return "Only " + kg(lot.getAvailableKg()) + " KG is free in lot " + lot.getStockId() + " (" + lot.getLocationName()
						+ "). Reduce the quantity or pick another lot.";
		}
		// Older challans are not linked to lots, so also keep within the item's overall free stock.
		Map<Integer, BigDecimal> available = stock.availableKgByItem(perItem.keySet());
		Map<Integer, BigDecimal> held = allocations.heldOnOpenOrders(perItem.keySet(), excludeEnquiryId);
		for (Map.Entry<Integer, BigDecimal> entry : perItem.entrySet()) {
			BigDecimal free = available.getOrDefault(entry.getKey(), BigDecimal.ZERO)
					.subtract(held.getOrDefault(entry.getKey(), BigDecimal.ZERO));
			if (entry.getValue().compareTo(free.add(TOLERANCE_KG)) > 0) {
				String name = lots.values().stream().filter(l -> entry.getKey().equals(l.getItemId())).map(StockLot::getItemName)
						.findFirst().orElse("this item");
				return "Only " + kg(free.max(BigDecimal.ZERO)) + " KG of " + name + " is free in stock after other orders.";
			}
		}
		return null;
	}

	public void save(Integer enquiryId, List<DoAllocationLine> lines, Integer userId) {
		allocations.replace(enquiryId, lines, userId);
	}

	/** Godowns used by the lines, the most-allocated first. */
	public List<Integer> godowns(List<DoAllocationLine> lines) {
		Map<Integer, BigDecimal> totals = new HashMap<>();
		for (DoAllocationLine line : lines) totals.merge(line.getLocationId(), line.getQtyKg(), BigDecimal::add);
		return totals.entrySet().stream().sorted((a, b) -> b.getValue().compareTo(a.getValue())).map(Map.Entry::getKey)
				.collect(Collectors.toList());
	}

	/**
	 * Moves the lines allocated from {@code godown} into a new order split off {@code parent}.
	 * Quantities and amounts are shared between the orders in the ratio of the allocated weight, so the
	 * proforma's total value is unchanged. Loading / transport / other charges stay on the parent.
	 * The caller re-prices the parent with {@link #reprice} once every godown has been split off.
	 *
	 * @return the new order (saved, with its item ids), lines re-pointed to its items
	 */
	public EQPEntity splitOff(EQPEntity parent, Integer godown, List<DoAllocationLine> lines, Map<Integer, BigDecimal> allocatedPerChild,
			Integer userId) {
		EQPEntity order = new EQPEntity();
		BeanUtils.copyProperties(parent, order, "enquiryId", "itemsList", "terms", "createdOn", "updatedOn", "isDeleted");
		order.setIsDeleted(false);
		order.setEnqEnquiryFrom("SPLIT PI-" + parent.getEnquiryId());
		order.setCurrentStatus("PROFORMA");
		order.setProformaStatus("PENDING_DO");
		order.setdOStatus(null);
		order.setdCStatus(null);
		order.setCreatedBy(userId);
		order.setCreatedOn(new Date());

		Map<Integer, EQPChildEntity> byId = new HashMap<>();
		for (EQPChildEntity child : parent.getItemsList()) byId.put(child.getEnquiryChildId(), child);
		Map<Integer, BigDecimal> here = new LinkedHashMap<>();
		Map<Integer, Integer> piecesHere = new HashMap<>();
		for (DoAllocationLine line : lines) {
			if (!godown.equals(line.getLocationId())) continue;
			here.merge(line.getEnquiryChildId(), line.getQtyKg(), BigDecimal::add);
			if (line.getPieces() != null) piecesHere.merge(line.getEnquiryChildId(), line.getPieces(), Integer::sum);
		}
		Map<Integer, EQPChildEntity> created = new LinkedHashMap<>();
		for (Map.Entry<Integer, BigDecimal> entry : here.entrySet()) {
			EQPChildEntity source = byId.get(entry.getKey());
			BigDecimal ratio = entry.getValue().divide(allocatedPerChild.get(entry.getKey()), 8, RoundingMode.HALF_UP);
			EQPChildEntity item = new EQPChildEntity();
			BeanUtils.copyProperties(source, item, "enquiryChildId", "enquiryId", "createdOn", "updatedOn");
			applyShare(item, source, ratio, piecesHere.get(entry.getKey()));
			item.setLocationId(godown);
			item.setStatus("PROFORMA");
			item.setIsDeleted(false);
			item.setCreatedBy(userId);
			item.setCreatedOn(new Date());
			order.addItem(item);
			created.put(entry.getKey(), item);
		}
		EQPTermsEntity terms = new EQPTermsEntity();
		if (parent.getTerms() != null) {
			BeanUtils.copyProperties(parent.getTerms(), terms, "termsId", "enquiryId", "quoteCreatedOn", "quoteUpdatedOn",
					"proformaCreatedOn", "proformaUpdatedOn");
		}
		terms.setLoading("NO");
		terms.setTransportMethod("NO");
		terms.setLoadinge200PerTon(BigDecimal.ZERO);
		terms.setLoadingQty(BigDecimal.ZERO);
		terms.setLoadingRate(BigDecimal.ZERO);
		terms.setTransportCharges(BigDecimal.ZERO);
		terms.setTransportQty(BigDecimal.ZERO);
		terms.setTransportRate(BigDecimal.ZERO);
		terms.setOtherCharges(BigDecimal.ZERO);
		terms.setIsDeleted(false);
		terms.setStatus("PROFORMA");
		terms.setProformaCreatedBy(userId);
		terms.setProformaCreatedOn(new Date());
		terms.setEnquiryId(order);
		order.setTerms(terms);
		reprice(order, gstRate(parent));
		EQPEntity saved = enquiries.save(order);
		allocations.setParent(saved.getEnquiryId(), parent.getEnquiryId());

		// Point the moved allocation lines at the new order's items.
		for (DoAllocationLine line : lines) {
			if (!godown.equals(line.getLocationId())) continue;
			line.setEnquiryChildId(created.get(line.getEnquiryChildId()).getEnquiryChildId());
		}
		return saved;
	}

	/**
	 * Partial DO: the quantity not allocated now (an item with no stock, or less than ordered beyond the
	 * weight tolerance) moves to a new balance order that stays a pending proforma, linked to {@code parent}.
	 * The parent keeps only the allocated quantity. Call before the godown split.
	 *
	 * @return the balance order, or null when everything was allocated
	 */
	public EQPEntity splitBalance(EQPEntity parent, Map<Integer, BigDecimal> allocatedPerChild, BigDecimal tolerancePercent, Integer userId) {
		BigDecimal gstPercent = gstRate(parent);
		EQPEntity balance = new EQPEntity();
		BeanUtils.copyProperties(parent, balance, "enquiryId", "itemsList", "terms", "createdOn", "updatedOn", "isDeleted");
		balance.setIsDeleted(false);
		balance.setEnqEnquiryFrom("BALANCE PI-" + rootNumber(parent));
		balance.setCurrentStatus("PROFORMA");
		balance.setProformaStatus("PENDING_DO");
		balance.setdOStatus(null);
		balance.setdCStatus(null);
		balance.setCreatedBy(userId);
		balance.setCreatedOn(new Date());

		BigDecimal keepFloor = BigDecimal.ONE.subtract(tolerancePercent.movePointLeft(2));
		for (EQPChildEntity child : parent.getItemsList()) {
			if (Boolean.TRUE.equals(child.getIsDeleted())) continue;
			BigDecimal ordered = weightKg(child);
			BigDecimal allocated = allocatedPerChild.getOrDefault(child.getEnquiryChildId(), BigDecimal.ZERO);
			BigDecimal shareLeft;
			if (allocated.signum() <= 0) {
				shareLeft = BigDecimal.ONE;
			} else if (ordered.signum() > 0 && allocated.compareTo(ordered.multiply(keepFloor).subtract(TOLERANCE_KG)) < 0) {
				shareLeft = ordered.subtract(allocated).divide(ordered, 8, RoundingMode.HALF_UP);
			} else {
				continue;
			}
			EQPChildEntity item = new EQPChildEntity();
			BeanUtils.copyProperties(child, item, "enquiryChildId", "enquiryId", "createdOn", "updatedOn");
			applyShare(item, child, shareLeft, null);
			item.setStatus("PROFORMA");
			item.setIsDeleted(false);
			item.setCreatedBy(userId);
			item.setCreatedOn(new Date());
			balance.addItem(item);

			if (shareLeft.compareTo(BigDecimal.ONE) == 0) {
				child.setIsDeleted(true);
			} else {
				EQPChildEntity original = new EQPChildEntity();
				BeanUtils.copyProperties(child, original);
				applyShare(child, original, allocated.divide(ordered, 8, RoundingMode.HALF_UP), null);
			}
			child.setUpdatedBy(userId);
			child.setUpdatedOn(new Date());
		}
		if (balance.getItemsList() == null || balance.getItemsList().isEmpty()) return null;

		EQPTermsEntity terms = new EQPTermsEntity();
		if (parent.getTerms() != null) {
			BeanUtils.copyProperties(parent.getTerms(), terms, "termsId", "enquiryId", "quoteCreatedOn", "quoteUpdatedOn",
					"proformaCreatedOn", "proformaUpdatedOn");
		}
		// Loading / transport / other charges stay with the delivery going out now.
		terms.setLoading("NO");
		terms.setTransportMethod("NO");
		terms.setLoadinge200PerTon(BigDecimal.ZERO);
		terms.setLoadingQty(BigDecimal.ZERO);
		terms.setLoadingRate(BigDecimal.ZERO);
		terms.setTransportCharges(BigDecimal.ZERO);
		terms.setTransportQty(BigDecimal.ZERO);
		terms.setTransportRate(BigDecimal.ZERO);
		terms.setOtherCharges(BigDecimal.ZERO);
		terms.setIsDeleted(false);
		terms.setStatus("PROFORMA");
		terms.setProformaCreatedBy(userId);
		terms.setProformaCreatedOn(new Date());
		terms.setEnquiryId(balance);
		balance.setTerms(terms);
		reprice(balance, gstPercent);
		balance.setEnqQty(balance.getQuoteQty());
		reprice(parent, gstPercent);
		EQPEntity saved = enquiries.save(balance);
		allocations.setParent(saved.getEnquiryId(), parent.getEnquiryId());
		return saved;
	}

	/** Number of the original proforma, through earlier balance / godown-split orders. */
	static String rootNumber(EQPEntity order) {
		String from = order.getEnqEnquiryFrom() == null ? "" : order.getEnqEnquiryFrom().trim();
		java.util.regex.Matcher match = java.util.regex.Pattern.compile("^(?:BALANCE|SPLIT) PI-(\\d+)$").matcher(from);
		return match.find() ? match.group(1) : String.valueOf(order.getEnquiryId());
	}

	/** Shrinks the parent's items to the share allocated from the godown that stays on the parent. */
	public void keepShare(EQPEntity parent, Integer godown, List<DoAllocationLine> lines, Map<Integer, BigDecimal> allocatedPerChild,
			Integer userId) {
		Map<Integer, BigDecimal> here = new HashMap<>();
		Map<Integer, Integer> piecesHere = new HashMap<>();
		for (DoAllocationLine line : lines) {
			if (!godown.equals(line.getLocationId())) continue;
			here.merge(line.getEnquiryChildId(), line.getQtyKg(), BigDecimal::add);
			if (line.getPieces() != null) piecesHere.merge(line.getEnquiryChildId(), line.getPieces(), Integer::sum);
		}
		for (EQPChildEntity child : parent.getItemsList()) {
			if (Boolean.TRUE.equals(child.getIsDeleted()) || !allocatedPerChild.containsKey(child.getEnquiryChildId())) continue;
			BigDecimal kept = here.get(child.getEnquiryChildId());
			if (kept == null) {
				// Everything for this item comes from other godowns.
				child.setIsDeleted(true);
				child.setUpdatedBy(userId);
				child.setUpdatedOn(new Date());
				continue;
			}
			BigDecimal ratio = kept.divide(allocatedPerChild.get(child.getEnquiryChildId()), 8, RoundingMode.HALF_UP);
			EQPChildEntity original = new EQPChildEntity();
			BeanUtils.copyProperties(child, original);
			applyShare(child, original, ratio, piecesHere.get(child.getEnquiryChildId()));
			child.setLocationId(godown);
			child.setUpdatedBy(userId);
			child.setUpdatedOn(new Date());
		}
	}

	/** GST % of an order from its saved terms (gst ÷ total taxable). */
	public BigDecimal gstRate(EQPEntity order) {
		EQPTermsEntity terms = order.getTerms();
		if (terms == null || terms.getGst() == null || terms.getTotalTaxableAmount() == null || terms.getTotalTaxableAmount().signum() <= 0)
			return BigDecimal.ZERO;
		return terms.getGst().multiply(HUNDRED).divide(terms.getTotalTaxableAmount(), 4, RoundingMode.HALF_UP);
	}

	/** Recomputes base, taxable, GST, round off and total from the order's live items and its charges. */
	public void reprice(EQPEntity order, BigDecimal gstPercent) {
		BigDecimal base = BigDecimal.ZERO;
		BigDecimal kg = BigDecimal.ZERO;
		for (EQPChildEntity child : order.getItemsList()) {
			if (Boolean.TRUE.equals(child.getIsDeleted())) continue;
			base = base.add(nz(child.getAmount()));
			kg = kg.add(weightKg(child));
		}
		EQPTermsEntity terms = order.getTerms();
		if (terms == null) return;
		BigDecimal charges = nz(terms.getLoadinge200PerTon()).add(nz(terms.getTransportCharges())).add(nz(terms.getOtherCharges()));
		BigDecimal taxable = base.add(charges).setScale(2, RoundingMode.HALF_UP);
		BigDecimal gst = taxable.multiply(gstPercent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
		BigDecimal total = taxable.add(gst);
		BigDecimal grand = total.setScale(0, RoundingMode.HALF_UP);
		terms.setTaxableAmount(base.setScale(2, RoundingMode.HALF_UP));
		terms.setTotalTaxableAmount(taxable);
		terms.setGst(gst);
		terms.setRAndO(grand.subtract(total));
		terms.setTotalEstimate(grand);
		order.setQuoteValue(grand);
		order.setQuoteQty(kg.setScale(3, RoundingMode.HALF_UP));
	}

	/** Item quantities and amount scaled by {@code ratio}; a piece quantity takes the allocated pieces when known. */
	private static void applyShare(EQPChildEntity target, EQPChildEntity source, BigDecimal ratio, Integer pieces) {
		target.setQty1(scale(source.getQty1(), ratio));
		boolean pieceUnit2 = source.getUnit2() == null || isPieces(source.getUnit2());
		target.setQty2(pieceUnit2 && pieces != null && !isPieces(source.getUnit1()) ? BigDecimal.valueOf(pieces) : scale(source.getQty2(), ratio));
		if (isPieces(source.getUnit1()) && pieces != null) target.setQty1(BigDecimal.valueOf(pieces));
		target.setAmount(source.getAmount() == null ? null : source.getAmount().multiply(ratio).setScale(2, RoundingMode.HALF_UP));
	}

	/** Weight in KG of an item line (qty1 or qty2 in KG / MT); 0 when it has no weight unit. */
	public static BigDecimal weightKg(EQPChildEntity child) {
		BigDecimal first = toKg(child.getQty1(), child.getUnit1());
		if (first != null) return first;
		BigDecimal second = toKg(child.getQty2(), child.getUnit2());
		return second == null ? BigDecimal.ZERO : second;
	}

	static BigDecimal toKg(BigDecimal quantity, String unit) {
		if (quantity == null || unit == null) return null;
		String u = unit.trim().toUpperCase();
		if (u.equals("KG") || u.equals("KGS")) return quantity;
		if (u.equals("MT") || u.equals("TON") || u.equals("TONS") || u.equals("TONNE")) return quantity.multiply(THOUSAND);
		return null;
	}

	private static boolean isPieces(String unit) {
		if (unit == null) return false;
		String u = unit.trim().toUpperCase();
		return u.equals("PC") || u.equals("PCS") || u.equals("NOS") || u.equals("PIECE") || u.equals("PIECES");
	}

	private static BigDecimal scale(BigDecimal value, BigDecimal ratio) {
		return value == null ? null : value.multiply(ratio).setScale(3, RoundingMode.HALF_UP);
	}

	private static BigDecimal nz(BigDecimal value) {
		return value == null ? BigDecimal.ZERO : value;
	}

	private static String kg(BigDecimal value) {
		return value.stripTrailingZeros().toPlainString();
	}

	public List<DoAllocationLine> copy(List<DoAllocationLine> lines) {
		List<DoAllocationLine> copy = new ArrayList<>();
		for (DoAllocationLine line : lines) {
			DoAllocationLine c = new DoAllocationLine();
			BeanUtils.copyProperties(line, c);
			copy.add(c);
		}
		return copy;
	}
}
