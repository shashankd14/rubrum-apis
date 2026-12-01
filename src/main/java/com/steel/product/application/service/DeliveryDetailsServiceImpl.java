package com.steel.product.application.service;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.steel.product.application.dao.DeliveryDeleteAuditRepository;
import com.steel.product.application.dao.DeliveryDetailsRepository;
import com.steel.product.application.dao.InwardEntryRepository;
import com.steel.product.application.dto.TallyBillingInvoiceListDTO;
import com.steel.product.application.dto.delivery.DeliveryDto;
import com.steel.product.application.dto.delivery.DeliveryItemDetails;
import com.steel.product.application.dto.delivery.DeliveryPacketsDto;
import com.steel.product.application.dto.delivery.DeliveryResponseDto;
import com.steel.product.application.dto.delivery.TallyUpdateStatusDTO;
import com.steel.product.application.dto.delivery.TallyUpdateSttsRequestDTO;
import com.steel.product.application.dto.delivery.ValidatePriceMappingDTO;
import com.steel.product.application.dto.material.MaterialResponseDto;
import com.steel.product.application.dto.materialGradeDto.MaterialGradeDto;
import com.steel.product.application.dto.pricemaster.PriceCalculateDTO;
import com.steel.product.application.dto.pricemaster.PriceCalculateResponseDTO;
import com.steel.product.application.entity.AdminUserEntity;
import com.steel.product.application.entity.DeliveryDeleteAudit;
import com.steel.product.application.entity.DeliveryDetails;
import com.steel.product.application.entity.Instruction;
import com.steel.product.application.entity.InwardEntry;
import com.steel.product.application.entity.Status;
import com.steel.product.application.entity.UserPartyMap;
import com.steel.product.application.util.CommonUtil;
import com.steel.product.jswone.response.SalesOrderSheetResponse;
import com.steel.product.jswone.service.MaterialMasterJswService;
import com.steel.product.jswone.service.SalesOrderJswService;

@Service
public class DeliveryDetailsServiceImpl implements DeliveryDetailsService{

    private final static Logger LOGGER = LoggerFactory.getLogger(DeliveryDetailsServiceImpl.class);

    private DeliveryDetailsRepository deliveryDetailsRepo;

    private InstructionService instructionService;

    private StatusService statusService;

    private InwardEntryService inwardEntryService;

    private PriceMasterService priceMasterService;
    
	@Autowired
	private SalesOrderJswService salesOrderJswService;

	@Autowired
	private DeliveryDeleteAuditRepository deliveryDeleteAuditRepo;

	@Autowired
	private InwardEntryRepository inwardEntryRepo;

	private CommonUtil commonUtil;

	private MaterialMasterJswService materialMasterJswService;

	private SalesOrderService salesOrderService;

	@Autowired
	public DeliveryDetailsServiceImpl(DeliveryDetailsRepository deliveryDetailsRepo,
			InstructionService instructionService, StatusService statusService, InwardEntryService inwardEntryService,
			PriceMasterService priceMasterService, CommonUtil commonUtil,
			MaterialMasterJswService materialMasterJswService, SalesOrderService salesOrderService) {
		this.deliveryDetailsRepo = deliveryDetailsRepo;
		this.instructionService = instructionService;
		this.statusService = statusService;
		this.inwardEntryService = inwardEntryService;
		this.priceMasterService = priceMasterService;
		this.commonUtil = commonUtil;
		this.materialMasterJswService = materialMasterJswService;
		this.salesOrderService = salesOrderService;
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
        LOGGER.info("in save delivery api");
        List<DeliveryItemDetails> deliveryItemDetails = deliveryDto.getDeliveryItemDetails();
		for (DeliveryItemDetails instructionslist : deliveryItemDetails) {
			if(instructionslist.getAdditionalWeight()!=null && instructionslist.getAdditionalWeight()>0) {
				instructionService.updateAdditionalWeight(instructionslist.getInstructionId(), instructionslist.getAdditionalWeight());
			}
			if (instructionslist.getSoNumber() != null && instructionslist.getSoNumber().length()>0 && instructionslist.getMmid() != null && instructionslist.getMmid().length()>0 ) {
				instructionService.updateSonoMmid(instructionslist.getSoNumber(), instructionslist.getMmid(), instructionslist.getInstructionId());
			}
		}
        DeliveryDetails delivery;
        if(deliveryDto.getDeliveryId() != null){
            LOGGER.info("Updating delivery with id "+deliveryDto.getDeliveryId());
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
        LOGGER.info("adding new delivery with id");
        delivery = new DeliveryDetails();

        delivery.setCreatedBy(userId);
        delivery.setUpdatedBy(userId);
		delivery.setVehicleNo(deliveryDto.getVehicleNo());
		delivery.setDeliveryType(deliveryDto.getDeliveryType());
		delivery.setTallyStatus("PENDING");
        delivery.setPackingRateId( deliveryDto.getPackingRateId());
        delivery.setLaminationId( deliveryDto.getLaminationId() );
        float inStockWeight = 0f, weightToDeliver = 0f, parentWeight = 0f;
        Integer deliveredStatusId = 4;
        Status deliveredStatus = statusService.getStatusById(deliveredStatusId);
        Integer readyToDeliverStatusId = 3;
        
        List<Integer> statusIdList=new ArrayList<>();
        statusIdList.add(readyToDeliverStatusId);
        statusIdList.add(deliveredStatusId);
        Map<Integer, String> instructionRemarksMap = deliveryItemDetails.stream().filter(d -> d.getRemarks() != null).collect(Collectors.toMap(d -> d.getInstructionId(), d -> d.getRemarks()));
        
        List<Instruction> instructions = instructionService.findAllByInstructionIdInAndStatus(deliveryItemDetails.stream().map(d -> d.getInstructionId()).collect(Collectors.toList()), statusIdList);
        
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
                    LOGGER.info("instruction has inward id,parentGroupId " + inwardEntry.getInwardEntryId() + " " + parentGroupId);
                    if(parentGroupInstructions == null || !parentGroupInstructions.contains(instruction)) {
                        parentGroupInstructions = new LinkedHashSet<>();
                        parentGroupInstructions.addAll(instructionService.findAllByParentGroupId(parentGroupId));
                        LOGGER.info("total parent group instructions "+parentGroupInstructions.size());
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
                    LOGGER.info("instruction has parent instruction id " + instruction.getParentInstruction().getInstructionId());
                        weightToDeliver = instruction.getActualWeight();
                        childrenInstructions = parentInstruction.getChildInstructions();
                        LOGGER.info("parent instruction has " + childrenInstructions.size() + " children");
                        isAnyInstructionNotDelivered = childrenInstructions.stream().anyMatch(ins -> !ins.getStatus().equals(deliveredStatus));
                        if (!isAnyInstructionNotDelivered) {
                            LOGGER.info("setting parent instruction status delivered as all children of parent instruction " + parentInstruction.getInstructionId() + " have status delivered");
                            parentInstruction.setStatus(deliveredStatus);
                        }
                        LOGGER.info("no status change for parent instruction " + parentInstruction.getInstructionId() + " as all children not delivered");

                } else {
                	
                    LOGGER.info("instruction has inward id " + inwardEntry.getInwardEntryId());
                	//parentWeight = inwardEntry.getInStockWeight();
                    if(instruction.getProcess().getProcessId() == 7 ) {
                        weightToDeliver = instruction.getPlannedWeight();
                    } else {
                        weightToDeliver = (instruction.getActualWeight() == null ? instruction.getPlannedWeight() : instruction.getActualWeight());
                    }
                    childrenInstructions = instruction.getChildInstructions();
                    if (childrenInstructions != null && !childrenInstructions.isEmpty()) {
                        LOGGER.info("inward id" + inwardEntry.getInwardEntryId() + " is a parent instruction with " + childrenInstructions.size() + " children");
                        if (childrenInstructions.stream().anyMatch(ins -> !ins.getStatus().equals(deliveredStatus))) {
                            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "instruction with id " + instruction.getInstructionId() + " has undelivered children instructions");
                                                         //throw new RuntimeException("instruction with id " + instruction.getInstructionId() + " has undelivered children instructions");
                        }
                    }
                }
//                    else {
//                        LOGGER.error("No inward id or parent instruction id found in instruction with id " + instruction.getInstructionId());
//                        throw new RuntimeException("No inward id or parent instruction id found in instruction with id " + instruction.getInstructionId());
//                    }
//                if(weightToDeliver > parentWeight){
//                    LOGGER.error("weight to deliver "+weightToDeliver+" exceeds parent weight "+parentWeight);
//                    throw new RuntimeException("weight to deliver "+weightToDeliver+" exceeds parent weight "+parentWeight);
//                }
                if (weightToDeliver > inStockWeight) {
                    LOGGER.error("weight to deliver " + weightToDeliver + " exceeds in stock weight " + inStockWeight);
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "weight to deliver " + weightToDeliver + " exceeds in stock weight ");
                                                 //throw new RuntimeException("weight to deliver " + weightToDeliver + " exceeds in stock weight " + inStockWeight);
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
        LOGGER.info("saving "+inwardEntryList.size()+" inward entries");
        inwardEntryService.saveAll(inwardEntryList);
        LOGGER.info("saving delivery details");
        deliveryDetailsRepo.save(delivery);
        return delivery;
    }

    @Override
    @Transactional
    public void deleteById(Integer deliveryId) {
        LOGGER.info("inside delete delivery api for delivery id "+deliveryId);
        List<Instruction> instructions = this.findInstructionsByDeliveryId(deliveryId);
        DeliveryDetails deliveryDetails = instructions.get(0).getDeliveryDetails();
        LOGGER.info("deleting delivery "+deliveryDetails.getDeliveryId());
        Integer deliveredStatusId = 4,readyToDeliverStatusId = 3;
        Status deliveredStatus = statusService.getStatusById(deliveredStatusId);
        Status readyToDeliverStatus = statusService.getStatusById(readyToDeliverStatusId);

        InwardEntry inwardEntry = null;
        Instruction parentInstruction = null;
        Integer parentGroupId;
        List<Instruction> groupInstructions = null;

        for(Instruction ins:instructions){
            LOGGER.info("deleting delivery for instruction id "+ins.getInstructionId());
            inwardEntry = ins.getInwardId();
            parentInstruction = ins.getParentInstruction();
            if(inwardEntry == null){
                LOGGER.info("setting inward from parent instruction "+parentInstruction.getInstructionId());
                inwardEntry = parentInstruction.getInwardId();
            }
            parentGroupId = ins.getParentGroupId();
            if(inwardEntry != null && parentGroupId != null){
                LOGGER.info("deleting delivery for parent group instruction with id, "+parentGroupId+" instruction id "+ins.getInstructionId());
                if(groupInstructions == null || (groupInstructions != null && !groupInstructions.isEmpty() &&!groupInstructions.get(0).getGroupId().equals(parentGroupId))){
                    LOGGER.info("fetching group instructions for parent group id "+parentGroupId);
                    groupInstructions = instructionService.findAllByGroupId(parentGroupId);
                    LOGGER.info("group instructions size "+groupInstructions.size());
                    if(groupInstructions.get(0).getStatus().equals(deliveredStatus)) {
                        LOGGER.info("setting group instructions status from delivered to readyToDeliver");
                        groupInstructions.forEach(groupIns -> groupIns.setStatus(readyToDeliverStatus));
                    }
                }
            }
            else if(parentInstruction != null){
                LOGGER.info("instruction has parent instruction id "+parentInstruction.getInstructionId());
                if(parentInstruction.getStatus().equals(deliveredStatus)){
                    parentInstruction.setStatus(readyToDeliverStatus);
                }
            }
            else if(inwardEntry != null){
                LOGGER.info("instruction has inward id " + inwardEntry.getInwardEntryId());
                inwardEntry.setStatus(readyToDeliverStatus);
            }
            else{
                LOGGER.error("No inward id or parent instruction id found in instruction with id " + ins.getInstructionId());
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No inward id or parent instruction id found in instruction with id " + ins.getInstructionId());
                                             //throw new RuntimeException("No inward id or parent instruction id found in instruction with id " + ins.getInstructionId());
            }
            ins.setStatus(readyToDeliverStatus);
            Float inStockWeight = inwardEntry.getInStockWeight();
			Float actualWeight = (ins.getActualWeight() == null ? 0.0f : ins.getActualWeight());
			inwardEntry.setInStockWeight(inStockWeight + actualWeight);
            LOGGER.info("adding instruction actual weight "+actualWeight+" and setting inward inStock weight from "+inStockWeight+" to "+(inStockWeight + actualWeight));
            if(inwardEntry.getStatus().equals(deliveredStatus)){
                LOGGER.info("setting inward " + inwardEntry.getInwardEntryId() + " status to ready to deliver");
                inwardEntry.setStatus(readyToDeliverStatus);
            }
            deliveryDetails.removeInstruction(ins);
        }
        //deliveryDetailsRepo.deleteById(deliveryId);
        deliveryDetails.setDeleted(true);
        deliveryDetailsRepo.save(deliveryDetails);
    }

    /**
     * Hard-deletes a delivery (DC):
     * 1. fetches the delivered packets (instructions) for the deliveryId,
     * 2. adds each packet's actual weight back to its inward's fpresent and inStockWeight,
     * 3. deletes the packets from the instruction table and the delivery row.
     */
    @Override
    @Transactional
    public void deleteDC(Integer deliveryId) {
        LOGGER.info("inside deleteDC for delivery id " + deliveryId);
        List<Instruction> instructions = this.findInstructionsByDeliveryId(deliveryId);
        if (instructions == null || instructions.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No packets found for delivery id " + deliveryId);
        }

        Integer userId = null;
        try {
            userId = commonUtil.getUserId();
        } catch (Exception e) {
            LOGGER.warn("deleteDC: unable to resolve user id for audit - " + e.getMessage());
        }
        Date deletedOn = new Date();
        List<DeliveryDeleteAudit> audits = new ArrayList<>();

        // running fpresent / inStockWeight per inward, so audit before/after is correct when
        // several packets of the same inward are in this DC (the entity itself is not modified)
        Map<Integer, Float> runningFpresent = new HashMap<>();
        Map<Integer, Float> runningInStock = new HashMap<>();
        for (Instruction ins : instructions) {
            InwardEntry inwardEntry = ins.getInwardId();
            if (inwardEntry == null && ins.getParentInstruction() != null) {
                inwardEntry = ins.getParentInstruction().getInwardId();
            }
            if (inwardEntry == null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No inward found for instruction id " + ins.getInstructionId());
            }
            float actualWeight = ins.getActualWeight() != null ? ins.getActualWeight() : 0f;
            Integer inwardId = inwardEntry.getInwardEntryId();
            float fPresent = runningFpresent.containsKey(inwardId) ? runningFpresent.get(inwardId)
                    : (inwardEntry.getFpresent() != null ? inwardEntry.getFpresent() : 0f);
            float inStockWeight = runningInStock.containsKey(inwardId) ? runningInStock.get(inwardId)
                    : (inwardEntry.getInStockWeight() != null ? inwardEntry.getInStockWeight() : 0f);

            int updated = inwardEntryRepo.addBackDeliveredWeight(inwardId, actualWeight);
            if (updated != 1) {
                throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to update inward id " + inwardId);
            }
            runningFpresent.put(inwardId, fPresent + actualWeight);
            runningInStock.put(inwardId, inStockWeight + actualWeight);
            LOGGER.info("deleteDC: instruction " + ins.getInstructionId() + " actual weight " + actualWeight
                    + ", inward " + inwardId + " fpresent " + fPresent + " -> " + (fPresent + actualWeight)
                    + ", inStockWeight " + inStockWeight + " -> " + (inStockWeight + actualWeight));

            DeliveryDeleteAudit audit = new DeliveryDeleteAudit();
            audit.setDeliveryId(deliveryId);
            audit.setInstructionId(ins.getInstructionId());
            audit.setInwardId(inwardEntry.getInwardEntryId());
            audit.setCoilNumber(inwardEntry.getCoilNumber());
            audit.setActualWeight(actualWeight);
            audit.setFpresentBefore(fPresent);
            audit.setFpresentAfter(fPresent + actualWeight);
            audit.setInStockWeightBefore(inStockWeight);
            audit.setInStockWeightAfter(inStockWeight + actualWeight);
            audit.setDeletedBy(userId);
            audit.setDeletedOn(deletedOn);
            audits.add(audit);
        }
        deliveryDeleteAuditRepo.saveAll(audits);

        int deletedPackets = deliveryDetailsRepo.deleteInstructionsByDeliveryId(deliveryId);
        int deletedDelivery = deliveryDetailsRepo.deleteDeliveryByDeliveryId(deliveryId);
        LOGGER.info("deleteDC: deleted " + deletedPackets + " packets and " + deletedDelivery + " delivery row for delivery id " + deliveryId);
    }

    @Override
    public List<DeliveryPacketsDto> deliveryList() {
        List<DeliveryDetails> inwardEntryList = deliveryDetailsRepo.findAllDeliveries();
        LOGGER.info("Delivery details list size "+inwardEntryList.size());
        return inwardEntryList.stream().map(inw -> new DeliveryPacketsDto(inw)).collect(Collectors.toList());
    }
    
    @Override
    public Page<DeliveryDetails> deliveryListPagination(int pageNo, int pageSize, String searchText, String partyId) {
    	Pageable pageable = PageRequest.of((pageNo-1), pageSize);
    	
		if(partyId!=null && partyId.length()>0) {
	    	Page<DeliveryDetails> deliveryList = deliveryDetailsRepo.findAllDeliveries(searchText, Integer.parseInt(partyId), pageable);
	        LOGGER.info("Delivery details list size "+deliveryList.getSize());
	        return deliveryList;
		} else {
			AdminUserEntity adminUserEntity = commonUtil.getUserDetails();
			if ("Y".equals(adminUserEntity.getSuperAdminFlag())) {
				Page<DeliveryDetails> deliveryList = deliveryDetailsRepo.findAllDeliveries(searchText, pageable);
		        LOGGER.info("Delivery details list size "+deliveryList.getSize());
		        return deliveryList;
			} else {
				if(adminUserEntity.getUserPartyMap()!=null && adminUserEntity.getUserPartyMap().size()>0) {
					List<Integer> partyIds=new ArrayList<>();
					for (UserPartyMap userPartyMap : adminUserEntity.getUserPartyMap()) {
						partyIds.add(userPartyMap.getPartyId());
					}
					LOGGER.info("In partyIds === "+partyIds);
					Page<DeliveryDetails> deliveryList = deliveryDetailsRepo.findAllDeliveries(searchText, partyIds, pageable);
					return deliveryList;
				} else {
					Page<DeliveryDetails> deliveryList = deliveryDetailsRepo.findAllDeliveries(searchText, pageable);
			        LOGGER.info("Delivery details list size "+deliveryList.getSize());
			        return deliveryList;
				}
			}
		}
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
        	LOGGER.info("in validatePriceMapping delivery api");
			List<DeliveryItemDetails> deliveryItemDetails = deliveryDto.getDeliveryItemDetails();
			for (DeliveryItemDetails instructionslist : deliveryItemDetails) {
				if(instructionslist.getAdditionalWeight()!=null && instructionslist.getAdditionalWeight()>0) {
					instructionService.updateAdditionalWeight(instructionslist.getInstructionId(), instructionslist.getAdditionalWeight());
				}
			}
			boolean mainStts = false;
			List<PriceCalculateDTO> priceDetailsList=new ArrayList<>();
			List<PriceCalculateDTO> newPriceDetailsList=new ArrayList<>();
			List<Integer> statusIdList=new ArrayList<>();
			statusIdList.add(4);
			statusIdList.add(3);
			
			List<Integer> locationList  = new ArrayList<>(); 
			List<Instruction> instructions = instructionService.findAllByInstructionIdInAndStatus(deliveryItemDetails.stream().map(d -> d.getInstructionId()).collect(Collectors.toList()), statusIdList);
			
			for (Instruction instruction : instructions) {
				boolean innerStts = false;
				InwardEntry inwardEntry = instruction.getInwardId();
		        MaterialResponseDto materialResponseDto = materialMasterJswService.getGradeProductName(inwardEntry.getMmId());
		        MaterialGradeDto materialGradeDto = materialMasterJswService.getSubGradeName(inwardEntry.getMmId());
		        
				/*PriceCalculateDTO priceCalculateDTO = priceMasterService.calculateInstructionWisePrice(
						inwardEntry.getParty().getnPartyId(), BigDecimal.valueOf(inwardEntry.getfThickness()),
						instruction.getProcess().getProcessId(), inwardEntry.getMaterialGrade().getGradeId(),
						deliveryDto.getPackingRateId(), instruction.getActualWeight(), instruction.getActualLength(),
						instruction.getPlannedNoOfPieces(), inwardEntry.getInstructions().size(),
						instruction.getPartDetails().getId());*/
				
				PriceCalculateDTO priceCalculateDTO = priceMasterService.calculateInstructionWisePrice(instruction, deliveryDto.getPackingRateId(), deliveryDto.getLaminationId());

				locationList.add(inwardEntry.getParty().getnPartyId());
				priceCalculateDTO.setLocationId(inwardEntry.getParty().getnPartyId());
				priceCalculateDTO.setCoilNo(inwardEntry.getCoilNumber());
				priceCalculateDTO.setCustomerBatchNo(inwardEntry.getCustomerBatchId());
				priceCalculateDTO.setInstructionId(instruction.getInstructionId());
				priceCalculateDTO.setThickness( inwardEntry.getfThickness());
				if (materialResponseDto != null && materialResponseDto.getMaterialGrade() != null && materialResponseDto.getMaterialGrade().getGradeName() != null) {
					priceCalculateDTO.setMatGradeName(materialResponseDto.getMaterialGrade().getGradeName());
				} else {
					priceCalculateDTO.setMatGradeName("");
				}
				if (materialGradeDto != null && materialGradeDto.getSubGradeName() != null) {
					priceCalculateDTO.setSubGradeName(materialGradeDto.getSubGradeName());
				} else {
					priceCalculateDTO.setSubGradeName("");
				}
				priceCalculateDTO.setActualWeight((instruction.getActualWeight()==null ? instruction.getPlannedWeight() : instruction.getActualWeight()));
				priceCalculateDTO.setWidth( (instruction.getActualWidth() == null ? instruction.getPlannedWidth() : instruction.getActualWidth()));
				priceCalculateDTO.setLength( (instruction.getActualLength() == null ? instruction.getPlannedLength() : instruction.getActualLength()));
				priceCalculateDTO.setSono(instruction.getSono());
				priceCalculateDTO.setMmid(instruction.getMmid());
				Float actualTotalWeight = priceCalculateDTO.getActualWeight();
				if (instruction.getAdditionalWeight() != null && instruction.getAdditionalWeight() > 0) {
					priceCalculateDTO.setAdditionalWeight(instruction.getAdditionalWeight());
					actualTotalWeight = priceCalculateDTO.getActualWeight() + priceCalculateDTO.getAdditionalWeight();
				}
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
					totalAmount = (amount.multiply(BigDecimal.valueOf(actualTotalWeight)));
					totalAmount = totalAmount.divide(BigDecimal.valueOf(1000));
					priceCalculateDTO.setTotalPrice(totalAmount.setScale(3, RoundingMode.HALF_EVEN));
				}
				if (priceCalculateDTO.getBasePrice() != null && priceCalculateDTO.getBasePrice().compareTo(BigDecimal.ZERO) > 0) {
					//if (priceCalculateDTO.getPackingPrice() != null && priceCalculateDTO.getPackingPrice().compareTo(BigDecimal.ZERO) > 0) {
						innerStts = true;
					//}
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
			Map<Integer, List<String>> locationWiseSOMap = salesOrderService.fetchMappedSOList(locationList);
		       
			for(PriceCalculateDTO priceCalculateDTO : priceDetailsList) {
				priceCalculateDTO.setMappedSOList(locationWiseSOMap.get(priceCalculateDTO.getLocationId()));
				newPriceDetailsList.add(priceCalculateDTO);
			}
			priceCalculateResponseDTO.setPriceDetailsList(newPriceDetailsList);
		} catch (Exception e) {
			e.printStackTrace();
		}
		return priceCalculateResponseDTO;
	}

	@Override
	@Transactional
	public DeliveryDetails updateTallyStatus(TallyUpdateSttsRequestDTO deliveryDto) {
		LOGGER.info("in updateTallyStatus");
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
			LOGGER.info("in validatePriceMapping delivery api");
			List<Integer> locationList  = new ArrayList<>(); 
			boolean mainStts = false;
			List<PriceCalculateDTO> priceDetailsList=new ArrayList<>();

			for (DeliveryItemDetails req : deliveryDto.getInwardList()) {
				Integer inwardId  =  req.getInwardId();
				InwardEntry inwardEntry =  inwardEntryService.getByEntryId(inwardId);
		        MaterialResponseDto materialResponseDto = materialMasterJswService.getGradeProductName(inwardEntry.getMmId());
		        MaterialGradeDto materialGradeDto = materialMasterJswService.getSubGradeName(inwardEntry.getMmId());
		        SalesOrderSheetResponse soDetails = salesOrderJswService.fetchMappedSheetSONo(inwardId);
				
				boolean innerStts = false;
				PriceCalculateDTO priceCalculateDTO = priceMasterService.calculateInwardWisePrice(inwardEntry, deliveryDto.getPackingRateId(), deliveryDto.getLaminationId());

		        locationList.add(inwardEntry.getParty().getnPartyId());
		        priceCalculateDTO.setLocationId(inwardEntry.getParty().getnPartyId());
				priceCalculateDTO.setCoilNo(inwardEntry.getCoilNumber());
				priceCalculateDTO.setCustomerBatchNo(inwardEntry.getCustomerBatchId());
				priceCalculateDTO.setInstructionId(inwardEntry.getInwardEntryId());
				priceCalculateDTO.setThickness( inwardEntry.getfThickness());
				priceCalculateDTO.setWidth( inwardEntry.getfWidth());
				priceCalculateDTO.setLength( inwardEntry.getfLength() );
				priceCalculateDTO.setActualWeight(inwardEntry.getFpresent());
				if (materialResponseDto != null && materialResponseDto.getMaterialGrade() != null && materialResponseDto.getMaterialGrade().getGradeName() != null) {
					priceCalculateDTO.setMatGradeName(materialResponseDto.getMaterialGrade().getGradeName());
				} else {
					priceCalculateDTO.setMatGradeName("");
				}
				if(materialGradeDto !=null && materialGradeDto.getSubGradeName() !=null ) {
					priceCalculateDTO.setSubGradeName(materialGradeDto.getSubGradeName());
				} else {
					priceCalculateDTO.setSubGradeName("");
				}
				if (soDetails != null && soDetails.getRefNo() != null && soDetails.getRefNo().length() > 0) {
					priceCalculateDTO.setSono(soDetails.getRefNo());
					priceCalculateDTO.setMmid(soDetails.getMmid());
				}
				
				Float actualTotalWeight = priceCalculateDTO.getActualWeight();
				if (req.getAdditionalWeight() != null && req.getAdditionalWeight() > 0) {
					priceCalculateDTO.setAdditionalWeight(req.getAdditionalWeight());
					actualTotalWeight = priceCalculateDTO.getActualWeight() + priceCalculateDTO.getAdditionalWeight();
				}
				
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
					totalAmount = (amount.multiply(BigDecimal.valueOf(actualTotalWeight)));
					totalAmount = totalAmount.divide(BigDecimal.valueOf(1000));
					priceCalculateDTO.setTotalPrice(totalAmount.setScale(3, RoundingMode.HALF_EVEN));
				}
				if (priceCalculateDTO.getBasePrice() != null && priceCalculateDTO.getBasePrice().compareTo(BigDecimal.ZERO) > 0) {
					//if (priceCalculateDTO.getPackingPrice() != null && priceCalculateDTO.getPackingPrice().compareTo(BigDecimal.ZERO) > 0) {
						innerStts = true;
					//}
				}
				priceDetailsList.add(priceCalculateDTO);
				mainStts = innerStts;
			}
			Map<Integer, List<String>> locationWiseSOMap = salesOrderService.fetchMappedSOList(locationList);
			List<PriceCalculateDTO> newPriceDetailsList=new ArrayList<>();

			priceCalculateResponseDTO.setValidationStatus(mainStts);
			if(priceCalculateResponseDTO.isValidationStatus()) {
			    priceCalculateResponseDTO.setRemarks("Thickness range found for all selected Inwards");
			} else {
			    priceCalculateResponseDTO.setRemarks("This thickness range already has a value (rate) defined. Please recheck.");
			}

			for(PriceCalculateDTO priceCalculateDTO : priceDetailsList) {
				priceCalculateDTO.setMappedSOList(locationWiseSOMap.get(priceCalculateDTO.getLocationId()));
				newPriceDetailsList.add(priceCalculateDTO);
			}
			priceCalculateResponseDTO.setPriceDetailsList(newPriceDetailsList);
		} catch (Exception e) {
			e.printStackTrace();
		}
		return priceCalculateResponseDTO;
	}

    @Override
    public Page<Object[]> listAllDeliveryList(int pageNo, int pageSize, String searchText, String partyId) {
    	Pageable pageable = PageRequest.of((pageNo-1), pageSize);
    	
    	List<Integer> partyIds = new ArrayList<>();
		boolean partyIdsFlag = false;
		if(partyId!=null && partyId.length()>0) {
			partyIds.add(Integer.parseInt(partyId));
			partyIdsFlag = true;
		} else {
			AdminUserEntity adminUserEntity = commonUtil.getUserDetails();
			if ("Y".equals(adminUserEntity.getSuperAdminFlag())) {
				partyIdsFlag = false;
				partyIds = new ArrayList<>();
			} else {
				if (adminUserEntity.getUserPartyMap() != null && adminUserEntity.getUserPartyMap().size() > 0) {
					partyIds = new ArrayList<>();
					for (UserPartyMap userPartyMap : adminUserEntity.getUserPartyMap()) {
						partyIds.add(userPartyMap.getPartyId());
						partyIdsFlag = true;
					}
					LOGGER.info("In partyIds === " + partyIds);
				} else {
					partyIdsFlag = false;
					partyIds = new ArrayList<>();
				}
			}
		}

		Page<Object[]> deliveryList = deliveryDetailsRepo.listAllDeliveryList(searchText, partyIds, partyIdsFlag, pageable);
		
		
		
		return deliveryList;
	}

	@Override
	public List<DeliveryPacketsDto> getDeliveryDetails(List<Integer> deliveryIdList, Map<Integer, String> userMap) {
		List<Object[]> deliveryList = deliveryDetailsRepo.getDeliveryDetails(deliveryIdList);
		List<DeliveryPacketsDto> packetsList = new ArrayList<DeliveryPacketsDto>();
		for (Object[] result : deliveryList) {
			DeliveryPacketsDto parent = new DeliveryPacketsDto();

			DeliveryResponseDto  deliveryDetails=new DeliveryResponseDto();
			deliveryDetails.setDeliveryId(result[0] != null ? (Integer) result[0] : null); 
			deliveryDetails.setVehicleNo(result[1] != null ? (String) result[1] : null); 
			deliveryDetails.setPackingRateId(result[2] != null ? (Integer) result[2] : null); 
			deliveryDetails.setLaminationId(result[3] != null ? (Integer) result[3] : null); 
			deliveryDetails.setTotalWeight(result[4] != null ? ((Number) result[4]).floatValue() : null);
			deliveryDetails.setCreatedBy(result[5] != null ? (Integer) result[5] : null); 
			deliveryDetails.setCreatedByName(userMap.get(deliveryDetails.getCreatedBy()));
			deliveryDetails.setUpdatedBy (result[6] != null ? (Integer) result[6] : null); 
			deliveryDetails.setCreatedOn(result[7] != null ? (Date) result[7] : null); 
			deliveryDetails.setUpdatedOn (result[8] != null ? (Date) result[8] : null); 
			deliveryDetails.setCustomerInvoiceNo(result[9] != null ? (String) result[9] : null); 
			deliveryDetails.setCustomerInvoiceDate(result[10] != null ? (Date) result[10] : null); 
			deliveryDetails.setInvAdjRemarks(result[11] != null ? (String) result[11] : null); 
			deliveryDetails.setZohoSyncStts(result[12] != null ? (String) result[12] : null); 
			deliveryDetails.setSalesInvoiceNo(result[13] != null ? (String) result[13] : null); 
			deliveryDetails.setDeleted(result[14] != null ? (Boolean) result[14] : null); 
			parent.setPartyName(result[15] != null ? (String) result[15] : null); 
			parent.setDeliveryDetails(deliveryDetails); 
			packetsList.add(parent);
		}
		return packetsList;
	}

}
