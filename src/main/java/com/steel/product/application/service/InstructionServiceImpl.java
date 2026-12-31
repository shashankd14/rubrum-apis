package com.steel.product.application.service;

import com.steel.product.application.dao.DeliveryDetailsRepository;
import com.steel.product.application.dao.InstructionRepository;
import com.steel.product.application.dao.InwardEntryRepository;
import com.steel.product.application.dao.PartDetailsRepository;
import com.steel.product.application.dto.delivery.DeliveryDto;
import com.steel.product.application.dto.instruction.*;
import com.steel.product.application.dto.partDetails.PartDetailsResponse;
import com.steel.product.application.dto.partDetails.PartDetailsRequest;
import com.steel.product.application.dto.pdf.InstructionResponsePdfDto;
import com.steel.product.application.dto.pdf.InwardEntryPdfDto;
import com.steel.product.application.dto.pdf.PartDetailsPdfResponse;
import com.steel.product.application.dto.qrcode.QRCodeResponse;
import com.steel.product.application.dto.quality.KQPPartyMappingResponse;
import com.steel.product.application.entity.*;
import com.steel.product.application.entity.Process;
import com.steel.product.application.exception.MockException;
import com.steel.product.application.mapper.InstructionMapper;
import com.steel.product.application.mapper.PartDetailsMapper;
import com.steel.product.application.mapper.TotalLengthAndWeight;

import lombok.extern.log4j.Log4j2;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Log4j2
public class InstructionServiceImpl implements InstructionService {

    Integer slitProcessId = 2;
    Integer cutProcessId = 1;
    Integer slitAndCutProcessId = 3;
    Integer inProgressStatusId = 2;

    private static final DecimalFormat decfor = new DecimalFormat("0.00");  

    private static final Logger LOGGER = LoggerFactory.getLogger(InstructionServiceImpl.class);

    private InstructionRepository instructionRepository;

    private InwardEntryRepository inwardEntryRepository;

    private DeliveryDetailsRepository deliveryDetailsRepository;

    private PartDetailsRepository partDetailsRepository;

    private QualityService qualityService;
    
    private InwardEntryService inwardService;

    private ProcessService processService;

    private StatusService statusService;

    private PacketClassificationService packetClassificationService;

    private EndUserTagsService endUserTagsService;

    private PartDetailsService partDetailsService;

    private PartDetailsMapper partDetailsMapper;

    private InstructionMapper instructionMapper;

	@Autowired
	public InstructionServiceImpl(InstructionRepository instructionRepository,
			InwardEntryRepository inwardEntryRepository, InwardEntryService inwardService,
			ProcessService processService, StatusService statusService,
			PacketClassificationService packetClassificationService, EndUserTagsService endUserTagsService,
			PartDetailsService partDetailsService, PartDetailsMapper partDetailsMapper,
			InstructionMapper instructionMapper, DeliveryDetailsRepository deliveryDetailsRepository,
			QualityService qualityService, PartDetailsRepository partDetailsRepository) {
        this.instructionRepository = instructionRepository;
        this.inwardEntryRepository = inwardEntryRepository;
        this.deliveryDetailsRepository = deliveryDetailsRepository;
        this.inwardService = inwardService;
        this.processService = processService;
        this.statusService = statusService;
        this.packetClassificationService = packetClassificationService;
        this.endUserTagsService = endUserTagsService;
        this.partDetailsService = partDetailsService;
        this.partDetailsMapper = partDetailsMapper;
        this.instructionMapper = instructionMapper;
        this.qualityService = qualityService;
        this.partDetailsRepository =partDetailsRepository;
    }

    @Override
    public List<Instruction> getAll() {
        return instructionRepository.getAll();
    }

    @Override
    public List<Instruction> getAllWIP() {
        return instructionRepository.getAllWIP();
    }

    @Override
    public List<Instruction> getAllWIPList() {
        return instructionRepository.getAllWIPList();
    }

    @Override
    public Instruction getById(int theId) {

        Optional<Instruction> result = instructionRepository.findById(theId);

        Instruction theInstruction = null;

        if (result.isPresent()) {
            theInstruction = result.get();
        } else {
            // we didn't find the employee
            throw new RuntimeException("Did not find instruction id - " + theId);
        }

        return theInstruction;
    }

//    @Override
//    @Transactional
//    public ResponseEntity<Object> addCutInstruction(List<InstructionSaveRequestDto> cutInstructionSaveRequestDtos) {
//        LOGGER.info("inside save cut instruction method");
//        LOGGER.info("no of requests " + cutInstructionSaveRequestDtos.size());
//        Map<PartDetails, List<InstructionRequestDto>> instructionPlanAndListMap = new HashMap<>();
//        partDetailsRequest partDetailsRequest;
//        InstructionRequestDto instructionRequestDto = cutInstructionSaveRequestDtos.get(0).getInstructionRequestDTOs().get(0);
//        Integer inwardId = instructionRequestDto.getInwardId();
//        Integer parentInstructionId = instructionRequestDto.getParentInstructionId();
//        Integer groupId = instructionRequestDto.getGroupId();
//        boolean fromInward = false, fromParentInstruction = false, fromGroup = false;
//
//        InwardEntry inwardEntry;
//        Instruction parentInstruction = null;
//        PartDetails partDetails = null;
//        String partDetailsId;
//        Process process;
//        double incomingWeight = 0f, availableWeight = 0f, existingWeight = 0f, remainingWeight = 0f;
//        double incomingLength = 0f, availableLength = 0f, existingLength = 0f, remainingLength = 0f;
//
//        if (inwardId != null && groupId != null) {
//            LOGGER.info("adding instructions from inward "+ inwardId +", group id " + groupId);
//            inwardEntry = inwardService.getByInwardEntryId(inwardId);
//            TotalLengthAndWeight totalLengthAndWeight = this.sumOfPlannedLengthAndWeightOfInstructionsHavingGroupId(groupId);
//            availableWeight = totalLengthAndWeight.getTotalWeight();
//            availableLength = totalLengthAndWeight.getTotalLength();
//            LOGGER.info("available length,weight for instructions with group id "+groupId+ " is "+availableLength+", "+availableWeight);
//            process = processService.getById(this.slitAndCutProcessId);
//            partDetailsId = null;
//            fromGroup = true;
//        } else if (inwardId != null) {
//            LOGGER.info("adding instructions from inward id " + inwardId);
//            inwardEntry = inwardService.getByInwardEntryId(inwardId);
//            availableWeight = inwardEntry.getFpresent();
//            availableLength = inwardEntry.getAvailableLength();
//            LOGGER.info("available length,weight of inward "+inwardEntry.getInwardEntryId()+" is "+availableLength+", "+availableWeight);
//            process = processService.getById(cutProcessId);
//            partDetailsId = "DOC_" + System.nanoTime();
//            fromInward = true;
//        } else if (parentInstructionId != null) {
//                LOGGER.info("adding instructions from parent instruction id " + parentInstructionId);
//                TotalLengthAndWeight totalLengthAndWeight = this.sumOfPlannedLengthAndWeightOfInstructionsHavingParentInstructionId(parentInstructionId);
//                existingLength = totalLengthAndWeight.getTotalLength();
//                existingWeight = totalLengthAndWeight.getTotalWeight();
//                LOGGER.info("existing length,weight is " +existingLength+", " +existingWeight);
//                parentInstruction = this.findInstructionById(parentInstructionId);
//                inwardEntry = parentInstruction.getInwardId();
//                availableWeight = parentInstruction.getPlannedWeight();
//                LOGGER.info("available length,weight is" + availableLength+", "+availableWeight);
//                process = processService.getById(cutProcessId);
//                partDetailsId = "DOC_" + System.nanoTime();
//                fromParentInstruction = true;
//            }
//        else {
//                return new ResponseEntity<Object>("Invalid request.", HttpStatus.BAD_REQUEST);
//            }
//        if (inwardEntry.getFpresent() < 0) {
//            LOGGER.error("inward has negative fPresent value "+inwardEntry.getFpresent());
//            return new ResponseEntity<Object>("Inward with id " + inwardId + " has invalid fpresent value " + inwardEntry.getFpresent(), HttpStatus.BAD_REQUEST);
//        }
//
//        for (InstructionSaveRequestDto cutInstructionDto : cutInstructionSaveRequestDtos) {
//            incomingWeight += cutInstructionDto.getInstructionRequestDTOs().stream().filter(dto -> dto.getPlannedWeight() != null).reduce(0f, (sum, dto) -> sum + dto.getPlannedWeight(), Float::sum);
//            incomingLength += cutInstructionDto.getInstructionRequestDTOs().stream().filter(dto -> dto.getPlannedWeight() != null).reduce(0f, (sum, dto) -> sum + dto.getPlannedLength(), Float::sum);
//            partDetailsRequest = cutInstructionDto.getPartDetailsRequest();
//            if(!fromGroup) {
//                PartDetails partDetails1 = partDetailsMapper.toEntityForCut(partDetailsRequest);
//                partDetails1.setPartDetailsId(partDetailsId);
//                instructionPlanAndListMap.put(partDetails1, cutInstructionDto.getInstructionRequestDTOs());
//            }else{
//                instructionPlanAndListMap.put(null, cutInstructionDto.getInstructionRequestDTOs());
//            }
//
//        }
//
//        remainingWeight = availableWeight - existingWeight - incomingWeight;
//        remainingLength = availableLength - existingLength - incomingLength;
//        LOGGER.info("remaining length,weight is "+remainingLength+", "+remainingWeight);
//        if (fromGroup && Math.abs(remainingWeight) > 1f) {
//            return new ResponseEntity<Object>("Input instructions total weight must be equal to instructions with group id " + groupId, HttpStatus.BAD_REQUEST);
//        } else if (!fromGroup && remainingWeight < 0f) {
//            LOGGER.error("remaining weight is invalid " + remainingWeight);
//            return new ResponseEntity<Object>("inward " + inwardId + " has no available weight for processing.", HttpStatus.BAD_REQUEST);
//        }
//        if(remainingLength < 0f){
//            LOGGER.error("remaining length is invalid "+ remainingLength);
//            return new ResponseEntity<Object>("inward " + inwardId + " has no available length for processing.", HttpStatus.BAD_REQUEST);
//        }
//        if (fromInward) {
//            LOGGER.info("setting fPresent for inward " + inwardEntry.getInwardEntryId() + " to " + remainingWeight);
//            inwardEntry.setFpresent((float) remainingWeight);
//            inwardEntry.setAvailableLength((float)remainingLength);
//        }
//        Status inProgressStatus = statusService.getStatusById(inProgressStatusId);
//        inwardEntry.setStatus(inProgressStatus);
//        List<Instruction> savedInstructionList = new ArrayList<Instruction>();
//        for (PartDetails pd : instructionPlanAndListMap.keySet()) {
//            for (InstructionRequestDto requestDto : instructionPlanAndListMap.get(pd)) {
//                Instruction instruction = instructionMapper.toEntity(requestDto);
//                instruction.setProcess(process);
//                instruction.setStatus(inProgressStatus);
//                if (fromParentInstruction) {
//                    parentInstruction.addChildInstruction(instruction);
//                } else if (fromInward) {
//                    inwardEntry.addInstruction(instruction);
//                } else {
//                    inwardEntry.addInstruction(instruction);
//                    instruction.setParentGroupId(groupId);
//                }
//                if(pd != null) {
//                    pd.addInstruction(instruction);
//                }
//                savedInstructionList.add(instruction);
//            }
//        }
//        LOGGER.info("saving " + instructionPlanAndListMap.keySet().size() + " part details objects");
//        if(fromGroup) {
//            savedInstructionList = saveAll(savedInstructionList);
//            return new ResponseEntity<>(savedInstructionList.stream().map(i -> Instruction.valueOf(i)), HttpStatus.OK);
//        }
//        List<PartDetails> partDetailsList = partDetailsService.saveAll(instructionPlanAndListMap.keySet());
//        List<PartDetailsResponse> partDetailsResponseList = partDetailsMapper.toResponseDto(partDetailsList);
//
//        if (fromParentInstruction) {
//            instructionRepository.save(parentInstruction);
//        } else if (fromInward) {
//            inwardService.saveEntry(inwardEntry);
//        }
//        return new ResponseEntity<Object>(partDetailsResponseList, HttpStatus.CREATED);
//    }

    @Override
    @Transactional
    public void deleteById(Integer instructionId) {
        LOGGER.info("inside delete instruction method");
        Instruction deleteInstruction = instructionRepository.getOne(instructionId);
        Integer inProgressStatusId = 2, readyToDeliverStatusId = 3, receivedStatusId = 1, despatchedStatusId = 4, statusId = 0;

//        if(deleteInstruction.getInwardId() != null && deleteInstruction.getParentGroupId() != null)
        // Read before the delivery link is cleared. Status, not the link, tells if it is delivered:
        // a cancelled delivery keeps the link, but its weight is already back in stock.
        boolean delivered = deleteInstruction.getStatus() != null && deleteInstruction.getStatus().getStatusId() == despatchedStatusId
                && deleteInstruction.getDeliveryDetails() != null;
        deleteInstruction.setPacketClassification(null);
        deleteInstruction.setDeliveryDetails(null);
        if (deleteInstruction.getInwardId() != null) {
            InwardEntry inwardEntry = deleteInstruction.getInwardId();
            // cuts made from slits (parent group id) never reduced fpresent, so they do not give it back
            if (deleteInstruction.getParentGroupId() == null && deleteInstruction.getPlannedWeight() != null && inwardEntry.getFpresent() != null) {
                inwardEntry.setFpresent((inwardEntry.getFpresent() + deleteInstruction.getPlannedWeight()));
            }
            if (delivered && deleteInstruction.getActualWeight() != null && inwardEntry.getInStockWeight() != null) {
                inwardEntry.setInStockWeight(inwardEntry.getInStockWeight() + deleteInstruction.getActualWeight());
            }
            inwardEntry.removeInstruction(deleteInstruction);
            inwardEntryRepository.save(inwardEntry);
            // not deleteInstruction.getInwardId(): removeInstruction has just set it to null
            updateCoilStatus(inwardEntry.getInwardEntryId());
        } else if (deleteInstruction.getParentInstruction() != null) {
            Instruction parentInstruction = deleteInstruction.getParentInstruction();
            parentInstruction.removeChildInstruction(deleteInstruction);
            instructionRepository.save(parentInstruction);
        } else {
            throw new RuntimeException("Cannot find inward or parent instruction from the instruction");
        }
    }

    @Override
    public List<Instruction> findAllByGroupId(Integer groupId) {
        return instructionRepository.findByGroupId(groupId);
    }

    @Override
    public List<Instruction> findAllByParentGroupId(Integer parentGroupId) {
        return instructionRepository.findByParentGroupId(parentGroupId);
    }

    @Override
    public List<Instruction> findAllByParentInstructionId(Integer parentInstructionId) {
        return instructionRepository.findByParentInstructionId(parentInstructionId);
    }

    @Override
    public void updateInstructionWithDeliveryRemarks(int deliveryId,
                                                     String remarks, int instructionId) {
        instructionRepository.updateInstructionWithDeliveryRemarks(instructionId, deliveryId, remarks);
    }

    @Override
    public Instruction findInstructionById(Integer instructionId) {
        Optional<Instruction> instructionOptional = instructionRepository.findInstructionById(instructionId);
        if (!instructionOptional.isPresent()) {
            throw new RuntimeException("instruction with id " + instructionId + " is not found");
        }
        return instructionOptional.get();
    }

    @Override
    public List<Instruction> saveAll(List<Instruction> instructions) {
        return instructionRepository.saveAll(instructions);
    }

    @Override
    @Transactional
    public ResponseEntity<Object> updateInstruction(InstructionFinishDto instructionFinishDto, int userId) {
        LOGGER.info("in finish instruction method");
        List<InstructionRequestDto> InstructionRequestDtos = instructionFinishDto.getInstructionDtos();
        List<Instruction> updatedInstructionList = new ArrayList<Instruction>();
        Instruction instruction;
        Integer inProgressStatusId = 2, readyToDeliverStatusId = 3, receivedStatusId = 1, despatchedStatusId = 4, statusId = 0;
        Status inProgressStatus = statusService.getStatusById(inProgressStatusId);
        Status readyToDeliverStatus = statusService.getStatusById(readyToDeliverStatusId);
        Status currentStatus;
        Float scrapWeight=0f;
        Long partDetailsId = null;
        HttpHeaders headers = new HttpHeaders();
		headers.set("Content-Type", "application/json");

		if ("WIPtoFG".equalsIgnoreCase(instructionFinishDto.getTaskType())) { // WIPtoFG
			statusId = inProgressStatusId;
			currentStatus = readyToDeliverStatus;
		} else if ("WIPtoWIP".equalsIgnoreCase(instructionFinishDto.getTaskType())) { // WIPtoFG
			statusId = inProgressStatusId;
			currentStatus = inProgressStatus;
		} else if ("FGtoWIP".equalsIgnoreCase(instructionFinishDto.getTaskType())) { // FGtoWIP .... cancel finish
			statusId = readyToDeliverStatusId;
			currentStatus = inProgressStatus;
		} else { // FGtoFG .... edit finish
			statusId = readyToDeliverStatusId;
			currentStatus = readyToDeliverStatus;
		}
		// Validate the request BEFORE any entity is modified: returning a ResponseEntity after
		// entities were changed would still commit those changes (dirty checking).
		if (InstructionRequestDtos == null || InstructionRequestDtos.isEmpty()) {
			return new ResponseEntity<Object>("{\"status\": \"failure\", \"message\":\"No instructions in request\"}", headers, HttpStatus.BAD_REQUEST);
		}
		for (InstructionRequestDto ins : InstructionRequestDtos) {
			if (ins.getInstructionId() == 0 || ins.getActualWeight() == null) {
				return new ResponseEntity<Object>("{\"status\": \"failure\", \"message\":\"instructionId and actualWeight are required for every packet\"}", headers, HttpStatus.BAD_REQUEST);
			}
		}

		// No try/catch here: if the check itself fails, the update must not go ahead without it,
		// and a swallowed repository exception would mark the transaction rollback-only anyway.
		BigDecimal pt = calculatePTinUpdate(instructionFinishDto);
		if (pt.compareTo(BigDecimal.ZERO) > 0) {
			log.info("Positive tolerance available: {} KG", pt);

			Map<String, Object> body = new LinkedHashMap<>();
			body.put("status", "failure");
			body.put("code", "PACKETS_WEIGHT_EXCEEDS_COIL");
			body.put("message", "Total processing weight should not be greater than coil weight");
			return new ResponseEntity<>(body, headers, HttpStatus.BAD_REQUEST);
		}

        List<Instruction> instructions = this.findAllByInstructionIdInAndStatus(InstructionRequestDtos.stream()
                .map(ins -> ins.getInstructionId()).collect(Collectors.toList()), statusId);

        Map<Integer, Instruction> instructionsMap = instructions.stream().collect(Collectors.toMap(ins -> ins.getInstructionId(), ins -> ins));
        if(instructionsMap.isEmpty()){
        	LOGGER.error("no instructions found in progress status");
			return new ResponseEntity<Object>("{\"status\": \"failure\", \"message\":\"All Instructions were already finished\"}", new HttpHeaders(), HttpStatus.UNPROCESSABLE_ENTITY);
		}
        Map<Integer, PacketClassification> packetClassificationMap = packetClassificationService.findAllByPacketClassificationIdIn(InstructionRequestDtos.stream()
                .map(ins -> ins.getPacketClassificationId()).collect(Collectors.toList())).stream().collect(Collectors.toMap(p -> p.getClassificationId(), p -> p));

        Map<Integer, EndUserTagsEntity> endUserTagsEntityMap = endUserTagsService.findAllByTagIdIn(InstructionRequestDtos.stream()
                .map(ins -> ins.getEndUserTagId()).collect(Collectors.toList())).stream().collect(Collectors.toMap(p -> p.getTagId(), p -> p));

		for (InstructionRequestDto ins : InstructionRequestDtos) {
			if (ins.getPacketClassificationId() != null && ins.getPacketClassificationId() > 0
					&& !packetClassificationMap.containsKey(ins.getPacketClassificationId())) {
				return new ResponseEntity<Object>("{\"status\": \"failure\", \"message\":\"Invalid packet classification id " + ins.getPacketClassificationId() + "\"}", headers, HttpStatus.BAD_REQUEST);
			}
		}

        for (InstructionRequestDto ins : InstructionRequestDtos) {
            instruction = instructionsMap.get(ins.getInstructionId());
            if (instruction == null) {
                continue;
            }
            if (instruction.getPartDetails() != null) {
                partDetailsId = instruction.getPartDetails().getId();
            }
            if(instruction.getChildInstructions().stream().anyMatch(ins1 -> ins1.getStatus().equals(inProgressStatus))){
                throw new RuntimeException("instruction with id "+instruction.getInstructionId()+" has children with in progress status");
            }
            scrapWeight = scrapWeight + scrapChange(instructionFinishDto.getTaskType(), instruction, ins);
            instruction.setActualLength(ins.getActualLength());
            instruction.setActualWidth(ins.getActualWidth());
            instruction.setActualWeight(ins.getActualWeight());
            instruction.setActualNoOfPieces(ins.getActualNoOfPieces());
            // status is decided per packet: a WIP packet must not change the status of the packets after it
            Status packetStatus = currentStatus;
            if(ins.getPacketClassificationId()!=null && ins.getPacketClassificationId() >0 ) {
                PacketClassification packetClassificationEntity=packetClassificationMap.get(ins.getPacketClassificationId());
                if("WIP".equals(packetClassificationEntity.getClassificationName()) ||
                	"WIP (SFCP)".equals(packetClassificationEntity.getClassificationName()) ) {
                	packetStatus = inProgressStatus;
                }
                instruction.setPacketClassification(packetClassificationEntity);
            } else {
                instruction.setPacketClassification(null);
            }
            instruction.setEndUserTagsEntity(endUserTagsEntityMap.get(ins.getEndUserTagId()));
            instruction.setStatus(packetStatus);
            instruction.setUpdatedBy(userId);
            instruction.setFinishedDate(new Date());
            updatedInstructionList.add(instruction);
        }
        instructionRepository.saveAll(updatedInstructionList);
        LOGGER.info("saved all instructions");
        boolean isAnyInstructionInProgress = false;
        Instruction savedInstruction = updatedInstructionList.get(0);
        InwardEntry inwardEntry = savedInstruction.getInwardId();
        Instruction parentInstruction = savedInstruction.getParentInstruction();
        // coil of this packet: directly, or through the parent instruction for child packets
        InwardEntry coil = inwardEntry != null ? inwardEntry
                : (parentInstruction != null ? parentInstruction.getInwardId() : null);
		if (scrapWeight != 0 && coil != null) {
			float currentScrap = coil.getScrapWeight() != null ? coil.getScrapWeight() : 0f;
			coil.setScrapWeight(Math.max(0f, currentScrap + scrapWeight));
		}
        Integer parentGroupId = savedInstruction.getParentGroupId();
        List<Instruction> parentGroupInstructions;
        List<Instruction> groupInstructions;

        if (inwardEntry != null && parentGroupId != null) {
            LOGGER.info("instruction has group id " + parentGroupId);
            parentGroupInstructions = instructionRepository.findByParentGroupId(parentGroupId);
            isAnyInstructionInProgress = parentGroupInstructions.stream().anyMatch(gin -> gin.getStatus().equals(inProgressStatus));
            if (!isAnyInstructionInProgress) {
                LOGGER.info("group instructions with group id " + parentGroupId + " ready to deliver");
                groupInstructions = instructionRepository.findByGroupId(parentGroupId);
                groupInstructions.forEach(in -> in.setStatus(readyToDeliverStatus));
                instructionRepository.saveAll(groupInstructions);
            }
            LOGGER.info("group instructions with group id " + parentGroupId + " is in progress");
        } else if (inwardEntry != null) {
            LOGGER.info("instruction has inward " + savedInstruction.getInwardId().getInwardEntryId());
            isAnyInstructionInProgress = inwardEntry.getInstructions().stream().anyMatch(cin -> cin.getStatus().equals(inProgressStatus));
            if (!isAnyInstructionInProgress) {
                LOGGER.info("inward " + inwardEntry + " ready to deliver");
                inwardEntry.setStatus(readyToDeliverStatus);
                inwardService.saveEntry(inwardEntry);
            }
            LOGGER.info("inward " + inwardEntry + " is in progress");
        } else if (parentInstruction != null) {
            LOGGER.info("instruction has parent instruction " + savedInstruction.getParentInstruction().getInstructionId());
            Set<Instruction> childrenInstructions = parentInstruction.getChildInstructions();
            LOGGER.info("parent instruction has children "+childrenInstructions.size());
            isAnyInstructionInProgress = childrenInstructions.stream().anyMatch(cin -> cin.getStatus().equals(inProgressStatus));
            if (!isAnyInstructionInProgress) {
                LOGGER.info("parent instruction " + parentInstruction.getInstructionId() + " ready to deliver");
                Float parentActualWeight = childrenInstructions.stream().map(in -> in.getActualWeight()).reduce(0f, Float::sum);
                LOGGER.info("parent actual weight "+parentActualWeight);
                parentInstruction.setActualWeight(parentActualWeight);
                parentInstruction.setStatus(readyToDeliverStatus);
                parentInstruction.setFinishedDate(new Date());
                LOGGER.info("saving parent instruction id " + parentInstruction.getInstructionId());
                instructionRepository.save(parentInstruction);
            }
        } else {
            LOGGER.error("no inwardId, parentInstructionId or parentGroupId found");
            throw new RuntimeException("Invalid request");
        }

		if (partDetailsId != null && partDetailsId > 0 && instructionFinishDto.getActualYieldLossRatio() != null) {
			partDetailsRepository.updateActualYLR(partDetailsId, instructionFinishDto.getActualYieldLossRatio());
		}
        if (coil != null) {
            updateCoilStatus(coil.getInwardEntryId());
        }
        // collect inside the transaction (a lazy Stream would be read after it has closed)
        return new ResponseEntity<Object>(updatedInstructionList.stream().map(i -> Instruction.valueOf(i)).collect(Collectors.toList()), HttpStatus.OK);
    }

    /**
     * Change to the coil's scrap weight caused by this packet update.
     * WIPtoFG : new finish            -> + (planned - newActual)
     * FGtoFG  : edit of a finish      -> + (oldActual - newActual)   (only the difference, not the whole scrap again)
     * FGtoWIP : cancel of a finish    -> - (planned - oldActual)     (reverses the scrap the finish added)
     */
    private float scrapChange(String taskType, Instruction instruction, InstructionRequestDto ins) {
        Float planned = instruction.getPlannedWeight() != null ? instruction.getPlannedWeight() : ins.getPlannedWeight();
        Float oldActual = instruction.getActualWeight();
        Float newActual = ins.getActualWeight();
        if (planned == null || newActual == null) {
            return 0f;
        }
        if ("WIPtoFG".equalsIgnoreCase(taskType)) {
            return planned - newActual;
        }
        if ("FGtoWIP".equalsIgnoreCase(taskType)) {
            return oldActual != null ? -(planned - oldActual) : 0f;
        }
        // FGtoFG (edit finish)
        return oldActual != null ? oldActual - newActual : planned - newActual;
    }

    @Override
    public List<Instruction> findAllByInstructionIdInAndStatus(List<Integer> instructionIds, Integer statusId) {
        return instructionRepository.findAllByInstructionIdInAndStatus(instructionIds, statusId);
    }

    @Override
    public Float sumOfPlannedWeightOfInstructionsHavingGroupId(Integer groupId) {
        return instructionRepository.sumOfPlannedWeightOfInstructionsHavingGroupId(groupId);
    }

    @Override
    public Float sumOfPlannedWeightOfInstructionHavingParentInstructionId(Integer parentInstructionId) {
        return instructionRepository.sumOfPlannedWeightOfInstructionHavingParentInstructionId(parentInstructionId);
    }

    @Override
    public Float sumOfPlannedLengthOfInstructionHavingParentInstructionId(Integer parentInstructionId) {
        return instructionRepository.sumOfPlannedLengthOfInstructionHavingParentInstructionId(parentInstructionId);
    }

    @Override
    public TotalLengthAndWeight sumOfPlannedLengthAndWeightOfInstructionsHavingParentInstructionId(Integer parentInstructionId) {
        return instructionRepository.sumOfPlannedLengthAndWeightOfInstructionsHavingParentInstructionId(parentInstructionId);
    }

    @Override
    public TotalLengthAndWeight sumOfPlannedLengthAndWeightOfInstructionsHavingGroupId(List<Integer> groupIds) {
        return instructionRepository.sumOfPlannedLengthAndWeightOfInstructionsHavingGroupId(groupIds);
    }

    @Override
    public List<Instruction> getAllByInstructionIdIn(List<Integer> instructionIds) {
        return instructionRepository.getAllByInstructionIdIn(instructionIds);
    }


    @Override
    public List<Instruction> findSlitAndCutInstructionByInwardId(Integer inwardId) {
        return instructionRepository.findSlitAndCutInstructionByInwardId(inwardId);
    }
    
    @Override
	public List<Instruction> findSlitAndCutInstructionByInwardId1(Integer inwardId) {

		List<Instruction> instructions = instructionRepository.findSlitAndCutInstructionByInwardId1(inwardId);

		for (Instruction ins : instructions) {
			List<Instruction> childInstructions = instructionRepository.findSlitAndCutInstructionByGroupId(ins.getInstructionId());

			if (childInstructions == null || childInstructions.size() == 0) {
				deleteById(ins.getInstructionId());
			}

		}

		return instructionRepository.findSlitAndCutInstructionByInwardId1(inwardId);
	}

    @Override
    public Instruction save(Instruction instruction) {
        Instruction savedInstruction = new Instruction();
        if (instruction.getInwardId() != null) {
            InwardEntry inwardEntry = instruction.getInwardId();
            if (instruction.getPlannedWeight() != null && inwardEntry.getFpresent() != null)
                inwardEntry.setFpresent((inwardEntry.getFpresent() - instruction.getPlannedWeight()));
            inwardEntryRepository.save(inwardEntry);
        }

        savedInstruction = instructionRepository.save(instruction);

        return savedInstruction;
    }

    @Override
    public List<InstructionResponseDto>  saveFullHandlingDispatch(List<Integer> inwardList, int userId) throws MockException {
        LOGGER.info("inside saveUnprocessedForDelivery method");

        List<InstructionResponseDto> totalList=new ArrayList<>(); 
        		
        for (Integer inwardId : inwardList) {
        
        Date date = new Date();
        Instruction unprocessedInstruction = new Instruction();
        InwardEntry inward = inwardService.getByInwardEntryId(inwardId);
        LOGGER.info("inward with id " + inwardId + " has fPresent " + inward.getFpresent());
        Integer handlingProcessId = 8, readyToDeliverStatusId = 4;
        Process handlingProcess = processService.getById(handlingProcessId);
        Status readyToDeliverStatus = statusService.getStatusById(readyToDeliverStatusId);
        
        List<Instruction> instructions = instructionRepository.findByStatus(inwardId, inProgressStatusId);
        
        if(instructions!=null && instructions.size()>0){
			List<String> errors = new ArrayList<>();
			errors.add("we can't do FULL HANDLING since some of the children instructions were in WIP status");
			throw new MockException("MSG-0007", errors);
        }
        unprocessedInstruction.setPlannedLength(inward.getAvailableLength());
        unprocessedInstruction.setPlannedWidth(inward.getfWidth());
        unprocessedInstruction.setPlannedWeight(inward.getFpresent());
        unprocessedInstruction.setActualLength(inward.getAvailableLength());
        unprocessedInstruction.setActualWidth(inward.getfWidth());
        unprocessedInstruction.setActualWeight(inward.getFpresent());
        unprocessedInstruction.setProcess(handlingProcess);
        unprocessedInstruction.setStatus(readyToDeliverStatus);
        unprocessedInstruction.setInstructionDate(date);
        unprocessedInstruction.setCreatedBy(userId);
        unprocessedInstruction.setUpdatedBy(userId);
        unprocessedInstruction.setCreatedOn(date);
        unprocessedInstruction.setUpdatedOn(date);
        unprocessedInstruction.setFinishedDate(date);
        unprocessedInstruction.setIsDeleted(false);
        unprocessedInstruction.setIsSlitAndCut(false);

        inward.setFpresent(0f);
        inward.setStatus(readyToDeliverStatus);
        inward.addInstruction(unprocessedInstruction);
        inward = inwardService.saveEntry(inward);
        Optional<InstructionResponseDto> savedInstruction = inward.getInstructions().stream().filter(ins -> ins.getProcess().getProcessId() == 8)
                .map(ins -> Instruction.valueOf(ins)).findFirst();
        totalList.add(savedInstruction.get());
        }
        return totalList;
    }

    @Override
    public InstructionResponseDto saveUnprocessedForDelivery(Integer inwardId, int userId) {
        LOGGER.info("inside saveUnprocessedForDelivery method");
        Date date = new Date();
        Instruction unprocessedInstruction = new Instruction();
        InwardEntry inward = inwardService.getByInwardEntryId(inwardId);
        LOGGER.info("inward with id " + inwardId + " has fPresent " + inward.getFpresent());
        Integer handlingProcessId = 7, readyToDeliverStatusId = 3;
        Process handlingProcess = processService.getById(handlingProcessId);
        Status readyToDeliverStatus = statusService.getStatusById(readyToDeliverStatusId);

        float denominator = inward.getfThickness() * (inward.getfWidth() / 1000f) * 7.85f;
        float lengthUnprocessed = inward.getFpresent() / denominator;
        LOGGER.info("calculated length of instruction " + lengthUnprocessed);

        unprocessedInstruction.setPlannedLength(lengthUnprocessed);
        unprocessedInstruction.setPlannedWidth(inward.getfWidth());
        unprocessedInstruction.setPlannedWeight(inward.getFpresent());
        unprocessedInstruction.setActualLength(lengthUnprocessed);
        unprocessedInstruction.setActualWidth(inward.getfWidth());
        unprocessedInstruction.setActualWeight(inward.getFpresent());
        unprocessedInstruction.setProcess(handlingProcess);
        unprocessedInstruction.setStatus(readyToDeliverStatus);
        unprocessedInstruction.setInstructionDate(date);
        unprocessedInstruction.setCreatedBy(userId);
        unprocessedInstruction.setUpdatedBy(userId);
        unprocessedInstruction.setCreatedOn(date);
        unprocessedInstruction.setUpdatedOn(date);
        unprocessedInstruction.setFinishedDate(date);
        unprocessedInstruction.setIsDeleted(false);
        unprocessedInstruction.setIsSlitAndCut(false);

        inward.setFpresent(0f);
        inward.addInstruction(unprocessedInstruction);
        inward = inwardService.saveEntry(inward);
        Optional<InstructionResponseDto> savedInstruction = inward.getInstructions().stream().filter(ins -> ins.getProcess().getProcessId() == 7)
                .map(ins -> Instruction.valueOf(ins)).findFirst();

        return savedInstruction.orElse(null);
    }

    @Override
    public InwardEntryPdfDto findInwardJoinFetchInstructionsAndPartDetails(String partDetailsId,List<Integer> groupIds) {
        List<Object[]> objects = null;
        Integer processId = null;
        Integer cutProcessId = 1;
        if(partDetailsId !=null && groupIds != null) {
            LOGGER.info("partDetailsid: "+partDetailsId+", groupIds not null");
            objects = instructionRepository.findPartDetailsJoinFetchInstructionsByPartDetailsIdOrGroupIds(partDetailsId,groupIds);
        }else if(partDetailsId != null) {
            LOGGER.info("partDetailsId: "+partDetailsId);
            objects = instructionRepository.findPartDetailsJoinFetchInstructions(partDetailsId);
        }else {
            LOGGER.info("total groupIds "+groupIds.size());
            objects = instructionRepository.findPartDetailsJoinFetchInstructionsAndGroupIds(groupIds);
        }
        Integer inwardId = null;
        float totalWeightSlit = 0f;
        float totalWeightCut = 0f;
        String cutPartDetailsId = null;
        Map<PartDetailsPdfResponse, List<InstructionResponsePdfDto>> partDetailsSlitMap = null, partDetailsCutMap = null;
        for (Object[] obj : objects) {
            PartDetails partDetails = (PartDetails) obj[0];
            Instruction instruction = (Instruction) obj[1];
            if (inwardId == null) {
                try {
					inwardId = instruction.getInwardId().getInwardEntryId();
				} catch (Exception e) {
					inwardId = instruction.getParentInstruction().getInwardId().getInwardEntryId();
				}
            }
            Long count = (Long) obj[2];
            PartDetailsPdfResponse partDetailsPdfResponse = partDetailsMapper.toPartDetailsPdfResponse(partDetails);
            InstructionResponsePdfDto instructionResponsePdfDto = instructionMapper.toResponsePdfDto(instruction);
            instructionResponsePdfDto.setCountOfWeight(count);
            cutPartDetailsId = partDetailsPdfResponse.getPartDetailsId();//added for new cuts created from existing slits
            processId = partDetailsId == null ? cutProcessId : instruction.getProcess().getProcessId();
            if(processId == 1 || processId == 3){
                totalWeightCut += instruction.getPlannedWeight()*count;
                if(partDetailsCutMap == null) {
                    partDetailsCutMap = new HashMap<>();
                }
                partDetailsCutMap = addInstructionToPartDetailsMap(partDetailsCutMap,partDetailsPdfResponse,instructionResponsePdfDto);

            }else{//slit process
                totalWeightSlit += instruction.getPlannedWeight()*count;
                if(partDetailsSlitMap == null) {
                    partDetailsSlitMap = new HashMap<>();
                }
                partDetailsSlitMap = addInstructionToPartDetailsMap(partDetailsSlitMap,partDetailsPdfResponse,instructionResponsePdfDto);
            }
        }
        InwardEntry inwardEntry;
        InwardEntryPdfDto inwardEntryPdfDto;

        inwardEntry = inwardService.getByEntryId(inwardId);
        inwardEntryPdfDto = InwardEntry.valueOf(inwardEntry, null);
        inwardEntryPdfDto.setPartDetailsCutMap(partDetailsCutMap);
        inwardEntryPdfDto.setPartDetailsSlitMap(partDetailsSlitMap);
        inwardEntryPdfDto.setTotalWeightCut(partDetailsSlitMap == null ? totalWeightCut : 0f);
        inwardEntryPdfDto.setTotalWeightSlit(totalWeightSlit);
        inwardEntryPdfDto.setPartDetailsId(partDetailsId != null ? partDetailsId : cutPartDetailsId);
        inwardEntryPdfDto.setVProcess(String.valueOf(processId));
        return inwardEntryPdfDto;
    }

    @Override
    public InwardEntryPdfDto findQRCodeInwardJoinFetchInstructionsAndPartDetails(String partDetailsId,List<Integer> groupIds) {
        List<Object[]> objects = null;
        Integer processId = null;
        Integer cutProcessId = 1;
        if(partDetailsId !=null && groupIds != null) {
            LOGGER.info("partDetailsid: "+partDetailsId+", groupIds not null");
            objects = instructionRepository.findPartDetailsJoinFetchInstructionsByPartDetailsIdOrGroupIds(partDetailsId,groupIds);
        }else if(partDetailsId != null) {
            LOGGER.info("partDetailsId: "+partDetailsId);
            objects = instructionRepository.findPartDetailsJoinFetchInstructions(partDetailsId);
        }else {
            LOGGER.info("total groupIds "+groupIds.size());
            objects = instructionRepository.findPartDetailsJoinFetchInstructionsAndGroupIds(groupIds);
        }
        Integer inwardId = null;
        List<InstructionResponsePdfDto> instructions = new ArrayList<>();
        float totalWeightSlit = 0f;
        float totalWeightCut = 0f;
        BigDecimal plannedYieldLossRatio = new BigDecimal("0.00");
        String cutPartDetailsId = null;
        Date processedDate = new Date();
        Map<PartDetailsPdfResponse, List<InstructionResponsePdfDto>> partDetailsSlitMap = null, partDetailsCutMap = null;
        for (Object[] obj : objects) {
            PartDetails partDetails = (PartDetails) obj[0];
            processedDate  = partDetails.getCreatedOn();
            plannedYieldLossRatio = partDetails.getPlannedYieldLossRatio();
            Instruction instruction = (Instruction) obj[1];
            instructions.add(Instruction.valueOfInstructionPdf(instruction, null));
            if (inwardId == null) {
                try {
					inwardId = instruction.getInwardId().getInwardEntryId();
				} catch (Exception e) {
					inwardId = instruction.getParentInstruction().getInwardId().getInwardEntryId();
				}
            }
            Long count = (Long) obj[2];
            PartDetailsPdfResponse partDetailsPdfResponse = partDetailsMapper.toPartDetailsPdfResponse(partDetails);
            InstructionResponsePdfDto instructionResponsePdfDto = instructionMapper.toResponsePdfDto(instruction);
            instructionResponsePdfDto.setCountOfWeight(count);
            cutPartDetailsId = partDetailsPdfResponse.getPartDetailsId();//added for new cuts created from existing slits
            processId = partDetailsId == null ? cutProcessId : instruction.getProcess().getProcessId();
            if(processId == 1 || processId == 3){
                totalWeightCut += instruction.getPlannedWeight()*count;
                if(partDetailsCutMap == null) {
                    partDetailsCutMap = new LinkedHashMap<>();
                }
                partDetailsCutMap = addInstructionToPartDetailsMap(partDetailsCutMap,partDetailsPdfResponse,instructionResponsePdfDto);

            }else{//slit process
                totalWeightSlit += instruction.getPlannedWeight()*count;
                if(partDetailsSlitMap == null) {
                    partDetailsSlitMap = new LinkedHashMap<>();
                }
                partDetailsSlitMap = addInstructionToPartDetailsMap(partDetailsSlitMap,partDetailsPdfResponse,instructionResponsePdfDto);
            }
        }
        
        InwardEntry inwardEntry;
        InwardEntryPdfDto inwardEntryPdfDto;

        inwardEntry = inwardService.getByEntryId(inwardId);
        inwardEntryPdfDto = InwardEntry.valueOf(inwardEntry, null);
        inwardEntryPdfDto.setPartDetailsCutMap(partDetailsCutMap);
        inwardEntryPdfDto.setPartDetailsSlitMap(partDetailsSlitMap);
        inwardEntryPdfDto.setProcessedDate(processedDate);
        inwardEntryPdfDto.setInstructions( instructions);
        inwardEntryPdfDto.setTotalWeightCut(partDetailsSlitMap == null ? totalWeightCut : 0f);
        inwardEntryPdfDto.setTotalWeightSlit(totalWeightSlit);
        inwardEntryPdfDto.setPartDetailsId(partDetailsId != null ? partDetailsId : cutPartDetailsId);
        if(plannedYieldLossRatio!=null) {
            inwardEntryPdfDto.setPlannedYieldLossRatio(""+plannedYieldLossRatio);
        } else {
            inwardEntryPdfDto.setPlannedYieldLossRatio("0.00");
        }
        inwardEntryPdfDto.setVProcess(String.valueOf(processId));
        
        Map<Integer, String> kqpParamsList = getKQPParams(partDetailsId, inwardEntry, partDetailsCutMap, partDetailsSlitMap);
		log.info("kQPParamsList " + kqpParamsList);
        inwardEntryPdfDto.setKqpParamsList(kqpParamsList);
        return inwardEntryPdfDto;
    }

	public Map<Integer, String> getKQPParams(String partDetailsId, InwardEntry inwardEntry,
			Map<PartDetailsPdfResponse, List<InstructionResponsePdfDto>> partDetailsCutMap,
			Map<PartDetailsPdfResponse, List<InstructionResponsePdfDto>> partDetailsSlitMap)
	{
		Map<Integer, String> kqpParamsList =new HashMap<>();
		List<InstructionResponsePdfDto> instructions = new ArrayList<>();

		if (partDetailsSlitMap != null && partDetailsSlitMap.size() > 0) {
			for (Map.Entry<PartDetailsPdfResponse, List<InstructionResponsePdfDto>> entry : partDetailsSlitMap.entrySet()) {
				instructions.addAll(entry.getValue());
			}
		}
		if (partDetailsCutMap != null && partDetailsCutMap.size() > 0) {
			for (Map.Entry<PartDetailsPdfResponse, List<InstructionResponsePdfDto>> entry : partDetailsCutMap.entrySet()) {
				instructions.addAll(entry.getValue());
			}
		}
		
		Map<Integer, String> kk =new HashMap<>();
    	try {
			List<KQPPartyMappingResponse> kqpIdList = qualityService.getAllKQPMappings();
			for (KQPPartyMappingResponse entity : kqpIdList) {
				//System.out.println("getKqpId ================================= " + entity.getKqpId());
				//System.out.println("inwardEntry.getMaterialGrade().getGradeId() = " + inwardEntry.getMaterialGrade().getGradeId());
				for (InstructionResponsePdfDto instruction : instructions) {
					boolean widthFlag=false;
					boolean lengthFlag=false;
					boolean endusertagFlag=false;
					boolean partyFlag=false;
					boolean matgradeFlag=false;
					boolean thicknessFlag=false;
					
					if("Y".equals(entity.getAnyPartyFlag())) {
						partyFlag=true;
					} else {
						List<Integer> partyIdList =new ArrayList<>();
						String[] partyIdListStr = {};
						if(entity.getPartyIdList()!=null && entity.getPartyIdList().length() > 0 ) {
							partyIdListStr =  entity.getPartyIdList().replace("[","").replace("]","").split(",");
						}
						for(String kkk : partyIdListStr) {
							if(kkk!=null && kkk.trim().length()>0 ) {
								partyIdList.add(Integer.parseInt(kkk.trim()));
							}
						}
						if (partyIdList.contains(inwardEntry.getParty().getnPartyId())) {
							partyFlag = true;
						}
					}
					if("Y".equals(entity.getAnyMatGradeFlag() )) {
						matgradeFlag=true;
					} else {
						List<Integer> materialGradeList =new ArrayList<>();
						String[] materialGradeListq = {};
						if(entity.getMatGradeIdList()!=null && entity.getMatGradeIdList().length() > 0 ) {
							materialGradeListq =  entity.getMatGradeIdList().replace("[","").replace("]","").split(",");
						}
						for(String materialGradeId : materialGradeListq) {
							if(materialGradeId!=null && (!"null".equals(materialGradeId)) && materialGradeId.trim().length()>0) {
								materialGradeList.add(Integer.parseInt(materialGradeId.trim()));
							}
						}
						if (materialGradeList.contains(inwardEntry.getMaterialGrade().getGradeId())) {
							matgradeFlag = true;
						}
					}
					if("Y".equals(entity.getAnyThicknessFlag() )) {
						thicknessFlag=true;
					} else {
						List<Float> thicknessList =new ArrayList<>();
						String[] thicknessListStr = {};
						if(entity.getThicknessList()!=null && entity.getThicknessList().length() > 0 ) {
							thicknessListStr =  entity.getThicknessList().replace("[","").replace("]","").split(",");
						}
						for(String kkk : thicknessListStr) {
							if(kkk!=null && kkk.trim().length()>0 ) {
								thicknessList.add(new Float(kkk.trim()));
							}
						}
						if( thicknessList.contains(inwardEntry.getfThickness())) {
							thicknessFlag=true;
						}
					}

					// packet level checking
					if ("Y".equals(entity.getAnyLengthFlag())) {
						lengthFlag = true;
					} else {
						List<Float> lengthList =new ArrayList<>();
						if( entity.getLengthList()!=null &&  entity.getLengthList().length()>0) {
							String[] lengthListStr =  entity.getLengthList().replace("[","").replace("]","").split(",");
							for(String kkk : lengthListStr) {
								if(kkk!=null && kkk.trim().length()>0 ) {
									lengthList.add(new Float(kkk.trim()));
								}
							}
							if (lengthList.contains(instruction.getPlannedLength())) {
								lengthFlag = true;
							}
						}
					}
					if ("Y".equals(entity.getAnyWidthFlag())) {
						widthFlag = true;
					} else {
						List<Float> widthList =new ArrayList<>();
						String[] widthListStr = {};
						if(entity.getWidthList()!=null && entity.getWidthList().length() > 0 ) {
							widthListStr =  entity.getWidthList().replace("[","").replace("]","").split(",");
						}
						
						for(String kkk : widthListStr) {
							if(kkk!=null && kkk.trim().length()>0 ) {
								widthList.add(new Float(kkk.trim()));
							}
						}
						if (widthList.contains(instruction.getPlannedWidth())) {
							widthFlag = true;
						}
					}
					if ("Y".equals(entity.getAnyEndusertagFlag())) {
						endusertagFlag = true;
					} else {
						List<Integer> endUserTagIdList =new ArrayList<>();
						String[] endUserTagIdListStr = {};
						if(entity.getEndUserTagIdList()!=null && entity.getEndUserTagIdList().length()>0) {
							endUserTagIdListStr = entity.getEndUserTagIdList().replace("[","").replace("]","").split(",");
						}
						for(String enduerstagId : endUserTagIdListStr) {
							if(enduerstagId!=null && (!"null".equals(enduerstagId) ) && enduerstagId.trim().length()>0 ) {
								endUserTagIdList.add(Integer.parseInt(enduerstagId.trim()));
							}
						}
						if (instruction.getEndUserTagsEntity() != null
								&& instruction.getEndUserTagsEntity().getTagId() != null
								&& endUserTagIdList.contains(instruction.getEndUserTagsEntity().getTagId())) {
							endusertagFlag = true;
						}
					}
					/*System.out.println("partyFlag " + partyFlag);
					System.out.println("matgradeFlag " + matgradeFlag);
					System.out.println("thicknessFlag " + thicknessFlag);
					System.out.println("widthFlag " + widthFlag);
					System.out.println("lengthFlag " + lengthFlag);
					System.out.println("endusertagFlag " + endusertagFlag);*/
					
					if (partyFlag && matgradeFlag && thicknessFlag && widthFlag && lengthFlag && endusertagFlag) {
						kk.put (entity.getKqpId(), entity.getKqpDesc() );
					}
				}
			}
			
			int cnt=0;
			for (Map.Entry<Integer, String> entry : kk.entrySet()) {
				cnt++;
				kqpParamsList.put(cnt, entry.getValue());
			}
		} catch (Exception e) {
			e.printStackTrace();
		}
		return kqpParamsList;
    }

    @Override
    public ResponseEntity<Object> deleteCut(CutInstructionDeleteRequest cutInstructionDeleteRequest) {
        LOGGER.info("inside delete cut method for instruction id "+ cutInstructionDeleteRequest.getInstructionId());
        Instruction instruction = this.findInstructionById(cutInstructionDeleteRequest.getInstructionId());
        if(instruction.getIsDeleted()){
            LOGGER.error("instruction with id "+instruction.getInstructionId()+" already deleted");
            return new ResponseEntity<>("instruction with id "+instruction.getInstructionId()+" is already deleted",HttpStatus.BAD_REQUEST);
        }
        if(!instruction.getStatus().getStatusName().equals("IN PROGRESS")){
            LOGGER.error("instruction is not in in progress status");
            throw new RuntimeException("Instruction cannot be deleted as it is not in progress status");
        }
        if(instruction.getParentGroupId() != null){
            LOGGER.info("instruction has parent group id "+ instruction.getParentGroupId());
            List<Instruction> slitAndCutInstructions = this.findAllByGroupIdOrParentGroupId(instruction.getParentGroupId(),instruction.getParentGroupId());
            LOGGER.info("no of slit-and-cut instructions "+slitAndCutInstructions.size());
            for(Instruction ins:slitAndCutInstructions){
                if(ins.getGroupId() != null){
                    ins.setGroupId(null);
                }else{
                    ins.setIsDeleted(true);
                }
            }
            LOGGER.info("updating slit-and-cut instructions after removing group id");
            instructionRepository.saveAll(slitAndCutInstructions);
        }else if(instruction.getParentInstruction() != null){
            Instruction parentInstruction = instruction.getParentInstruction();
            LOGGER.info("instruction has parent instruction id "+parentInstruction.getInstructionId());
            Set<Instruction> childrenInstructions = parentInstruction.getChildInstructions();
            LOGGER.info("total children instructions are "+childrenInstructions.size());
            for(Instruction ins:childrenInstructions){
                parentInstruction.removeChildInstruction(ins);
                ins.setIsDeleted(true);
            }
            instructionRepository.saveAll(childrenInstructions);
        }else {
            InwardEntry inwardEntry = instruction.getInwardId();
            LOGGER.info("instruction created from inward "+inwardEntry.getInwardEntryId());
            Float availableLength = inwardEntry.getAvailableLength();
            Float fPresent = inwardEntry.getFpresent();
            LOGGER.info("inward available length,fPresent " + availableLength + ", " + fPresent);
            LOGGER.info("instruction length,noOfCuts,weight: "+instruction.getPlannedLength()+", "+instruction.getPlannedNoOfPieces()+", "+instruction.getPlannedWeight());
            availableLength += (instruction.getPlannedLength()*instruction.getPlannedNoOfPieces());
            fPresent += instruction.getPlannedWeight();
            LOGGER.info("setting inward available length,fPresent after delete to " + availableLength + ", " + fPresent);
            inwardEntry.setAvailableLength(availableLength);
            inwardEntry.setFpresent(fPresent);
            instruction.setIsDeleted(true);
            LOGGER.info("updating inward "+inwardEntry.getInwardEntryId());
            inwardService.saveEntry(inwardEntry);
        }
        
        InwardEntry inwardEntity1  = inwardService.getByInwardEntryId(instruction.getInwardId().getInwardEntryId());
        boolean deletedStatus = inwardEntity1.getInstructions().stream().anyMatch(cin -> cin.getIsDeleted()== false);

		if (!deletedStatus) {
			inwardEntryRepository.updateInwardStatus(instruction.getInwardId().getInwardEntryId(), 1);
		}
        
        return new ResponseEntity<>("Delete Success ..!",HttpStatus.OK);
    }

    @Override
    public ResponseEntity<Object> deleteSlit(SlitInstructionDeleteRequest slitInstructionDeleteRequest) {
        LOGGER.info("inside delete slit method for part id "+ slitInstructionDeleteRequest.getPartId());
        Integer slitProcessId = 2;
        List<Instruction> instructions = instructionRepository.findInstructionsByPartIdAndProcessId(slitInstructionDeleteRequest.getPartId(),slitProcessId);
        LOGGER.info("no of slit instructions to be deleted "+instructions.size());
        PartDetails partDetails = instructions.get(0).getPartDetails();
        LOGGER.info("part id "+partDetails.getId()+" length,weight "+partDetails.getLength()+", "+partDetails.getTargetWeight());
        InwardEntry inwardEntry = null;
        Integer groupId = null;
        for(Instruction instruction: instructions){
            if(!instruction.getStatus().getStatusName().equals("IN PROGRESS")){
                LOGGER.error("instruction is not in in progress status");
                throw new RuntimeException("Instruction cannot be deleted as it is not in progress status");
            }
            if(groupId == null) {
                groupId = instruction.getGroupId();
            }
            if(instruction.getIsDeleted()){
                LOGGER.error("instruction with id "+instruction.getInstructionId()+" already deleted");
                return new ResponseEntity<>("instruction with id "+instruction.getInstructionId()+" is already deleted",HttpStatus.BAD_REQUEST);
            }
            instruction.setIsDeleted(true);
            if(inwardEntry == null) {
                inwardEntry = instruction.getInwardId();
            }
        }
        if(groupId != null){
            LOGGER.info("slit Instructions have group id "+groupId);
            List<Instruction> cutInstructions = this.findAllByParentGroupId(groupId);
            LOGGER.info("no of cut cutInstructions "+cutInstructions.size());
            for(Instruction ins:cutInstructions){
                if(!ins.getIsDeleted()){
                    LOGGER.error("cut instruction with id "+ins.getInstructionId()+" is not deleted");
                    return new ResponseEntity<>("part cannot be deleted as it has "+cutInstructions.size()+" parent group instructions(cut)",HttpStatus.BAD_REQUEST);
                }
            }
        }
        Float availableLength = inwardEntry.getAvailableLength();
        Float fPresent = inwardEntry.getFpresent();
        LOGGER.info("inward available length,fPresent "+availableLength+", "+fPresent);
        availableLength += partDetails.getLength();
        // give back what planning took (the packets' planned weight); target weight comes from the screen and can be empty
        for (Instruction instruction : instructions) {
            if (instruction.getPlannedWeight() != null) {
                fPresent += instruction.getPlannedWeight();
            }
        }
        LOGGER.info("setting inward available length,fPresent after delete to "+availableLength+", "+fPresent);
        inwardEntry.setAvailableLength(availableLength);
        inwardEntry.setFpresent(fPresent);
        partDetails.setIsDeleted(true);
        LOGGER.info("updating part "+partDetails.getId());
        partDetailsService.save(partDetails);
        LOGGER.info("updating inward "+inwardEntry.getInwardEntryId());
        inwardService.saveEntry(inwardEntry);

        InwardEntry inwardEntity1  = inwardService.getByInwardEntryId(inwardEntry.getInwardEntryId());
        boolean deletedStatus = inwardEntity1.getInstructions().stream().anyMatch(cin -> cin.getIsDeleted()== false);
		if (!deletedStatus) {
			inwardEntry.setStatus(this.statusService.getStatusById(1));
		}
        return new ResponseEntity<>("Delete Success ..!",HttpStatus.OK);
    }

    @Override
    public List<Instruction> findAllByGroupIdOrParentGroupId(Integer groupId,Integer parentGroupId) {
        return instructionRepository.findAllByGroupIdOrParentGroupId(groupId,parentGroupId);
    }

    @Override
    public Instruction findFirstByGroupIdAndIsDeletedFalse(Integer groupId) {
        Optional<Instruction> instructionOptional = instructionRepository.findFirstByGroupIdAndIsDeletedFalse(groupId);
        if(!instructionOptional.isPresent()){
            throw new RuntimeException("instruction with group id "+groupId+" is either deleted or not found");
        }
        return instructionOptional.get();
    }

    @Override
    public HashMap<Integer,Double> findSumOfPlannedWeightAndActualWeightForUnprocessed() {
        List<Object[]> unprocessedWeights = instructionRepository.findSumOfPlannedWeightAndActualWeightForUnprocessed();
        HashMap<Integer,Double> inwardUnprocessedWeights = new HashMap<>();
        for(Object[] obj:unprocessedWeights){
            inwardUnprocessedWeights.put((Integer)obj[0],(double)obj[1]);
        }
        return inwardUnprocessedWeights;
    }

    private Map<PartDetailsPdfResponse, List<InstructionResponsePdfDto>> addInstructionToPartDetailsMap(Map<PartDetailsPdfResponse, List<InstructionResponsePdfDto>> partDetailsMap, PartDetailsPdfResponse partDetailsPdfResponse, InstructionResponsePdfDto instructionResponsePdfDto) {
        if (partDetailsMap.isEmpty() || !partDetailsMap.containsKey(partDetailsPdfResponse)) {
            List<InstructionResponsePdfDto> list = new ArrayList<>();
            list.add(instructionResponsePdfDto);
            partDetailsMap.put(partDetailsPdfResponse, list);
        } else {
            List<InstructionResponsePdfDto> list = partDetailsMap.get(partDetailsPdfResponse);
            list.add(instructionResponsePdfDto);
            partDetailsMap.put(partDetailsPdfResponse, list);
        }
        return partDetailsMap;
    }

    @Override
    @Transactional
    public ResponseEntity<Object> addInstruction(List<InstructionSaveRequestDto> instructionSaveRequestDtos, int userId) {
        // Validate the whole request before anything is read for update or written
        String invalid = validateSaveRequest(instructionSaveRequestDtos);
        if (invalid != null) {
            LOGGER.error("invalid save request: " + invalid);
            return failure("INVALID_REQUEST", invalid);
        }
        LOGGER.info("no of requests " + instructionSaveRequestDtos.size());
        Map<PartDetails, List<InstructionRequestDto>> instructionPlanAndListMap = new HashMap<>();
        LOGGER.info("inside save instruction method");
        PartDetailsRequest PartDetailsRequest;
        PartDetails slitPartDetails = null;
        InstructionRequestDto instructionRequestDto = instructionSaveRequestDtos.get(0).getInstructionRequestDTOs().get(0);
        Integer inwardId = instructionRequestDto.getInwardId();
        Integer processId = instructionRequestDto.getProcessId();

        // Lock the coil row for the rest of the transaction: concurrent saves on the same coil
        // wait here instead of both subtracting from the same fpresent / available length.
        if (inwardId != null && !inwardEntryRepository.findByIdForUpdate(inwardId).isPresent()) {
            return failure("INVALID_REQUEST", "inward " + inwardId + " not found");
        }
        LOGGER.info("saving instructions for process id " + processId);
        Integer parentInstructionId = instructionRequestDto.getParentInstructionId();
        Integer groupId = instructionRequestDto.getGroupId();
        List<Integer> groupIds = null;
        boolean fromInward = false, fromParentInstruction = false, fromGroup = false;

        InwardEntry inwardEntry;
        Instruction parentInstruction = null;
        String partDetailsId;
        double incomingWeight = 0d, availableWeight = 0d, existingWeight = 0d, remainingWeight = 0d;
        double incomingLength = 0d, availableLength = 0d, existingLength = 0d, remainingLength = 0d;

        // Positive tolerance check (runs before any DB update, so no rollback needed here).
        // No try/catch: if the check fails the save must not go ahead without it.
        BigDecimal pt = calculatePTinAdd(instructionSaveRequestDtos);
        if (pt.compareTo(BigDecimal.ZERO) > 0) {
            log.info("Positive tolerance available: {} KG", pt);
            return failure("PACKETS_WEIGHT_EXCEEDS_COIL", "Total processing weight should not be greater than coil weight");
        }

        // ---- DB updates start here: every error return below must roll back ----
        for (InstructionSaveRequestDto instructionSaveRequestDTO : instructionSaveRequestDtos) {
            if (instructionSaveRequestDTO.getParentInstructionIds() != null
                    && instructionSaveRequestDTO.getParentInstructionIds().getInstructionIds() != null
                    && !instructionSaveRequestDTO.getParentInstructionIds().getInstructionIds().isEmpty()) {
                instructionRepository.updateInstructionGroupId(
                        instructionSaveRequestDTO.getParentInstructionIds().getGroupId(),
                        instructionSaveRequestDTO.getParentInstructionIds().getInstructionIds());
            }
        }

        if (inwardId != null && groupId != null) {
            LOGGER.info("adding instructions from inward " + inwardId + ", group id " + groupId);
            inwardEntry = inwardService.getByInwardEntryId(inwardId);
            groupIds = instructionSaveRequestDtos.stream()
                    .flatMap(dto -> dto.getInstructionRequestDTOs().stream())
                    .map(InstructionRequestDto::getGroupId)
                    .distinct()
                    .collect(Collectors.toList());
            LOGGER.info("no of groups are " + groupIds.size());
            TotalLengthAndWeight totalLengthAndWeight = sumOfPlannedLengthAndWeightOfInstructionsHavingGroupId(groupIds);
            availableWeight = totalLengthAndWeight != null ? nz(totalLengthAndWeight.getTotalWeight()) : 0d;
            availableLength = inwardEntry.getfLength();
            Instruction groupInstruction = this.findFirstByGroupIdAndIsDeletedFalse(groupIds.get(0));
            slitPartDetails = groupInstruction.getPartDetails();
            if (slitPartDetails == null) {
                return rollbackAndRespond(failureBody("INVALID_REQUEST",
                        "slit packets of group " + groupIds.get(0) + " have no part details"), HttpStatus.BAD_REQUEST);
            }
            partDetailsId = slitPartDetails.getPartDetailsId();
            LOGGER.info("available length,weight for instructions with group id "
                    + groupIds.stream().map(g -> g + ", ").collect(Collectors.joining())
                    + " is " + availableLength + ", " + availableWeight);
            fromGroup = true;
        } else if (inwardId != null && parentInstructionId != null) {
            LOGGER.info("adding instructions from parent instruction id " + parentInstructionId);
            parentInstruction = this.findInstructionById(parentInstructionId);
            inwardEntry = parentInstruction.getInwardId();
            // length already planned under this parent (was the coil's remaining length, which has
            // nothing to do with the parent packet and refused valid splits)
            existingLength = nz(this.sumOfPlannedLengthOfInstructionHavingParentInstructionId(parentInstructionId));
            existingWeight = nz(this.sumOfPlannedWeightOfInstructionHavingParentInstructionId(parentInstructionId));
            LOGGER.info("existing length,weight is " + existingLength + ", " + existingWeight);
            availableWeight = nz(parentInstruction.getPlannedWeight());
            availableLength = nz(parentInstruction.getPlannedLength());
            LOGGER.info("available length,weight is " + availableLength + ", " + availableWeight);
            partDetailsId = "DOC_" + System.nanoTime(); // added by Kanakadri for parent child instruction
            fromParentInstruction = true;
        } else if (inwardId != null) {
            LOGGER.info("adding instructions from inward id " + inwardId);
            inwardEntry = inwardService.getByInwardEntryId(inwardId);
            availableWeight = nz(inwardEntry.getFpresent());
            availableLength = nz(inwardEntry.getAvailableLength());
            LOGGER.info("available length,weight of inward " + inwardEntry.getInwardEntryId() + " is " + availableLength + ", " + availableWeight);
            partDetailsId = "DOC_" + System.nanoTime();
            fromInward = true;
        } else {
            return rollbackAndRespond(failureBody("INVALID_REQUEST", "Invalid request"), HttpStatus.BAD_REQUEST);
        }

        List<Integer> packetClassificationIds = new ArrayList<>();
        List<Integer> endUserTagIds = new ArrayList<>();
        for (InstructionSaveRequestDto instructionSaveRequestDto : instructionSaveRequestDtos) {
            List<InstructionRequestDto> dtos = instructionSaveRequestDto.getInstructionRequestDTOs();
            incomingWeight += dtos.stream()
                    .mapToDouble(dto -> plannedOrActualWeight(dto))
                    .sum();
            PartDetailsRequest = instructionSaveRequestDto.getPartDetailsRequest();
            PartDetails partDetails;
            if (processId == 1 || processId == 3) { // for cut
                incomingLength += dtos.stream()
                        .mapToDouble(dto -> (double) dto.getPlannedLength() * dto.getPlannedNoOfPieces())
                        .sum();
                partDetails = partDetailsMapper.toEntityForCut(PartDetailsRequest);
            } else {
                incomingLength += PartDetailsRequest.getLength();
                partDetails = partDetailsMapper.toEntityForSlit(PartDetailsRequest);
            }
            partDetails.setPartDetailsId(partDetailsId);
            instructionPlanAndListMap.put(partDetails, dtos);

            dtos.forEach(in -> packetClassificationIds.add(in.getPacketClassificationId()));
            dtos.forEach(in -> endUserTagIds.add(in.getEndUserTagId()));
        }

        Float scrapWeight = 0.0f;
        if (inwardEntry.getScrapWeight() != null) {
            scrapWeight = inwardEntry.getScrapWeight();
        }
        String isScrapWeightUsed = "N";
        for (InstructionSaveRequestDto instructionSaveRequestDto : instructionSaveRequestDtos) {
            for (InstructionRequestDto instructionRequestChildDto : instructionSaveRequestDto.getInstructionRequestDTOs()) {
                if (instructionRequestChildDto.getIsScrapWeightUsed() != null && instructionRequestChildDto.getIsScrapWeightUsed()) {
                    Float plannedWeight = 0.0f;
                    if (instructionRequestChildDto.getPlannedWeight() != null && instructionRequestChildDto.getPlannedWeight() > 0) {
                        plannedWeight = instructionRequestChildDto.getPlannedWeight();
                    } else if (instructionRequestChildDto.getActualWeight() != null && instructionRequestChildDto.getActualWeight() > 0) {
                        plannedWeight = instructionRequestChildDto.getActualWeight();
                    }
                    scrapWeight = scrapWeight - plannedWeight;
                    availableWeight = availableWeight + plannedWeight;
                    isScrapWeightUsed = "Y";
                }
            }
        }
        // cannot use more scrap than the coil has (it would add weight that does not exist)
       /*if ("Y".equals(isScrapWeightUsed) && scrapWeight < -0.001f) {
            LOGGER.error("scrap weight used exceeds coil scrap weight by " + (-scrapWeight));
            Map<String, Object> body = failureBody("SCRAP_WEIGHT_EXCEEDED", "Scrap weight used is more than the scrap weight available on the coil");
            body.put("scrapAvailable", inwardEntry.getScrapWeight() != null ? inwardEntry.getScrapWeight() : 0f);
            body.put("scrapShort", -scrapWeight);
            return rollbackAndRespond(body, HttpStatus.BAD_REQUEST);
        }*/

        LOGGER.info("incomingLength -- " + incomingLength + ", incomingWeight ==  " + incomingWeight + ", existingWeight ==  " + existingWeight);
        if (fromGroup) {
            // Cut total must match slit total within 1 kg: compare exact values, no floor
            remainingWeight = availableWeight - existingWeight - incomingWeight;
        } else {
            remainingWeight = availableWeight - existingWeight - Math.floor(incomingWeight);
        }
        remainingLength = availableLength - existingLength - incomingLength;
        LOGGER.info("remainingLength ==== " + remainingLength + ", remainingWeight === " + remainingWeight);

        if (fromGroup && Math.abs(remainingWeight) >= 1d) {
            LOGGER.error("cut weight " + incomingWeight + " does not match slit weight " + availableWeight);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "failure");
            body.put("code", "CUT_WEIGHT_MISMATCH_SLIT");
            body.put("message", "Cut instructions total weight must be equal to slit instructions total weight");
            body.put("groupIds", groupIds);
            body.put("slitWeight", BigDecimal.valueOf(availableWeight).setScale(2, RoundingMode.HALF_UP));
            body.put("cutWeight", BigDecimal.valueOf(incomingWeight).setScale(2, RoundingMode.HALF_UP));
            body.put("difference", BigDecimal.valueOf(remainingWeight).setScale(2, RoundingMode.HALF_UP));
            return rollbackAndRespond(body, HttpStatus.BAD_REQUEST);
        } else if (!fromGroup && remainingWeight < 0d) {
            LOGGER.error("remaining weight exceeds available weight");
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "failure");
            body.put("code", "CUT_WEIGHT_MISMATCH_SLIT");
            body.put("message", "no available weight left for processing");
            body.put("groupIds", groupIds);
            body.put("slitWeight", BigDecimal.valueOf(availableWeight).setScale(2, RoundingMode.HALF_UP));
            body.put("cutWeight", BigDecimal.valueOf(incomingWeight).setScale(2, RoundingMode.HALF_UP));
            body.put("difference", BigDecimal.valueOf(remainingWeight).setScale(2, RoundingMode.HALF_UP));
            return rollbackAndRespond(body, HttpStatus.BAD_REQUEST);
        }
        if (!fromGroup && remainingLength < 0d) {
            LOGGER.error("remaining length exceeds available length " + remainingLength);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", "failure");
            body.put("code", "CUT_WEIGHT_MISMATCH_SLIT");
            body.put("message", "inward " + inwardId + " has no available length for processing.");
            body.put("groupIds", groupIds);
            body.put("slitWeight", BigDecimal.valueOf(availableWeight).setScale(2, RoundingMode.HALF_UP));
            body.put("cutWeight", BigDecimal.valueOf(incomingWeight).setScale(2, RoundingMode.HALF_UP));
            body.put("difference", BigDecimal.valueOf(remainingWeight).setScale(2, RoundingMode.HALF_UP));
            return rollbackAndRespond(body, HttpStatus.BAD_REQUEST);
        }

        if (fromInward) {
            LOGGER.info("setting fPresent for inward " + inwardId + " to " + remainingWeight);
            inwardEntry.setFpresent((float) remainingWeight);
            LOGGER.info("setting available length for inward " + inwardId + " to " + remainingLength);
            inwardEntry.setAvailableLength((float) remainingLength);
        }

        Process process = processService.getById(processId);
        Status inProgressStatus = statusService.getStatusById(inProgressStatusId);
        inwardEntry.setStatus(inProgressStatus);

        Map<Integer, PacketClassification> savedPacketClassifications = packetClassificationService
                .findAllByPacketClassificationIdIn(packetClassificationIds)
                .stream().collect(Collectors.toMap(PacketClassification::getClassificationId, pc -> pc));

        Map<Integer, EndUserTagsEntity> savedEndUserTagsEntities = endUserTagsService
                .findAllByTagIdIn(endUserTagIds)
                .stream().collect(Collectors.toMap(EndUserTagsEntity::getTagId, pc -> pc));

        for (Map.Entry<PartDetails, List<InstructionRequestDto>> entry : instructionPlanAndListMap.entrySet()) {
            PartDetails pd = entry.getKey();
            for (InstructionRequestDto requestDto : entry.getValue()) {
                Instruction instruction = instructionMapper.toEntity(requestDto);
                if (requestDto.getPacketClassificationId() != null && requestDto.getPacketClassificationId() > 0) {
                    instruction.setPacketClassification(savedPacketClassifications.get(requestDto.getPacketClassificationId()));
                } else {
                    instruction.setPacketClassification(null);
                }
                instruction.setEndUserTagsEntity(savedEndUserTagsEntities.get(requestDto.getEndUserTagId()));
                instruction.setProcess(process);
                instruction.setStatus(inProgressStatus);
                instruction.setCreatedBy(userId);
                instruction.setUpdatedBy(userId);
                if (fromParentInstruction) {
                    parentInstruction.addChildInstruction(instruction);
                } else if (fromInward) {
                    inwardEntry.addInstruction(instruction);
                } else {
                    inwardEntry.addInstruction(instruction);
                    instruction.setParentGroupId(requestDto.getGroupId());
                }
                if (pd != null) {
                    pd.addInstruction(instruction);
                }
            }
        }

        LOGGER.info("saving " + instructionPlanAndListMap.size() + " part details objects");
        List<PartDetails> partDetailsList = partDetailsService.saveAll(instructionPlanAndListMap.keySet());
        List<PartDetailsResponse> partDetailsResponseList = partDetailsMapper.toResponseDto(partDetailsList);

        // scrap used is taken off the coil in every path (before, only the from-inward path did it,
        // so scrap used for parent-instruction or slit-to-cut plans could be used again)
        if ("Y".equals(isScrapWeightUsed)) {
            inwardEntry.setScrapWeight(scrapWeight > 0 ? scrapWeight : 0.0f);
        }
        if (fromParentInstruction) {
            parentInstruction.setUpdatedBy(userId);
            instructionRepository.save(parentInstruction);
            if ("Y".equals(isScrapWeightUsed)) {
                inwardService.saveEntry(inwardEntry);
            }
        } else if (fromInward) {
            inwardEntry.setUpdatedBy(userId);
            inwardService.saveEntry(inwardEntry);
        } else if ("Y".equals(isScrapWeightUsed)) {
            inwardService.saveEntry(inwardEntry);
        }
        return new ResponseEntity<Object>(partDetailsResponseList, HttpStatus.CREATED);
    }

    /** Marks the current transaction rollback-only so earlier updates are undone, then returns the error response. */
    private ResponseEntity<Object> rollbackAndRespond(Object body, HttpStatus status) {
        TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
        return new ResponseEntity<>(body, status);
    }

    /** 400 response for errors found before anything was written (nothing to roll back). */
    private static ResponseEntity<Object> failure(String code, String message) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("Content-Type", "application/json");
        return new ResponseEntity<>(failureBody(code, message), headers, HttpStatus.BAD_REQUEST);
    }

    private static Map<String, Object> failureBody(String code, String message) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", "failure");
        body.put("code", code);
        body.put("message", message);
        return body;
    }

    private static double nz(Float v) {
        return v != null ? v : 0d;
    }

    private static double nz(Double v) {
        return v != null ? v : 0d;
    }

    /** Weight a new packet takes from the coil: planned weight, or actual weight when planned is 0 (scrap packets). */
    private static double plannedOrActualWeight(InstructionRequestDto dto) {
        if (dto.getPlannedWeight() != null && dto.getPlannedWeight() > 0) {
            return dto.getPlannedWeight();
        }
        return dto.getActualWeight() != null && dto.getActualWeight() > 0 ? dto.getActualWeight() : 0d;
    }

    /**
     * Checks everything addInstruction would otherwise crash on (500) and returns a message,
     * or null when the request is usable.
     */
    static String validateSaveRequest(List<InstructionSaveRequestDto> parts) {
        if (parts == null || parts.isEmpty()) {
            return "No instructions in request";
        }
        for (InstructionSaveRequestDto part : parts) {
            if (part == null || part.getInstructionRequestDTOs() == null || part.getInstructionRequestDTOs().isEmpty()) {
                return "Every part must have at least one packet";
            }
            if (part.getPartDetailsRequest() == null) {
                return "Part details are required for every part";
            }
            if (part.getParentInstructionIds() != null && part.getParentInstructionIds().getInstructionIds() != null
                    && !part.getParentInstructionIds().getInstructionIds().isEmpty()
                    && part.getParentInstructionIds().getGroupId() == null) {
                return "groupId is required when parent instruction ids are given";
            }
        }
        InstructionRequestDto first = parts.get(0).getInstructionRequestDTOs().get(0);
        if (first == null || first.getInwardId() == null) {
            return "inwardId is required";
        }
        Integer processId = first.getProcessId();
        if (processId == null) {
            return "processId is required";
        }
        boolean cut = processId == 1 || processId == 3;
        for (InstructionSaveRequestDto part : parts) {
            if (!cut && part.getPartDetailsRequest().getLength() == null) {
                return "Part length is required for slitting";
            }
            for (InstructionRequestDto dto : part.getInstructionRequestDTOs()) {
                if (dto == null || dto.getPlannedWeight() == null) {
                    return "plannedWeight is required for every packet";
                }
                if (cut && (dto.getPlannedLength() == null || dto.getPlannedNoOfPieces() == null)) {
                    return "plannedLength and plannedNoOfPieces are required for every cut packet";
                }
            }
        }
        return null;
    }
    
	public BigDecimal calculatePTinAdd(List<InstructionSaveRequestDto> mainRequest) {
		if (mainRequest == null || mainRequest.isEmpty()) {
			return BigDecimal.ZERO;
		}

		Integer inwardEntryId = null;
		BigDecimal totalPacketWeight = BigDecimal.ZERO;
		Set<Integer> parentPacketIds = new HashSet<>(); // packets being cut in this request
		Set<Integer> slitGroupIds = new HashSet<>();

		// 1. New packets (all parts) + collect parent packet ids
		for (InstructionSaveRequestDto maindto : mainRequest) {
			if (maindto == null) {
				continue;
			}
			if (maindto.getParentInstructionIds() != null
					&& maindto.getParentInstructionIds().getInstructionIds() != null) {
				parentPacketIds.addAll(maindto.getParentInstructionIds().getInstructionIds());
			}
			for (InstructionRequestDto dto : maindto.getInstructionRequestDTOs()) {
				if (inwardEntryId == null) {
					inwardEntryId = dto.getInwardId();
				}
				// child packets replace their parent packet: do not count the parent as well
				if (dto.getParentInstructionId() != null) {
					parentPacketIds.add(dto.getParentInstructionId());
				}
				// cut packets replace the slit packets of their group: do not count those as well
				if (dto.getGroupId() != null && slitGroupIds.add(dto.getGroupId())) {
					for (Instruction slit : instructionRepository.findByGroupId(dto.getGroupId())) {
						parentPacketIds.add(slit.getInstructionId());
					}
				}
				// same rule as findPacketsForPositiveTolerence: actual weight if above 0, else planned
				BigDecimal newWeight = toBigDecimal(dto.getActualWeight());
				if (newWeight == null || newWeight.signum() <= 0) {
					newWeight = toBigDecimal(dto.getPlannedWeight());
				}
				if (newWeight != null) {
					totalPacketWeight = totalPacketWeight.add(newWeight);
				}
			}
		}
		if (inwardEntryId == null) {
			return BigDecimal.ZERO;
		}

		// 2. Existing packets on the coil, excluding the parents being cut
		List<Object[]> results = instructionRepository.findPacketsForPositiveTolerence(inwardEntryId);
		BigDecimal totalCoilWeight = BigDecimal.ZERO;
		for (Object[] row : results) {
			Integer instructionId = toInteger(row[1]);
			BigDecimal rowWeight = toBigDecimal(row[2]);
			BigDecimal coilWeight = toBigDecimal(row[3]);

			if (coilWeight != null) {
				totalCoilWeight = coilWeight;
			}
			if (instructionId != null && parentPacketIds.contains(instructionId)) {
				continue; // parent packet -> its weight is now in the new packets
			}
			if (rowWeight != null) {
				totalPacketWeight = totalPacketWeight.add(rowWeight);
			}
		}

		if (totalCoilWeight.signum() <= 0) {
			log.warn("PT(add) skipped: coil weight not found for inwardEntryId={}", inwardEntryId);
			return BigDecimal.ZERO;
		}

		log.info("PT(add) inward={} coil={} totalPackets={} excludedParents={}", inwardEntryId, totalCoilWeight,
				totalPacketWeight, parentPacketIds);

		return totalPacketWeight.compareTo(totalCoilWeight) > 0 ? totalPacketWeight.subtract(totalCoilWeight)
				: BigDecimal.ZERO;
	}

    private static Integer toInteger(Object v) {
        if (v == null) return null;
        return (v instanceof Number) ? ((Number) v).intValue() : Integer.valueOf(v.toString().trim());
    }

    private static BigDecimal toBigDecimal(Object v) {
        if (v == null) return null;
        return (v instanceof BigDecimal) ? (BigDecimal) v : new BigDecimal(v.toString().trim());
    }
    
	public BigDecimal calculatePTinUpdate(InstructionFinishDto instructionFinishDto) {
		List<InstructionRequestDto> instructionRequestDtos = instructionFinishDto.getInstructionDtos();
		if (instructionRequestDtos == null || instructionRequestDtos.isEmpty()) {
			return BigDecimal.ZERO;
		}
		
		Map<Integer, BigDecimal> actualWeightByInstruction = new HashMap<>();
		for (InstructionRequestDto dto : instructionRequestDtos) {
			Float actualWeight = dto.getActualWeight();
			BigDecimal weight = (actualWeight != null) ? BigDecimal.valueOf(actualWeight) : BigDecimal.ZERO;
			actualWeightByInstruction.put(dto.getInstructionId(), weight);
		}
		
		// Resolve the inward entry id from the first instruction that exists
		Integer inwardEntryId = null;
		for (InstructionRequestDto dto : instructionRequestDtos) {
			Instruction instruction = findInstructionById(dto.getInstructionId());
			if (instruction != null) {
				// child packets have no direct coil: take it from the parent instruction
				InwardEntry coil = instruction.getInwardId() != null ? instruction.getInwardId()
						: (instruction.getParentInstruction() != null ? instruction.getParentInstruction().getInwardId() : null);
				if (coil != null) {
					inwardEntryId = coil.getInwardEntryId();
					break;
				}
			}
		}
		if (inwardEntryId == null) {
			return BigDecimal.ZERO;
		}

		List<Object[]> results = instructionRepository.findPacketsForPositiveTolerence(inwardEntryId);
		BigDecimal totalPacketWeight = BigDecimal.ZERO;
		BigDecimal totalCoilWeight = BigDecimal.ZERO;

		for (Object[] row : results) {
			Integer instructionId = (Integer) row[1];
			BigDecimal rowWeight = (BigDecimal) row[2];
			BigDecimal coilWeight = (BigDecimal) row[3];
			if (actualWeightByInstruction.containsKey(instructionId)) {
				// packet in this request: add the NEW weight from the request, not the saved one
				totalPacketWeight = totalPacketWeight.add(actualWeightByInstruction.get(instructionId));
			} else if (rowWeight != null) {
				// other packets on the coil: add the saved weight
				totalPacketWeight = totalPacketWeight.add(rowWeight);
			}
			if (coilWeight != null) {
				totalCoilWeight = coilWeight;
			}
		}

		return totalPacketWeight.compareTo(totalCoilWeight) > 0 ? totalPacketWeight.subtract(totalCoilWeight): BigDecimal.ZERO;
	}
	@Override
	public int getPartCount(Long theId) {

		int result = instructionRepository.getPartCount(theId);
		return result;
	}

	@Override
	public void updateS3PlanPDF(String partDetailsId, String url) {
		instructionRepository.updateS3PlanPDF(partDetailsId, url);
	}
	@Override
	public void updateS3PlanLabelPDF(String partDetailsId, String url) {
		instructionRepository.updateS3PlanLabelPDF(partDetailsId, url);
	}

	@Override
	public void updateS3FGLabelPDF(String partDetailsId, String url) {
		instructionRepository.updateS3FGLabelPDF(partDetailsId, url);
	}
	@Override
	public void updateS3InwardPDF(Integer inwardId, String url) {
		inwardEntryRepository.updateS3InwardPDF(inwardId, url);
	}

	@Override
	public void updateS3DCPDF(Integer inwardId, String url) {
		deliveryDetailsRepository.updateS3DCPDF(inwardId, url);
	}

	@Override
	public List<Instruction> findAllByInstructionIdInAndStatus(List<Integer> instructionIds, List<Integer> statusId) {
		return instructionRepository.findAllByInstructionIdInAndStatus(instructionIds, statusId);
	}

	private void updateCoilStatus(int inwardEntryId) {
		// No try/catch: a failure here must roll back the whole update, not leave the coil
		// status out of step (a swallowed repository exception would also mark the
		// transaction rollback-only and fail the commit with UnexpectedRollbackException).
		int status = 1;

		// getCoilStatus selects ONE column (min(stts)), so each row is a scalar, not an Object[].
		// Read it through List<?> so no cast to Object[] is inserted.
		List<?> results = inwardEntryRepository.getCoilStatus(inwardEntryId);

		if (results != null && !results.isEmpty()) {
			Object row = results.get(0);
			Object value = (row instanceof Object[]) ? (((Object[]) row).length > 0 ? ((Object[]) row)[0] : null) : row;
			if (value instanceof Number) {
				status = ((Number) value).intValue();
			}
		}
		if (status > 1) {
			inwardEntryRepository.updateInwardStatus(inwardEntryId, status);
		}
	}

	@Override
	public List<QRCodeResponse> getQRCodeDetails(InwardEntryPdfDto inwardEntryPdfDto) {

		List<QRCodeResponse> respo = new ArrayList<>();

		for (InstructionResponsePdfDto pdfInstruction : inwardEntryPdfDto.getInstructions()) {
			QRCodeResponse resp = new QRCodeResponse();
			resp.setCoilNo(inwardEntryPdfDto.getCoilNumber());
			resp.setCustomerBatchNo(inwardEntryPdfDto.getCustomerBatchId());
			resp.setMaterialDesc(inwardEntryPdfDto.getMatDescription());
			resp.setMaterialGrade(inwardEntryPdfDto.getMaterialGradeName() );
			resp.setPartyName( inwardEntryPdfDto.getPartyName());
			resp.setInstructionId( pdfInstruction.getInstructionId() );
			
			Float fThickness = inwardEntryPdfDto.getFThickness();
			Float plannedWidth = pdfInstruction.getPlannedWidth();
			Float plannedLength  = pdfInstruction.getPlannedLength() ;
			resp.setFthickness((decfor.format( fThickness.doubleValue())));
			resp.setFwidth((decfor.format( plannedWidth.doubleValue())));
			resp.setFlength( (decfor.format( plannedLength.doubleValue())));
			if(pdfInstruction.getProcess().getProcessId() == 1 || pdfInstruction.getProcess().getProcessId() == 3){
				Float totalWeightCut  = inwardEntryPdfDto.getTotalWeightCut();
				resp.setFweight(decfor.format( totalWeightCut.doubleValue()));
			} else {
				Float totalWeightSlit = inwardEntryPdfDto.getTotalWeightSlit();
				resp.setFweight(decfor.format( totalWeightSlit.doubleValue()));
			}
			if(pdfInstruction.getEndUserTagsEntity()!=null && pdfInstruction.getEndUserTagsEntity().getTagName()!=null) {
				resp.setEndUserTag(pdfInstruction.getEndUserTagsEntity().getTagName());
			} else {
				resp.setEndUserTag("");
			}
			respo.add(resp);
		}
		return respo;
	}

	@Override
	public List<QRCodeResponse> getQRCodeDetails_Finish(Integer inwardId) {

		Optional<InwardEntry> result = inwardEntryRepository.findById(inwardId);
		InwardEntry theEntry = null;
		if (result.isPresent()) {
			theEntry = result.get();
		}
		List<QRCodeResponse> resp = new ArrayList<>();

		for (Instruction instruction : theEntry.getInstructions()) {
			if (instruction.getStatus().getStatusId() == 3) {
				QRCodeResponse obj = new QRCodeResponse();
				obj.setCoilNo(instruction.getInwardId().getCoilNumber());
				obj.setCustomerBatchNo(instruction.getInwardId().getCustomerBatchId());
				obj.setMaterialDesc(instruction.getInwardId().getMaterial().getDescription());
				obj.setMaterialGrade(instruction.getInwardId().getMaterialGrade().getGradeName());
				obj.setPartyName(instruction.getInwardId().getParty().getPartyName());
				obj.setInstructionId(instruction.getInstructionId());

				obj.setFthickness(decfor.format(instruction.getInwardId().getfThickness()));
				obj.setFwidth("" + instruction.getActualWidth());
				obj.setFlength("" + instruction.getActualLength());
				obj.setFweight(decfor.format(instruction.getInwardId().getfQuantity()));
				obj.setGrossWeight(decfor.format(instruction.getInwardId().getGrossWeight()));
				resp.add(obj);
			}
		}
		return resp;
	}

	@Override
	public ResponseEntity<Object> updateClassification(UpdateClassificationDTO dto) {
		ResponseEntity<Object> response = null;
		try {
			instructionRepository.updateClassification(dto.getInstructionId(), dto.getInwardId(), dto.getPacketClassificationId());
			response = new ResponseEntity<>("{\"status\": \"success\", \"message\": \"Classification updated successfully..! \"}", new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			response = new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Failed to updated Classification. Please enter valid data..! \"}", new HttpHeaders(), HttpStatus.OK);
		}
		return response;
	}
     
	@Override
	public DeliveryDto fetchDeliveryDetails(int instructionId) {
		DeliveryDto result = new DeliveryDto();
		List<Object[]> rows = instructionRepository.fetchDeliveryDetails(instructionId);
		if (rows != null) {
			Object[] row = rows.get(0);
			result.setDeliveryId(row[0] != null ? ((Number) row[0]).intValue() : 0);
			result.setDeliveryType(row[1] != null ? (String) row[1] : "");
			result.setToLocationAddress(row[2] != null ? (String) row[2] : "");
			result.setDetails(row[3] != null ? (String) row[3] : "");
			result.setCity(row[4] != null ? (String) row[4] : "");
			result.setState(row[5] != null ? (String) row[5] : "");
			result.setPincode(row[6] != null ? ((Number) row[6]).intValue() : 0);
		}
		return result;
	}

}
