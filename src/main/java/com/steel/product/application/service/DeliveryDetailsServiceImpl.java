package com.steel.product.application.service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import com.steel.product.application.dao.DeliveryDetailsRepository;
import com.steel.product.application.dto.TallyBillingInvoiceListDTO;
import com.steel.product.application.dto.delivery.DeliveryDto;
import com.steel.product.application.dto.delivery.DeliveryItemDetails;
import com.steel.product.application.dto.delivery.DeliveryPacketsDto;
import com.steel.product.application.dto.delivery.DeliveryResponseDto;
import com.steel.product.application.dto.material.MaterialResponseDto;
import com.steel.product.application.dto.delivery.TallyUpdateStatusDTO;
import com.steel.product.application.dto.delivery.TallyUpdateSttsRequestDTO;
import com.steel.product.application.dto.delivery.ValidatePriceMappingDTO;
import com.steel.product.application.dto.pricemaster.CoilWisePacketSummaryDTO;
import com.steel.product.application.dto.pricemaster.PriceCalculateDTO;
import com.steel.product.application.dto.pricemaster.PriceCalculateResponseDTO;
import com.steel.product.application.entity.AdminUserEntity;
import com.steel.product.application.entity.DeliveryDetails;
import com.steel.product.application.entity.Instruction;
import com.steel.product.application.entity.InwardEntry;
import com.steel.product.application.entity.Status;
import com.steel.product.application.entity.UserLocationMappingEntity;
import com.steel.product.application.entity.UserPartyMap;
import com.steel.product.application.util.CommonUtil;

import lombok.extern.log4j.Log4j2;

@Service
@Log4j2
public class DeliveryDetailsServiceImpl implements DeliveryDetailsService{

    private DeliveryDetailsRepository deliveryDetailsRepo;

    private InstructionService instructionService;

    private StatusService statusService;

    private InwardEntryService inwardEntryService;

    private PriceMasterService priceMasterService;
    
	private CommonUtil commonUtil;

	@Autowired
	public DeliveryDetailsServiceImpl(DeliveryDetailsRepository deliveryDetailsRepo,
			InstructionService instructionService, StatusService statusService, InwardEntryService inwardEntryService,
			PriceMasterService priceMasterService, CommonUtil commonUtil) {
		this.deliveryDetailsRepo = deliveryDetailsRepo;
		this.instructionService = instructionService;
		this.statusService = statusService;
		this.inwardEntryService = inwardEntryService;
		this.priceMasterService = priceMasterService;
		this.commonUtil = commonUtil;
	}

    @Override
    public List<Instruction> getAll() {
        return deliveryDetailsRepo.deliveredItems();
    }

    @Override
    public List<Instruction> getInstructionsByDeliveryId(int deliveryId) {
        return deliveryDetailsRepo.deliveredItemsById(deliveryId);
    }

    @Override
    public DeliveryDetails getById(int theId) {

        Optional<DeliveryDetails> result = deliveryDetailsRepo.findById(theId);

        DeliveryDetails delivery = null;

        if (result.isPresent()) {
            delivery = result.get();
        }
        else {
            // we didn't find the employee
            throw new RuntimeException("Did not find delivery id - " + theId);
        }

        return delivery;
    }

    @Override
    @Transactional
    public DeliveryDetails save(DeliveryDto deliveryDto, int userId) {
        log.info("in save delivery api");
        List<DeliveryItemDetails> deliveryItemDetails;
        DeliveryDetails delivery;
        if(deliveryDto.getDeliveryId() != null){
            log.info("Updating delivery with id "+deliveryDto.getDeliveryId());
            delivery = getById(deliveryDto.getDeliveryId());
            if(deliveryDto.getCustomerInvoiceNo() != null) {
                delivery.setCustomerInvoiceNo(deliveryDto.getCustomerInvoiceNo());
            }
            if(deliveryDto.getCustomerInvoiceDate() != null){
                delivery.setCustomerInvoiceDate(deliveryDto.getCustomerInvoiceDate());
            }
            deliveryDetailsRepo.save(delivery);
            return delivery;
        }
        log.info("adding new delivery with id");
        delivery = new DeliveryDetails();
        delivery.setCreatedBy(userId);
        delivery.setUpdatedBy(userId);
        delivery.setVehicleNo(deliveryDto.getVehicleNo());
        delivery.setTallyStatus("PENDING");
		delivery.setDeliveryType(deliveryDto.getDeliveryType());
		delivery.setPackingRateId(deliveryDto.getPackingRateId());
		delivery.setLaminationId(deliveryDto.getLaminationId());
		delivery.setToLocationId(deliveryDto.getLocationId());
        deliveryItemDetails = deliveryDto.getDeliveryItemDetails();
        float inStockWeight = 0f, weightToDeliver = 0f;
        Integer deliveredStatusId = 4;
        Status deliveredStatus = statusService.getStatusById(deliveredStatusId);
        Integer readyToDeliverStatusId = 3;
        
        List<Integer> statusIdList=new ArrayList<>();
        statusIdList.add(readyToDeliverStatusId);
        statusIdList.add(deliveredStatusId);
        Map<Integer, String> instructionRemarksMap = deliveryItemDetails.stream().filter(d -> d.getRemarks() != null).collect(Collectors.toMap(d -> d.getInstructionId(), d -> d.getRemarks()));
        
        List<Instruction> instructions = instructionService.findAllByInstructionIdInAndStatus(deliveryItemDetails.stream().map(d -> d.getInstructionId()).collect(Collectors.toList()), statusIdList);
        
        // Status 4 is accepted only for full handling packets, which are created as delivered but have no
        // delivery yet. Anything else was already dispatched and would reduce the in-stock weight twice.
        for (Instruction ins : instructions) {
            if (ins.getStatus().getStatusId() == 4 && ins.getDeliveryDetails() != null) {
                throw new RuntimeException("Packet " + ins.getInstructionId() + " is already dispatched");
            }
        }
        instructions.forEach(ins -> ins.setStatus(deliveredStatus));
        instructions.forEach(ins -> ins.setPriceDetails( priceMasterService.calculateInstructionPrice(ins, deliveryDto.getPackingRateId(), deliveryDto.getLaminationId())));
        instructions = instructionService.saveAll(instructions);

        InwardEntry inwardEntry;
        Instruction parentInstruction;
        List<Instruction> groupInstructions = null;
        Set<Instruction> parentGroupInstructions = null;
        Set<Instruction> childrenInstructions;
        Set<InwardEntry> inwardEntryList = new LinkedHashSet<>();
        Integer parentGroupId;
        boolean isAnyInstructionNotDelivered = true;
        try {
            for (Instruction instruction : instructions) {
                inwardEntry = instruction.getInwardId();
                parentInstruction = instruction.getParentInstruction();
                if (inwardEntry == null) {
                    inwardEntry = parentInstruction.getInwardId();
                }
                parentGroupId = instruction.getParentGroupId();
                inStockWeight = inwardEntry.getInStockWeight();
                if (parentGroupId != null) {
                    log.info("instruction has inward id,parentGroupId " + inwardEntry.getInwardEntryId() + " " + parentGroupId);
                    if(parentGroupInstructions == null || !parentGroupInstructions.contains(instruction)) {
                        parentGroupInstructions = new LinkedHashSet<>();
                        parentGroupInstructions.addAll(instructionService.findAllByParentGroupId(parentGroupId));
                        log.info("total parent group instructions "+parentGroupInstructions.size());
                    }
                    isAnyInstructionNotDelivered = parentGroupInstructions.stream().anyMatch(ins -> !ins.getStatus().equals(deliveredStatus));
                    if (!isAnyInstructionNotDelivered) {
                        if(groupInstructions == null || (groupInstructions != null && !groupInstructions.isEmpty() &&!groupInstructions.get(0).getGroupId().equals(parentGroupId))) {
                            groupInstructions = instructionService.findAllByGroupId(parentGroupId);
                            groupInstructions.forEach(ins -> ins.setStatus(deliveredStatus));
                        }
                    }
                    weightToDeliver = instruction.getActualWeight();
                } else if (parentInstruction != null) {
                    log.info("instruction has parent instruction id " + instruction.getParentInstruction().getInstructionId());
                        weightToDeliver = instruction.getActualWeight();
                        childrenInstructions = parentInstruction.getChildInstructions();
                        log.info("parent instruction has " + childrenInstructions.size() + " children");
                        isAnyInstructionNotDelivered = childrenInstructions.stream().anyMatch(ins -> !ins.getStatus().equals(deliveredStatus));
                        if (!isAnyInstructionNotDelivered) {
                            log.info("setting parent instruction status delivered as all children of parent instruction " + parentInstruction.getInstructionId() + " have status delivered");
                            parentInstruction.setStatus(deliveredStatus);
                        }
                        log.info("no status change for parent instruction " + parentInstruction.getInstructionId() + " as all children not delivered");

                } else {
                	
                    log.info("instruction has inward id " + inwardEntry.getInwardEntryId());
                	//parentWeight = inwardEntry.getInStockWeight();
                    if(instruction.getProcess().getProcessId() == 7 ) {
                        weightToDeliver = instruction.getPlannedWeight();
                    } else {
                        weightToDeliver = instruction.getActualWeight();
                    }
                    childrenInstructions = instruction.getChildInstructions();
                    if (childrenInstructions != null && !childrenInstructions.isEmpty()) {
                        log.info("inward id" + inwardEntry.getInwardEntryId() + " is a parent instruction with " + childrenInstructions.size() + " children");
                        if (childrenInstructions.stream().anyMatch(ins -> !ins.getStatus().equals(deliveredStatus))) {
                            throw new RuntimeException("instruction with id " + instruction.getInstructionId() + " has undelivered children instructions");
                        }

                    }
                }
//                    else {
//                        log.error("No inward id or parent instruction id found in instruction with id " + instruction.getInstructionId());
//                        throw new RuntimeException("No inward id or parent instruction id found in instruction with id " + instruction.getInstructionId());
//                    }
//                if(weightToDeliver > parentWeight){
//                    log.error("weight to deliver "+weightToDeliver+" exceeds parent weight "+parentWeight);
//                    throw new RuntimeException("weight to deliver "+weightToDeliver+" exceeds parent weight "+parentWeight);
//                }
                if (weightToDeliver > inStockWeight) {
                    log.error("weight to deliver " + weightToDeliver + " exceeds in stock weight " + inStockWeight);
                    throw new RuntimeException("weight to deliver " + weightToDeliver + " exceeds in stock weight " + inStockWeight);
                }
                inwardEntry.setInStockWeight(inStockWeight - weightToDeliver);
                if (Math.abs(inwardEntry.getInStockWeight()) < 1f) {
                    inwardEntry.setStatus(deliveredStatus);
                }
                inwardEntryList.add(inwardEntry);
                instruction.setRemarks(instructionRemarksMap.get(instruction.getInstructionId()));
            }
        }catch (Exception e){
            e.printStackTrace();
            throw e;
        }
        delivery.addAllInstructions(instructions);
        float totalWeight = deliveryItemDetails.stream().reduce(0f,(sum,d) -> sum + d.getWeight().floatValue(),Float::sum);
        delivery.setTotalWeight(totalWeight);
        log.info("saving "+inwardEntryList.size()+" inward entries");
        inwardEntryService.saveAll(inwardEntryList);
        log.info("saving delivery details");
        deliveryDetailsRepo.save(delivery);
        return delivery;
    }

    @Override
    @Transactional
    public void deleteById(Integer deliveryId) {
        log.info("inside delete delivery api for delivery id "+deliveryId);
        List<Instruction> instructions = this.findInstructionsByDeliveryId(deliveryId);
        DeliveryDetails deliveryDetails = instructions.get(0).getDeliveryDetails();
        log.info("deleting delivery "+deliveryDetails.getDeliveryId());
        Integer deliveredStatusId = 4,readyToDeliverStatusId = 3, reaceivedStatusId = 1;
        Status deliveredStatus = statusService.getStatusById(deliveredStatusId);
        Status readyToDeliverStatus = statusService.getStatusById(readyToDeliverStatusId);
        Status reaceivedStatus = statusService.getStatusById(reaceivedStatusId);

        InwardEntry inwardEntry = null;
        Instruction parentInstruction = null;
        Integer parentGroupId;
        List<Instruction> groupInstructions = null;

        for(Instruction ins:instructions){
            log.info("deleting delivery for instruction id "+ins.getInstructionId());
            inwardEntry = ins.getInwardId();
            parentInstruction = ins.getParentInstruction();
            if(inwardEntry == null){
                log.info("setting inward from parent instruction "+parentInstruction.getInstructionId());
                inwardEntry = parentInstruction.getInwardId();
            }
            parentGroupId = ins.getParentGroupId();
            if(inwardEntry != null && parentGroupId != null){
                log.info("deleting delivery for parent group instruction with id, "+parentGroupId+" instruction id "+ins.getInstructionId());
                if(groupInstructions == null || (groupInstructions != null && !groupInstructions.isEmpty() &&!groupInstructions.get(0).getGroupId().equals(parentGroupId))){
                    log.info("fetching group instructions for parent group id "+parentGroupId);
                    groupInstructions = instructionService.findAllByGroupId(parentGroupId);
                    log.info("group instructions size "+groupInstructions.size());
                    if(groupInstructions.get(0).getStatus().equals(deliveredStatus)) {
                        log.info("setting group instructions status from delivered to readyToDeliver");
                        groupInstructions.forEach(groupIns -> groupIns.setStatus(readyToDeliverStatus));
                    }
                }
            }
            else if(parentInstruction != null){
                log.info("instruction has parent instruction id "+parentInstruction.getInstructionId());
                if(parentInstruction.getStatus().equals(deliveredStatus)){
                    parentInstruction.setStatus(readyToDeliverStatus);
                }
            }
            else if(inwardEntry != null) {
				log.info("instruction has inward id " + inwardEntry.getInwardEntryId());
				inwardEntry.setStatus(readyToDeliverStatus);
				if (ins != null && (ins.getProcess().getProcessId() == 8)) {
					inwardEntry.setStatus(reaceivedStatus);
					// full handling set fpresent to 0 and its packet is removed here, so give the weight back
					float present = inwardEntry.getFpresent() == null ? 0f : inwardEntry.getFpresent();
					inwardEntry.setFpresent(present + (ins.getPlannedWeight() == null ? 0f : ins.getPlannedWeight()));
					inwardEntry.removeInstruction(ins);
				}
            }
            else{
                log.error("No inward id or parent instruction id found in instruction with id " + ins.getInstructionId());
                throw new RuntimeException("No inward id or parent instruction id found in instruction with id " + ins.getInstructionId());
			}
			ins.setStatus(readyToDeliverStatus);
			Float inStockWeight = inwardEntry.getInStockWeight();
			Float actualWeight = (ins.getActualWeight() == null ? 0.0f : ins.getActualWeight());
			inwardEntry.setInStockWeight(inStockWeight + actualWeight);
			//Float fPresent = inwardEntry.getFpresent();
			//inwardEntry.setFpresent(fPresent + ins.getActualWeight());
            log.info("adding instruction actual weight "+ins.getActualWeight()+" and setting inward inStock weight from "+inStockWeight+" to "+(inStockWeight + ins.getActualWeight()));
            if(inwardEntry.getStatus().equals(deliveredStatus)){
                log.info("setting inward " + inwardEntry.getInwardEntryId() + " status to ready to deliver");
                inwardEntry.setStatus(readyToDeliverStatus);
            }
        }
        deliveryDetails.setDeleted(true);
        deliveryDetailsRepo.save(deliveryDetails);
    }

    @Override
    public List<DeliveryPacketsDto> deliveryList() {
        List<DeliveryDetails> inwardEntryList = deliveryDetailsRepo.findAllDeliveries();
        log.info("Delivery details list size "+inwardEntryList.size());
        return inwardEntryList.stream().map(inw -> new DeliveryPacketsDto(inw)).collect(Collectors.toList());
    }
    
    @Override
	public Page<DeliveryDetails> deliveryListPagination(int pageNo, int pageSize, String searchText, String partyId) {
		Pageable pageable = PageRequest.of((pageNo - 1), pageSize);

		AdminUserEntity adminUserEntity = commonUtil.getUserDetails();
		List<Integer> partyIds = null;
		if (!CollectionUtils.isEmpty(adminUserEntity.getUserPartyMap())) {
			partyIds = adminUserEntity.getUserPartyMap().stream().map(UserPartyMap::getPartyId).collect(Collectors.toList());
			log.info("Fetching locations for partyIds: {}", partyIds);
		}
		if (partyId != null && partyId.length() > 0) {
			partyIds = new ArrayList<>();
			partyIds.add(Integer.parseInt(partyId));
		}

		List<Integer> locationIds = null;
		if (!CollectionUtils.isEmpty(adminUserEntity.getLocationMap())) {
			locationIds = adminUserEntity.getLocationMap().stream().map(UserLocationMappingEntity::getLocationId).collect(Collectors.toList());
			log.info("Fetching locations for locationIds: {}", locationIds);
		}
		Page<DeliveryDetails> deliveryList = deliveryDetailsRepo.findAllDeliveries(searchText, partyIds, locationIds,
				pageable);
		return deliveryList;

	}

	/** Sortable DC list fields: request field name (lower-cased) -> column of the DC list query. */
	private static final java.util.Map<String, String> DC_SORT_COLUMNS = new java.util.HashMap<>();
	static {
		DC_SORT_COLUMNS.put("deliveryid", "deliveryid");
		DC_SORT_COLUMNS.put("dcnumber", "deliveryid");
		DC_SORT_COLUMNS.put("dcno", "deliveryid");
		DC_SORT_COLUMNS.put("coilnumber", "coilnumber");
		DC_SORT_COLUMNS.put("customerbatchid", "customerbatchid");
		DC_SORT_COLUMNS.put("createdon", "createdon");
		DC_SORT_COLUMNS.put("date", "createdon");
	}

	@Override
	public Page<Object[]> listAllDeliveryList(int pageNo, int pageSize, String searchText, String partyId,
			String sortColumn, String sortOrder) {
		Sort defaultSort = Sort.by("deliveryid").descending();
		Sort sort = defaultSort;
		String column = sortColumn != null ? DC_SORT_COLUMNS.get(sortColumn.trim().toLowerCase()) : null;
		String order = sortOrder != null ? sortOrder.trim().toLowerCase() : "";
		if (column != null) {
			Sort columnSort = Sort.by(column);
			columnSort = ("desc".equals(order) || "descend".equals(order)) ? columnSort.descending() : columnSort.ascending();
			sort = "deliveryid".equals(column) ? columnSort : columnSort.and(defaultSort); // DC no as tie-breaker
		}
		Pageable pageable = PageRequest.of(pageNo - 1, pageSize, sort);

		AdminUserEntity adminUserEntity = commonUtil.getUserDetails();
		List<Integer> partyIds = new ArrayList<>();
		if (partyId != null && partyId.length() > 0) {
			partyIds.add(Integer.parseInt(partyId));
		} else if (!CollectionUtils.isEmpty(adminUserEntity.getUserPartyMap())) {
			partyIds = adminUserEntity.getUserPartyMap().stream().map(UserPartyMap::getPartyId).collect(Collectors.toList());
		}
		List<Integer> locationIds = new ArrayList<>();
		if (!CollectionUtils.isEmpty(adminUserEntity.getLocationMap())) {
			locationIds = adminUserEntity.getLocationMap().stream().map(UserLocationMappingEntity::getLocationId).collect(Collectors.toList());
		}
		boolean partyIdsFlag = !partyIds.isEmpty();
		boolean locationIdsFlag = !locationIds.isEmpty();
		// MySQL rejects "in ()", so an unused filter list gets a dummy value (the flag disables the filter)
		String search = searchText != null ? searchText.trim() : "";
		List<Integer> partyIdParam = partyIdsFlag ? partyIds : java.util.Collections.singletonList(-1);
		List<Integer> locationIdParam = locationIdsFlag ? locationIds : java.util.Collections.singletonList(-1);
		if ("coilnumber".equals(column) || "customerbatchid".equals(column)) {
			// these sort keys are per-DC group_concat values, so all matching DCs must be grouped
			return deliveryDetailsRepo.listAllDeliveryList(search, partyIdParam, partyIdsFlag, locationIdParam,
					locationIdsFlag, pageable);
		}
		return deliveryDetailsRepo.listDeliveryIdsByDcColumns(search, partyIdParam, partyIdsFlag, locationIdParam,
				locationIdsFlag, pageable);
	}

	@Override
	public List<DeliveryPacketsDto> getDeliveryDetails(List<Integer> deliveryIdList, java.util.Map<Integer, String> userMap) {
		if (CollectionUtils.isEmpty(deliveryIdList)) {
			return new ArrayList<>();
		}
		java.util.Map<Integer, DeliveryPacketsDto> byId = new java.util.HashMap<>();
		for (Object[] result : deliveryDetailsRepo.getDeliveryDetails(deliveryIdList)) {
			DeliveryPacketsDto parent = new DeliveryPacketsDto();
			DeliveryResponseDto deliveryDetails = new DeliveryResponseDto();
			deliveryDetails.setDeliveryId(result[0] != null ? ((Number) result[0]).intValue() : null);
			deliveryDetails.setVehicleNo(result[1] != null ? result[1].toString() : null);
			deliveryDetails.setPackingRateId(result[2] != null ? ((Number) result[2]).intValue() : null);
			deliveryDetails.setLaminationId(result[3] != null ? ((Number) result[3]).intValue() : null);
			deliveryDetails.setTotalWeight(result[4] != null ? ((Number) result[4]).floatValue() : null);
			deliveryDetails.setCreatedBy(result[5] != null ? ((Number) result[5]).intValue() : null);
			deliveryDetails.setCreatedByName(userMap.get(deliveryDetails.getCreatedBy()));
			deliveryDetails.setUpdatedBy(result[6] != null ? ((Number) result[6]).intValue() : null);
			deliveryDetails.setCreatedOn(result[7] != null ? (java.util.Date) result[7] : null);
			deliveryDetails.setUpdatedOn(result[8] != null ? (java.util.Date) result[8] : null);
			deliveryDetails.setCustomerInvoiceNo(result[9] != null ? result[9].toString() : null);
			deliveryDetails.setCustomerInvoiceDate(result[10] != null ? (java.util.Date) result[10] : null);
			deliveryDetails.setDeleted(result[11] != null ? (Boolean) result[11] : null);
			parent.setDeliveryDetails(deliveryDetails);
			parent.setPartyName(result[12] != null ? result[12].toString() : null);
			parent.setCoilNumber(result[13] != null ? result[13].toString() : null);
			parent.setCustomerBatchId(result[14] != null ? result[14].toString() : null);
			parent.setfThickness(result[15] != null ? ((Number) result[15]).floatValue() : null);
			parent.setNoofPackets(result[16] != null ? ((Number) result[16]).intValue() : 0);
			if (result[17] != null) {
				MaterialResponseDto material = new MaterialResponseDto();
				material.setMatId(((Number) result[17]).intValue());
				material.setDescription(result[18] != null ? result[18].toString() : null);
				material.setMaterialCode(result[19] != null ? result[19].toString() : null);
				parent.setMaterialResponseDto(material);
			}
			byId.put(deliveryDetails.getDeliveryId(), parent);
		}
		// keep the (sorted) page order
		return deliveryIdList.stream().map(byId::get).filter(java.util.Objects::nonNull).collect(Collectors.toList());
	}

    @Override
    public List<Instruction> findInstructionsByDeliveryId(Integer deliveryId) {
        return deliveryDetailsRepo.findInstructionsByDeliveryId(deliveryId);
    }

    @Override
    public Float findInstructionByInwardIdAndInstructionId(Integer inwardId,Integer instructionId) {
        return deliveryDetailsRepo.findInstructionByInwardIdAndInstructionId(inwardId,instructionId);
    }

	@Override
	public Page<DeliveryDetails> findAllDeliveriesForBillingNew(int pageNo, int pageSize) {
		//if (pageSize > 10) {
			pageSize = 20;
		//}
		Pageable pageable = PageRequest.of((pageNo - 1), pageSize);
		Page<DeliveryDetails> page = deliveryDetailsRepo.findAllDeliveriesForBillingNew(pageable);
		return page;
	}
	
	@Override
	public Page<DeliveryDetails> billingInvoiceList(int pageNo, int pageSize) {
		//if (pageSize > 10) {
			pageSize = 20;
		//}
		List<DeliveryDetails> billingInvoiceList = new ArrayList<>();
		Pageable pageable = PageRequest.of((pageNo - 1), pageSize);
		List<Object[]> kk = deliveryDetailsRepo.findAllDeliveriesForBilling(pageable);

		for (Object[] objs : kk) {
			DeliveryDetails invoiceListDTO = new DeliveryDetails();
			invoiceListDTO.setDeliveryId( objs[0] != null ? (Integer) objs[0] : null);
			billingInvoiceList.add(invoiceListDTO);
		}
		
		Page<DeliveryDetails> page = new PageImpl<>(billingInvoiceList);
		return page;
	}

	@Override
	public List<TallyBillingInvoiceListDTO> billingDCDetails(List<Integer> dcIds) {
		List<TallyBillingInvoiceListDTO> billingInvoiceList = new ArrayList<>();

		List<Object[]> results = deliveryDetailsRepo.billingInvoiceList(dcIds);
		for (Object[] objs : results) {
			TallyBillingInvoiceListDTO invoiceListDTO = new TallyBillingInvoiceListDTO();
			invoiceListDTO.setVoucherRef(objs[0] != null ? (Integer) objs[0] : null);
			invoiceListDTO.setDcNo(objs[1] != null ? (Integer) objs[1] : null);
			invoiceListDTO.setDcDate(objs[2] != null ? (String) objs[2] : null);
			invoiceListDTO.setVoucherType(objs[3] != null ? (String) objs[3] : null);
			invoiceListDTO.setCustomerCode(objs[4] != null ? (String) objs[4] : null);
			invoiceListDTO.setCustomerName(objs[5] != null ? (String) objs[5] : null);
			invoiceListDTO.setCustomerMobileNo(objs[6] != null ? (String) objs[6] : null);
			invoiceListDTO.setUnderGroup(objs[7] != null ? (String) objs[7] : null);
			invoiceListDTO.setAddress1("" + objs[8] != null ? (String) objs[8] : null);
			invoiceListDTO.setAddress2("" + objs[9] != null ? (String) objs[9] : null);
			invoiceListDTO.setAddress3("" + objs[10] != null ? (String) objs[10] : null);

			if(!(invoiceListDTO.getAddress1()!=null && invoiceListDTO.getAddress1().length() >0 )) {
				invoiceListDTO.setAddress1("");
			}
			if(!(invoiceListDTO.getAddress2()!=null && invoiceListDTO.getAddress2().length() >0 )) {
				invoiceListDTO.setAddress2("");
			}
			if(!(invoiceListDTO.getAddress3()!=null && invoiceListDTO.getAddress3().length() >0 )) {
				invoiceListDTO.setAddress3("");
			}
			invoiceListDTO.setCity("" + objs[11] != null ? (String) objs[11] : null);
			invoiceListDTO.setPincode( objs[12] != null ? (String) objs[12] : null);
			invoiceListDTO.setState(objs[13] != null ? (String) objs[13] : null);
			invoiceListDTO.setGstno(objs[14] != null ? (String) objs[14] : null);
			invoiceListDTO.setProductNo(objs[15] != null ? (String) objs[15] : null);
			invoiceListDTO.setProductDesc(objs[16] != null ? (String) objs[16] : null);
			invoiceListDTO.setCoilNo(objs[17] != null ? (String) objs[17] : null);
			invoiceListDTO.setCustomerBatchNo(objs[18] != null ? (String) objs[18] : null);
			invoiceListDTO.setMaterialGrade(objs[19] != null ? (String) objs[19] : null);
			invoiceListDTO.setMaterialDesc(objs[20] != null ? (String) objs[20] : null);
			invoiceListDTO.setHsnCode(objs[21] != null ? (String) objs[21] : null);
			Float fThickness = objs[22] != null ? (Float) objs[22] : null;
			Float actualWidth = objs[23] != null ? (Float) objs[23] : null;
			Float actualLength = objs[24] != null ? (Float) objs[24] : null;
			Float actualWeight = objs[27] != null ? (Float) objs[27] : null;
			invoiceListDTO.setThickness(fThickness);
			invoiceListDTO.setWidth(actualWidth);
			invoiceListDTO.setLength(actualLength);
			invoiceListDTO.setGodown(objs[25] != null ? (String) objs[25] : null);
			invoiceListDTO.setUom(objs[26] != null ? (String) objs[26] : null);
			BigDecimal quantity = new BigDecimal(Float.toString(actualWeight));  
			invoiceListDTO.setQuantity(quantity.divide(BigDecimal.valueOf(1000)).setScale(3, RoundingMode.HALF_EVEN));
			Integer packingRateId = objs[28] != null ? (Integer) objs[28] : 0;
			Integer partyId = objs[29] != null ? (Integer) objs[29] : 0;
			Integer processId = objs[30] != null ? (Integer) objs[30] : 0;
			Integer materialGradeId = objs[31] != null ? (Integer) objs[31] : 0;
			//String priceDetails = objs[32] != null ? (String) objs[32] : "";
			Integer plannedNoOfPieces = objs[33] != null ? (Integer) objs[33] : 0;
			Integer noofPlans = objs[34] != null ? ((BigInteger) objs[34]).intValue() : 0;
			Integer partDetailsId = objs[35] != null ? (Integer) objs[35] : 0;
			Integer laminationId = objs[36] != null ? (Integer) objs[36] : 0;
			invoiceListDTO.setGstno(objs[37] != null ? (String) objs[37] : "");

			PriceCalculateDTO priceCalculateDTO = priceMasterService.calculateInstructionWisePrice(partyId,
					BigDecimal.valueOf(fThickness), processId, materialGradeId, packingRateId,
					invoiceListDTO.getQuantity(), actualLength, plannedNoOfPieces, noofPlans, partDetailsId.longValue(),
					laminationId);

			BigDecimal amount =new BigDecimal("0.00");
			
			if(priceCalculateDTO!=null && priceCalculateDTO.getBasePrice() !=null) {
				amount=amount.add( priceCalculateDTO.getBasePrice());
			}
			if(priceCalculateDTO!=null && priceCalculateDTO.getAdditionalPrice() != null) {
				amount=amount.add( priceCalculateDTO.getAdditionalPrice());
			}
			if(priceCalculateDTO!=null && priceCalculateDTO.getPackingPrice() != null) {
				amount=amount.add(priceCalculateDTO.getPackingPrice());
			}
			if(priceCalculateDTO!=null && priceCalculateDTO.getLaminationCharges() != null) {
				amount=amount.add(priceCalculateDTO.getLaminationCharges());
			}
			invoiceListDTO.setGstPercentage(new BigDecimal("18.00"));

			BigDecimal totalAmount = new BigDecimal(BigInteger.ZERO, 3);
			if(amount!=null && amount.compareTo(BigDecimal.ZERO) > 0) {
				amount = amount.setScale(3, RoundingMode.HALF_EVEN); 
				invoiceListDTO.setRate(amount);
				totalAmount = (amount.multiply(BigDecimal.valueOf(actualWeight)));
				totalAmount = totalAmount.divide(BigDecimal.valueOf(1000));
				//invoiceListDTO.setAmount(totalAmount);
				invoiceListDTO.setTotalPrice(totalAmount.setScale(3, RoundingMode.HALF_EVEN));
				//BigDecimal grandTotal = new BigDecimal(BigInteger.ZERO,  3);
				//grandTotal=grandTotal.add(totalAmount).setScale(3, RoundingMode.HALF_EVEN);
				//invoiceListDTO.setTotal( grandTotal);
			} else {
				invoiceListDTO.setRate(new BigDecimal(BigInteger.ZERO,  2));
				invoiceListDTO.setTotalPrice(new BigDecimal(BigInteger.ZERO,  2));
			}
			
			invoiceListDTO.setLedger1("");
			invoiceListDTO.setLedger2("");
			invoiceListDTO.setLedger3("");
			invoiceListDTO.setRemarks("");
			billingInvoiceList.add(invoiceListDTO);
		}
		return billingInvoiceList;
	}
	
	@Override
    public PriceCalculateResponseDTO validatePriceMapping(DeliveryDto deliveryDto, Integer userId) {
		PriceCalculateResponseDTO priceCalculateResponseDTO= new PriceCalculateResponseDTO();
        try {
			log.info("in validatePriceMapping delivery api");
			List<DeliveryItemDetails> deliveryItemDetails = deliveryDto.getDeliveryItemDetails();
			boolean mainStts = false;
			List<PriceCalculateDTO> priceDetailsList=new ArrayList<>();
			List<Integer> statusIdList=new ArrayList<>();
			statusIdList.add(4);statusIdList.add(3);
			
			List<Instruction> instructions = instructionService.findAllByInstructionIdInAndStatus(deliveryItemDetails.stream().map(d -> d.getInstructionId()).collect(Collectors.toList()), statusIdList);
			
			for (Instruction instruction : instructions) {
				boolean innerStts = false;
				InwardEntry inwardEntry = instruction.getInwardId();
				
				PriceCalculateDTO priceCalculateDTO = priceMasterService.calculateInstructionWisePrice(instruction, deliveryDto.getPackingRateId(), deliveryDto.getLaminationId());

				priceCalculateDTO.setCoilNo(inwardEntry.getCoilNumber());
				priceCalculateDTO.setCustomerBatchNo(inwardEntry.getCustomerBatchId());
				priceCalculateDTO.setInstructionId(instruction.getInstructionId());
				priceCalculateDTO.setThickness(new BigDecimal(Float.toString(inwardEntry.getfThickness())).setScale(2, RoundingMode.HALF_UP));
				priceCalculateDTO.setMatGradeName(inwardEntry.getMaterialGrade().getGradeName());
				priceCalculateDTO.setActualWeight(instruction.getActualWeight());

				BigDecimal amount =new BigDecimal("0.00");
				
				if(priceCalculateDTO!=null && priceCalculateDTO.getBasePrice() !=null) {
					amount=amount.add(priceCalculateDTO.getBasePrice());
				}
				if(priceCalculateDTO!=null && priceCalculateDTO.getAdditionalPrice() != null) {
					amount=amount.add(priceCalculateDTO.getAdditionalPrice());
				}
				if(priceCalculateDTO!=null && priceCalculateDTO.getPackingPrice() != null) {
					amount=amount.add(priceCalculateDTO.getPackingPrice() );
				}
				if(priceCalculateDTO!=null && priceCalculateDTO.getLaminationCharges() != null) {
					amount=amount.add(priceCalculateDTO.getLaminationCharges() );
				}
				if(amount!=null ) {
					priceCalculateDTO.setRate(amount.setScale(3, RoundingMode.HALF_EVEN));
					BigDecimal totalAmount = new BigDecimal(BigInteger.ZERO,  2);
					totalAmount = (amount.multiply(BigDecimal.valueOf(priceCalculateDTO.getActualWeight())));
					totalAmount = totalAmount.divide(BigDecimal.valueOf(1000));
					priceCalculateDTO.setTotalPrice(totalAmount.setScale(3, RoundingMode.HALF_EVEN));
				}
				if (priceCalculateDTO.getBasePrice() != null && priceCalculateDTO.getBasePrice().compareTo(BigDecimal.ZERO) > 0) {
					innerStts = true;
				}
				if (deliveryDto != null && "Stock Transfer".equals(deliveryDto.getDeliveryType())) {
					innerStts = true;
					priceCalculateDTO.setRate(BigDecimal.ZERO);
					priceCalculateDTO.setAdditionalPrice(BigDecimal.ZERO);
					priceCalculateDTO.setLaminationCharges(BigDecimal.ZERO);
					priceCalculateDTO.setPackingPrice(BigDecimal.ZERO);
					priceCalculateDTO.setBasePrice(BigDecimal.ZERO);
					priceCalculateDTO.setTotalPrice(BigDecimal.ZERO);
				}
				priceDetailsList.add(priceCalculateDTO);
				mainStts = innerStts;
			}
			priceCalculateResponseDTO.setValidationStatus(mainStts);
			if(priceCalculateResponseDTO.isValidationStatus()) {
			    priceCalculateResponseDTO.setRemarks("Thickness range found for all selected packets");
			} else {
			    priceCalculateResponseDTO.setRemarks("This thickness range already has a value (rate) defined. Please recheck.");
			}
			priceCalculateResponseDTO.setPriceDetailsList(priceDetailsList);
			setCoilWisePacketSummary(priceCalculateResponseDTO, deliveryDto);

		} catch (Exception e) {
			e.printStackTrace();
		}
		return priceCalculateResponseDTO;
	}

	/**
	 * Coil wise and overall total no of packets / total weight.
	 * Fetched by deliveryId when the DC exists, otherwise by the selected packets.
	 */
	private void setCoilWisePacketSummary(PriceCalculateResponseDTO response, DeliveryDto deliveryDto) {
		List<Object[]> rows;
		if (deliveryDto.getDeliveryId() != null && deliveryDto.getDeliveryId() > 0) {
			rows = deliveryDetailsRepo.getCoilWisePacketSummaryByDeliveryId(deliveryDto.getDeliveryId());
		} else if (deliveryDto.getDeliveryItemDetails() != null && !deliveryDto.getDeliveryItemDetails().isEmpty()) {
			rows = deliveryDetailsRepo.getCoilWisePacketSummaryByInstructionIds(deliveryDto.getDeliveryItemDetails()
					.stream().map(DeliveryItemDetails::getInstructionId).collect(Collectors.toList()));
		} else {
			return;
			
		}
		List<CoilWisePacketSummaryDTO> coilWiseList = new ArrayList<>();
		int totalPackets = 0;
		BigDecimal totalWeight = BigDecimal.ZERO;
		for (Object[] row : rows) {
			CoilWisePacketSummaryDTO dto = new CoilWisePacketSummaryDTO();
			dto.setInwardId(row[0] != null ? ((Number) row[0]).intValue() : null);
			dto.setCoilNo(row[1] != null ? row[1].toString() : "");
			dto.setCustomerBatchNo(row[2] != null ? row[2].toString() : "");
			int packets = row[3] != null ? ((Number) row[3]).intValue() : 0;
			BigDecimal weight = row[4] != null ? new BigDecimal(row[4].toString()).setScale(3, RoundingMode.HALF_EVEN)
					: BigDecimal.ZERO;
			dto.setTotalNoOfPackets(packets);
			dto.setTotalWeight(weight);
			coilWiseList.add(dto);
			totalPackets += packets;
			totalWeight = totalWeight.add(weight);
		}
		response.setCoilWiseSummaryList(coilWiseList);
		response.setTotalNoOfPackets(totalPackets);
		response.setTotalWeight(totalWeight.setScale(3, RoundingMode.HALF_EVEN));
	}

	/**
	 * Coil wise summary for full handling (whole coil delivered): each inward counts as one packet,
	 * weight = present weight of the coil (same weight used for pricing).
	 */
	private void setCoilWisePacketSummary(PriceCalculateResponseDTO response, List<InwardEntry> inwardEntries) {
		List<CoilWisePacketSummaryDTO> coilWiseList = new ArrayList<>();
		int totalPackets = 0;
		BigDecimal totalWeight = BigDecimal.ZERO;
		for (InwardEntry inw : inwardEntries) {
			CoilWisePacketSummaryDTO dto = new CoilWisePacketSummaryDTO();
			dto.setInwardId(inw.getInwardEntryId());
			dto.setCoilNo(inw.getCoilNumber() != null ? inw.getCoilNumber() : "");
			dto.setCustomerBatchNo(inw.getCustomerBatchId() != null ? inw.getCustomerBatchId() : "");
			BigDecimal weight = inw.getFpresent() != null
					? new BigDecimal(Float.toString(inw.getFpresent())).setScale(3, RoundingMode.HALF_EVEN)
					: BigDecimal.ZERO;
			dto.setTotalNoOfPackets(1);
			dto.setTotalWeight(weight);
			coilWiseList.add(dto);
			totalPackets += 1;
			totalWeight = totalWeight.add(weight);
		}
		response.setCoilWiseSummaryList(coilWiseList);
		response.setTotalNoOfPackets(totalPackets);
		response.setTotalWeight(totalWeight.setScale(3, RoundingMode.HALF_EVEN));
	}

	@Override
	@Transactional
	public DeliveryDetails updateTallyStatus(TallyUpdateSttsRequestDTO deliveryDto) {
		log.info("in updateTallyStatus");
		List<Integer> dcList= new ArrayList<>();
		try {
			for (TallyUpdateStatusDTO tallyUpdateStatusDTO : deliveryDto.getDcList()) {
				dcList.add( tallyUpdateStatusDTO.getDcId() );
			}
			deliveryDetailsRepo.updateTallyStatus(dcList);
		} catch (Exception e) {
			e.printStackTrace();
			throw e;
		}
		return null;
	}

	@Override
    public PriceCalculateResponseDTO calculateInwardWisePrice(ValidatePriceMappingDTO deliveryDto, Integer userId) {
		PriceCalculateResponseDTO priceCalculateResponseDTO= new PriceCalculateResponseDTO();
        try {
			log.info("in validatePriceMapping delivery api");
			List<Integer> inwardList = deliveryDto.getInwardList();
			boolean mainStts = false;
			List<PriceCalculateDTO> priceDetailsList=new ArrayList<>();
			List<InwardEntry> inwardEntries = new ArrayList<>();

			for (Integer inwardId  : inwardList) {
				InwardEntry inwardEntry =  inwardEntryService.getByEntryId(inwardId);
				inwardEntries.add(inwardEntry);

				boolean innerStts = false;
				
				PriceCalculateDTO priceCalculateDTO = priceMasterService.calculateInwardWisePrice(inwardEntry, deliveryDto.getPackingRateId(), deliveryDto.getLaminationId());

				priceCalculateDTO.setCoilNo(inwardEntry.getCoilNumber());
				priceCalculateDTO.setCustomerBatchNo(inwardEntry.getCustomerBatchId());
				priceCalculateDTO.setInstructionId(inwardEntry.getInwardEntryId());
				priceCalculateDTO.setThickness(new BigDecimal(Float.toString(inwardEntry.getfThickness())).setScale(2, RoundingMode.HALF_UP));
				priceCalculateDTO.setMatGradeName(inwardEntry.getMaterialGrade().getGradeName());
				priceCalculateDTO.setActualWeight(inwardEntry.getFpresent());

				BigDecimal amount =new BigDecimal("0.00");
				
				if(priceCalculateDTO!=null && priceCalculateDTO.getBasePrice() !=null) {
					amount=amount.add(priceCalculateDTO.getBasePrice());
				}
				if(priceCalculateDTO!=null && priceCalculateDTO.getAdditionalPrice() != null) {
					amount=amount.add(priceCalculateDTO.getAdditionalPrice());
				}
				if(priceCalculateDTO!=null && priceCalculateDTO.getPackingPrice() != null) {
					amount=amount.add(priceCalculateDTO.getPackingPrice() );
				}
				if(priceCalculateDTO!=null && priceCalculateDTO.getLaminationCharges() != null) {
					amount=amount.add(priceCalculateDTO.getLaminationCharges() );
				}
				if(amount!=null ) {
					priceCalculateDTO.setRate(amount.setScale(3, RoundingMode.HALF_EVEN));
					BigDecimal totalAmount = new BigDecimal(BigInteger.ZERO,  2);
					totalAmount = (amount.multiply(BigDecimal.valueOf(priceCalculateDTO.getActualWeight())));
					totalAmount = totalAmount.divide(BigDecimal.valueOf(1000));
					priceCalculateDTO.setTotalPrice(totalAmount.setScale(3, RoundingMode.HALF_EVEN));
				}
				if (priceCalculateDTO.getBasePrice() != null && priceCalculateDTO.getBasePrice().compareTo(BigDecimal.ZERO) > 0) {
					innerStts = true;
				}
				if (deliveryDto != null && "Stock Transfer".equals(deliveryDto.getDeliveryType())) {
					innerStts = true;
					priceCalculateDTO.setRate(BigDecimal.ZERO);
					priceCalculateDTO.setAdditionalPrice(BigDecimal.ZERO);
					priceCalculateDTO.setLaminationCharges(BigDecimal.ZERO);
					priceCalculateDTO.setPackingPrice(BigDecimal.ZERO);
					priceCalculateDTO.setBasePrice(BigDecimal.ZERO);
					priceCalculateDTO.setTotalPrice(BigDecimal.ZERO);
				}
				priceDetailsList.add(priceCalculateDTO);
				mainStts = innerStts;
			}
			
			priceCalculateResponseDTO.setValidationStatus(mainStts);
			if(priceCalculateResponseDTO.isValidationStatus()) {
			    priceCalculateResponseDTO.setRemarks("Thickness range found for all selected Inwards");
			} else {
			    priceCalculateResponseDTO.setRemarks("This thickness range already has a value (rate) defined. Please recheck.");
			}
			priceCalculateResponseDTO.setPriceDetailsList(priceDetailsList);
			setCoilWisePacketSummary(priceCalculateResponseDTO, inwardEntries);
		} catch (Exception e) {
			e.printStackTrace();
		}
		return priceCalculateResponseDTO;
	}

}
