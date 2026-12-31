package com.steel.product.application.controller;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.steel.product.application.dto.delivery.DeliveryPDFRequestDTO;
import com.steel.product.application.dto.inward.EndUserTagWisePacketsDTO;
import com.steel.product.application.dto.inward.InwardDto;
import com.steel.product.application.dto.inward.InwardEntryResponseDto;
import com.steel.product.application.dto.inward.SearchListPageRequest;
import com.steel.product.application.dto.inward.WIPListResponseDTO;
import com.steel.product.application.dto.inward.PartyWiseListResponseDTO;
import com.steel.product.application.dto.instruction.WIPChildListResponseDTO;
import com.steel.product.application.oauth.service.UserInfoService;
import com.steel.product.application.entity.InwardDoc;
import com.steel.product.application.entity.InwardEntry;
import com.steel.product.application.service.AWSS3Service;
import com.steel.product.application.service.EndUserTagsService;
import com.steel.product.application.service.InwardDocService;
import com.steel.product.application.service.InwardEntryService;
import com.steel.product.application.service.LocationMasterService;
import com.steel.product.application.service.MaterialDescriptionService;
import com.steel.product.application.service.MaterialGradeService;
import com.steel.product.application.service.PacketClassificationService;
import com.steel.product.application.service.PartyDetailsService;
import com.steel.product.application.service.StatusService;
import com.steel.product.application.service.UserService;
import com.steel.product.application.util.CommonUtil;

import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.log4j.Log4j2;
import net.minidev.json.JSONObject;

@RestController
@CrossOrigin
@Tag(name = "Inward Entry", description = "Inward Entry")
@RequestMapping({ "/inwardEntry" })
@Log4j2
public class InwardEntryController {

	private InwardEntryService inwdEntrySvc;

	private PartyDetailsService partyDetailsService;

	private LocationMasterService locationMasterService;

	private PacketClassificationService packetClassificationService;

	private EndUserTagsService endUserTagsService;

	private StatusService statusService;

	private MaterialDescriptionService matDescService;

	private MaterialGradeService matGradeService;

	private AWSS3Service awsS3Service;

	private CommonUtil commonUtil;

	private InwardDocService inwardDocService;

	private UserInfoService userInfoService;

	private Timestamp timestamp = new Timestamp(System.currentTimeMillis());

	@Autowired
	public InwardEntryController(InwardEntryService inwdEntrySvc, PartyDetailsService partyDetailsService,
			StatusService statusService, MaterialDescriptionService matDescService,
			MaterialGradeService matGradeService, UserService userSerive, AWSS3Service awsS3Service,
			InwardDocService inwardDocService, CommonUtil commonUtil, LocationMasterService locationMasterService,
			PacketClassificationService packetClassificationService, EndUserTagsService endUserTagsService,
			UserInfoService userInfoService) {
		this.userInfoService = userInfoService;
		this.inwdEntrySvc = inwdEntrySvc;
		this.partyDetailsService = partyDetailsService;
		this.statusService = statusService;
		this.matDescService = matDescService;
		this.matGradeService = matGradeService;
		this.awsS3Service = awsS3Service;
		this.inwardDocService = inwardDocService;
		this.commonUtil = commonUtil;
		this.locationMasterService = locationMasterService;
		this.packetClassificationService = packetClassificationService;
		this.endUserTagsService = endUserTagsService;
	}

	@PostMapping("/addNew")
	public ResponseEntity<Object> saveInwardEntry(@Valid @ModelAttribute InwardDto inwarddto, HttpServletRequest request) {
		InwardEntry inwardEntry = new InwardEntry();
		System.out.println("DTO details " + inwarddto);
		log.info("Inside saveInwardEntry ");
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		try {
			int userId = commonUtil.getUserId();
			inwardEntry.setInwardEntryId(0);
			inwardEntry.setPurposeType(inwarddto.getPurposeType());
			boolean isPresent = this.inwdEntrySvc.isCoilNumberPresent(inwarddto.getCoilNumber());
			if(isPresent) {
				log.error("duplicate coil number ");
				return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Entered Coil Number already exists\"}", headers, HttpStatus.BAD_REQUEST);
			}
			inwardEntry.setParty(this.partyDetailsService.getPartyById(inwarddto.getPartyId()));
			if (inwarddto != null && inwarddto.getLocationId() > 0) {
				log.info("inwarddto.getLocationId() == " + inwarddto.getLocationId());
				inwardEntry.setLocation(this.locationMasterService.getByLocationId(inwarddto.getLocationId()));
			}
			if (inwarddto != null && inwarddto.getPacketClassificationId() > 0) {
				log.info("inwarddto.getPacketClassificationId() == " + inwarddto.getPacketClassificationId());
				inwardEntry.setPacketClassification(this.packetClassificationService.getPacketClassificationById(inwarddto.getPacketClassificationId()));
			}

			if (inwarddto != null && inwarddto.getEndUserTagId() > 0) {
				log.info("inwarddto.getEndUserTagId() == " + inwarddto.getEndUserTagId());
				inwardEntry.setEndUserTagsEntity(this.endUserTagsService.getEndUserTagsById(inwarddto.getEndUserTagId()));
			}
			inwardEntry.setNoofpieces( inwarddto.getNoofpieces());
			
			if (inwarddto.getfQuantity() <= 0) {
				log.error("inwarddto.getfQuantity() is invalid");
				return new ResponseEntity<Object>("Invalid present weight entered.", headers, HttpStatus.BAD_REQUEST);
			}
			inwardEntry.setCoilNumber(inwarddto.getCoilNumber());
			inwardEntry.setBatchNumber(inwarddto.getBatchNumber());
			inwardEntry.setInwardType(inwarddto.getInwardType());
			inwardEntry.setdReceivedDate(Timestamp.valueOf(inwarddto.getInwardDate()));
			inwardEntry.setInStockWeight(inwarddto.getfQuantity());

			if (inwarddto.getBillDate() != null)
				inwardEntry.setdBillDate(Timestamp.valueOf(inwarddto.getBillDate()));

			inwardEntry.setvLorryNo(inwarddto.getVehicleNumber());
			inwardEntry.setvInvoiceNo(inwarddto.getInvoiceNumber());
			inwardEntry.setdInvoiceDate(Timestamp.valueOf(inwarddto.getInvoiceDate()));

			inwardEntry.setCustomerCoilId(inwarddto.getCustomerCoilId());
			inwardEntry.setCustomerInvoiceNo(inwarddto.getCustomerInvoiceNo());
			inwardEntry.setCustomerBatchId(inwarddto.getCustomerBatchId());

			inwardEntry.setMaterial(this.matDescService.getMatById(inwarddto.getMaterialId()));
			inwardEntry.setMaterialGrade(matGradeService.getById(inwarddto.getMaterialGradeId()));
			
			inwardEntry.setfWidth(inwarddto.getWidth());
			inwardEntry.setfThickness(inwarddto.getThickness());
			inwardEntry.setfLength(inwarddto.getLength());
			inwardEntry.setAvailableLength(inwarddto.getLength());
			inwardEntry.setfQuantity(inwarddto.getfQuantity());
			inwardEntry.setGrossWeight(inwarddto.getGrossWeight());
			if("Coil".equals(inwarddto.getInwardType())) {
				inwardEntry.setStatus(this.statusService.getStatusById(1));
			} else {
				inwardEntry.setStatus(this.statusService.getStatusById(inwarddto.getStatusId()));
			}
			inwardEntry.setvProcess(inwarddto.getProcess());
			inwardEntry.setTdcNo(inwarddto.getTdcNo());
			inwardEntry.setFpresent(inwarddto.getfQuantity());
			inwardEntry.setValueOfGoods(inwarddto.getValueOfGoods());

			inwardEntry.setBilledweight(0);
			inwardEntry.setParentCoilNumber(null);
			inwardEntry.setvParentBundleNumber(0);
			inwardEntry.setRemarks(inwarddto.getRemarks());
			inwardEntry.setIsDeleted(Boolean.valueOf(false));
			inwardEntry.setCreatedOn(this.timestamp);
			inwardEntry.setUpdatedOn(this.timestamp);
			inwardEntry.setCreatedBy(userId);
			inwardEntry.setUpdatedBy(userId);

			if (inwarddto.getTestCertificateFile() != null) {
				String fileUrl = awsS3Service.uploadFile(inwarddto.getTestCertificateFile());
				inwardEntry.setTestCertificateFileUrl(fileUrl);
			}
			inwardEntry.setTestCertificateNumber(inwarddto.getTestCertificateNumber());
			InwardEntry savedInwardEntry = inwdEntrySvc.saveEntry(inwardEntry);

			if (inwarddto.getInwardFiles() != null) {
				for (MultipartFile file : inwarddto.getInwardFiles()) {
					InwardDoc inwardDoc = new InwardDoc();
					inwardDoc.setInwardEntry(inwardEntry);
					String str = awsS3Service.uploadFile(file);
					inwardDoc.setDocUrl(str);
					inwardDocService.save(inwardDoc);
				}
			}
			return new ResponseEntity<Object>(InwardEntry.valueOfResponse(inwardEntry), headers, HttpStatus.OK);
		} catch (Exception e) {
			log.info("e.getMessage() == " + e.getMessage());
			e.printStackTrace();
			return new ResponseEntity<Object>(e.getMessage(), headers, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@PutMapping({ "/update" })
	public ResponseEntity<Object> updateEntry(@RequestBody InwardDto inwarddto, HttpServletRequest request) {
		InwardEntry inwardEntry = new InwardEntry();
		System.out.println("DTO details " + inwarddto);
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		try {
			int userId = commonUtil.getUserId();
			inwardEntry = inwdEntrySvc.getByEntryId(inwarddto.getInwardId());
			inwardEntry.setPurposeType(inwarddto.getPurposeType());
			inwardEntry.setParty(this.partyDetailsService.getPartyById(inwarddto.getPartyId()));
			if (inwarddto != null && inwarddto.getLocationId() > 0) {
				inwardEntry.setLocation(this.locationMasterService.getByLocationId(inwarddto.getLocationId()));
			}
			if (inwarddto != null && inwarddto.getPacketClassificationId() > 0) {
				log.info("inwarddto.getPacketClassificationId() == " + inwarddto.getPacketClassificationId());
				inwardEntry.setPacketClassification(this.packetClassificationService.getPacketClassificationById(inwarddto.getPacketClassificationId()));
			}

			if (inwarddto != null && inwarddto.getEndUserTagId() > 0) {
				log.info("inwarddto.getEndUserTagId() == " + inwarddto.getEndUserTagId());
				inwardEntry.setEndUserTagsEntity(this.endUserTagsService.getEndUserTagsById(inwarddto.getEndUserTagId()));
			}
			inwardEntry.setNoofpieces( inwarddto.getNoofpieces());
			inwardEntry.setCoilNumber(inwarddto.getCoilNumber());
			inwardEntry.setBatchNumber(inwarddto.getBatchNumber());
			inwardEntry.setdReceivedDate(Timestamp.valueOf(inwarddto.getInwardDate()));
			if (inwarddto.getBillDate() != null)
				inwardEntry.setdBillDate(Timestamp.valueOf(inwarddto.getBillDate()));

			inwardEntry.setvLorryNo(inwarddto.getVehicleNumber());
			inwardEntry.setvInvoiceNo(inwarddto.getInvoiceNumber());
			inwardEntry.setdInvoiceDate(Timestamp.valueOf(inwarddto.getInvoiceDate()));
			inwardEntry.setInwardType( inwarddto.getInwardType() );
			//inwardEntry.setCustomerCoilId(inwarddto.getCustomerCoilId());
			//inwardEntry.setCustomerBatchId(inwarddto.getCustomerBatchId());

			inwardEntry.setMaterial(this.matDescService.getMatById(inwarddto.getMaterialId()));
			inwardEntry.setMaterialGrade(matGradeService.getById(inwarddto.getMaterialGradeId()));
			
			// Weights are reset only while the coil is still RECEIVED in the database: the status sent by the
			// screen can be old, and resetting fpresent on a planned coil would make it available again.
			if (inwarddto.getStatusId() == 1 && inwardEntry.getStatus() != null && inwardEntry.getStatus().getStatusId() == 1) {
				inwardEntry.setfWidth(inwarddto.getWidth());
				inwardEntry.setfQuantity(inwarddto.getfQuantity());
				inwardEntry.setGrossWeight(inwarddto.getGrossWeight());
				inwardEntry.setfThickness(inwarddto.getThickness());
				inwardEntry.setFpresent(inwarddto.getfQuantity());
				inwardEntry.setInStockWeight(inwarddto.getfQuantity());
				inwardEntry.setfLength(inwarddto.getLength());
			}
			
			inwardEntry.setvProcess(inwarddto.getProcess());
			if (inwarddto.getTdcNo() != null && inwarddto.getTdcNo().length() > 0) {
				inwardEntry.setTdcNo(inwarddto.getTdcNo());
			}
			inwardEntry.setBilledweight(0);
			inwardEntry.setParentCoilNumber(null);
			inwardEntry.setvParentBundleNumber(0);
			inwardEntry.setIsDeleted(Boolean.valueOf(false));
			inwardEntry.setUpdatedBy(userId);

			if (inwarddto.getTestCertificateFile() != null) {
				String fileUrl = awsS3Service.uploadFile(inwarddto.getTestCertificateFile());
				inwardEntry.setTestCertificateFileUrl(fileUrl);
			}
			inwardEntry.setTestCertificateNumber(inwarddto.getTestCertificateNumber());
			inwdEntrySvc.saveEntry(inwardEntry);

			if (inwarddto.getInwardFiles() != null) {

				for (MultipartFile file : inwarddto.getInwardFiles()) {

					InwardDoc inwardDoc = new InwardDoc();
					inwardDoc.setInwardEntry(inwardEntry);
					String str = awsS3Service.uploadFile(file);
					inwardDoc.setDocUrl(str);

					System.out.println("inwardDoc: " + inwardDoc);
					inwardDocService.save(inwardDoc);
				}
			}
			return new ResponseEntity<Object>("success", headers,HttpStatus.OK);
		} catch (Exception e) {
			e.printStackTrace();
			return new ResponseEntity<Object>(e.getMessage(), headers, HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}
	
	//  This is for Partywise Register
	@PostMapping({ "/partywiselist" })
	public ResponseEntity<Object> partywiselist(@RequestBody SearchListPageRequest searchListPageRequest) {
		Map<String, Object> response = new HashMap<>();
		log.info("in partywiselist ");

		if ("ENDUSER".equals(searchListPageRequest.getLoginType())) {
			Page<Object[]> pageResult = inwdEntrySvc.partywiselistEndUserTagWise(searchListPageRequest);
			List<EndUserTagWisePacketsDTO> responseList = new ArrayList<>();
			for (Object[] result : pageResult) {
				EndUserTagWisePacketsDTO dto = new EndUserTagWisePacketsDTO();
				dto.setCoilNumber(result[0] != null ? (String) result[0] : null);
				dto.setCustomerBatchId(result[1] != null ? (String) result[1] : null);
				dto.setMaterialDesc(result[2] != null ? (String) result[2] : null);
				dto.setMaterialGrade(result[3] != null ? (String) result[3] : null);
				dto.setThickness(result[4] != null ? (Float) result[4] : null);
				dto.setWidth(result[5] != null ? (Float) result[5] : null);
				dto.setLength(result[6] != null ? (Float) result[6] : null);
				dto.setClassificationTag(result[7] != null ? (String) result[7] : null);
				dto.setEndUserTagName(result[8] != null ? (String) result[8] : null);
				dto.setInwardStatus(result[9] != null ? (String) result[9] : null);
				dto.setPacketStatus(result[10] != null ? (String) result[10] : null);
				dto.setCreatedBy(result[11] != null ? (String) result[11] : null);
				responseList.add(dto);
			}
			response.put("content", responseList);
			response.put("currentPage", pageResult.getNumber());
			response.put("totalItems", pageResult.getTotalElements());
			response.put("totalPages", pageResult.getTotalPages());
			return new ResponseEntity<Object>(response, HttpStatus.OK);
		} else {
			Page<Object[]> packetsList1 = inwdEntrySvc.listAllLocationWiseInwards(searchListPageRequest);
			response.put("content", buildInwardList(packetsList1));
			response.put("currentPage", packetsList1.getNumber());
			response.put("totalItems", packetsList1.getTotalElements());
			response.put("totalPages", packetsList1.getTotalPages());

			String partyIdStr = searchListPageRequest.getPartyId();
			if (partyIdStr != null && !partyIdStr.trim().isEmpty() && Integer.parseInt(partyIdStr.trim()) > 0) {
				Object[] totals = inwdEntrySvc.getPartyWeightTotals(Integer.parseInt(partyIdStr.trim()));
				response.put("totalInStockWeight", toThreeDecimals(totals[0]));
				response.put("totalPresentWeight", toThreeDecimals(totals[1]));
			}
			return new ResponseEntity<Object>(response, HttpStatus.OK);
		}
	}

	//  This is for Inward List
	@PostMapping({ "/inwardlist" })
	public ResponseEntity<Object> inwardList(@RequestBody SearchListPageRequest searchListPageRequest) {
		log.info("in inwardList ");
		Map<String, Object> response = new HashMap<>();
		// page of inward ids (filtered + sorted: coil no, customer batch id, thickness, width, net weight, end user, created on)
		Page<Object[]> packetsList1 = inwdEntrySvc.inwardListPage(searchListPageRequest);
		// inward + packet rows for the page ids via native query (no JPA entity loading), one DTO per inward
		response.put("content", buildInwardList(packetsList1));
		response.put("currentPage", packetsList1.getNumber());
		response.put("totalItems", packetsList1.getTotalElements());
		response.put("totalPages", packetsList1.getTotalPages());
		return new ResponseEntity<Object>(response, HttpStatus.OK);
	}

	/**
	 * Inward rows for a page of inward ids (partywiselist / inwardlist): runs the native details query and groups the
	 * inward + packet rows into one DTO per inward, keeping the page order.
	 */
	private List<PartyWiseListResponseDTO> buildInwardList(Page<Object[]> page) {
		List<Integer> inwardIdList = new ArrayList<>();
		for (Object[] result : page) {
			inwardIdList.add(result[0] != null ? ((Number) result[0]).intValue() : null);
		}
		log.info("In InwardEntryController.inwardIdList === " + inwardIdList);
		Map<Integer, String> userMap = userInfoService.getAllActiveUserNameMap();
		{ // inward + packet rows (native query, page order) -> one DTO per inward
			Map<Integer, PartyWiseListResponseDTO> inwardMap = new LinkedHashMap<>();
			for (Object[] r : inwdEntrySvc.partyWiseListDetails(inwardIdList)) {
				Integer inwardId = toInt(r[0]);
				PartyWiseListResponseDTO parent = inwardMap.get(inwardId);
				if (parent == null) {
					parent = new PartyWiseListResponseDTO();
					parent.setInwardEntryId(inwardId);
					parent.setCoilNumber(toStr(r[1]));
					parent.setCustomerBatchId(toStr(r[2]));
					parent.setCoilAge(toInt(r[3]));
					parent.setPartyId(toInt(r[4]));
					parent.setPartyName(toStr(r[5]));
					parent.setInwardStatus(toStr(r[6]));
					parent.setMaterialDesc(toStr(r[7]));
					parent.setMaterialGrade(toStr(r[8]));
					parent.setFThickness(toFloat(r[9]));
					parent.setFWidth(toFloat(r[10]));
					parent.setFLength(toFloat(r[11]));
					parent.setFQuantity(toFloat(r[12]));
					parent.setFpresent(toFloat(r[13]));
					parent.setInStockWeight(toFloat(r[14]));
					parent.setGrossWeight(toFloat(r[15]));
					parent.setNoofpieces(toInt(r[16]));
					parent.setCustomerInvoiceNo(toStr(r[17]));
					parent.setDReceivedDate((Date) r[18]);
					parent.setCreatedOn((Date) r[19]);
					parent.setCreatedBy(toInt(r[20]));
					parent.setCreatedByName(parent.getCreatedBy() != null ? userMap.get(parent.getCreatedBy()) : null);
					parent.setNetWeight(parent.getFQuantity());
					parent.setEndUserTagName(toStr(r[36]));
					parent.setInwardType(toStr(r[37]));
					parent.setLocationId(toInt(r[38]));
					parent.setLocationName(toStr(r[39]));
					parent.setInstruction(new ArrayList<>());
					inwardMap.put(inwardId, parent);
				}
				if (r[21] != null) {
					WIPChildListResponseDTO child = new WIPChildListResponseDTO();
					child.setInwardEntryId(inwardId);
					child.setInstructionId(toInt(r[21]));
					child.setPlannedLength(toFloat(r[22]));
					child.setPlannedWidth(toFloat(r[23]));
					child.setPlannedWeight(toFloat(r[24]));
					child.setPlannedNoOfPieces(toInt(r[25]));
					child.setActualLength(toFloat(r[26]));
					child.setActualWidth(toFloat(r[27]));
					child.setActualWeight(toFloat(r[28]));
					child.setActualNoOfPieces(toInt(r[29]));
					child.setInstructionDate((Date) r[30]);
					child.setStatusName(toStr(r[31]));
					child.setProcessName(toStr(r[32]));
					child.setClassificationName(toStr(r[33]));
					child.setEndUserTagName(toStr(r[34]));
					child.setRemarks(toStr(r[35]));
					child.setIsSlitAndCut(toBool(r[40]));
					parent.getInstruction().add(child);
				}
			}
			return new ArrayList<>(inwardMap.values());
		}
	}

	/*
	//  This is for Inward List
	@GetMapping({ "/listOLD/{pageNo}/{pageSize}" })
	public ResponseEntity<Object> findAllWithPagination(@PathVariable int pageNo, @PathVariable int pageSize,
			@RequestParam(required = false, name = "searchText") String searchText,
			@RequestParam(required = false, name = "partyId") String partyId) {
		SearchListPageRequest searchListPageRequest = new SearchListPageRequest();
		searchListPageRequest.setPageNo(pageNo);
		searchListPageRequest.setPageSize(pageSize);
		searchListPageRequest.setSearchText(searchText);
		searchListPageRequest.setPartyId(partyId);

		Map<String, Object> response = new HashMap<>();
		Page<InwardEntry> pageResult = inwdEntrySvc.partywiselist(searchListPageRequest);
		List<Object> inwardList = pageResult.stream().map(inw -> InwardEntry.valueOfResponse(inw))
				.collect(Collectors.toList());
		response.put("content", inwardList);
		response.put("currentPage", pageResult.getNumber());
		response.put("totalItems", pageResult.getTotalElements());
		response.put("totalPages", pageResult.getTotalPages());
		return new ResponseEntity<Object>(response, HttpStatus.OK);
	}*/
	
	@PostMapping({ "/wiplist" })
	public ResponseEntity<Object> wiplist(@RequestBody SearchListPageRequest request) {
		log.info("in wiplist ");
		long startMs = System.currentTimeMillis();
		Map<String, Object> response = new HashMap<>();
		String searchText = request.getSearchText() != null ? request.getSearchText().trim() : "";
		request.setSearchText(searchText);
		// A numeric search is tried as a plan (instruction) id first; if no plan matches, or the text is not a number
		// (coil number, batch id, invoice no, party, material), use the normal WIP search.
		Page<Object[]> packetsList1 = null;
		boolean planIdSearch = false;
		if (searchText.matches("\\d+")) {
			packetsList1 = inwdEntrySvc.wipInwardIdListPlanId(request);
			planIdSearch = packetsList1.getTotalElements() > 0;
		}
		if (!planIdSearch) {
			packetsList1 = inwdEntrySvc.listWIPInwards(request);
		}

		long pageMs = System.currentTimeMillis();
		List<Integer> inwardIdList = new ArrayList<>();
		for (Object[] result : packetsList1) {
			Integer inwardId = toInt(result[0]);
			inwardIdList.add(inwardId);
		}
		List<Object[]> packetsList = null;
		if (planIdSearch) {
			packetsList = inwdEntrySvc.wipListNewQueryWithPlanId(searchText);
		} else {
			packetsList = inwdEntrySvc.wipListNewQuery(inwardIdList);
		}
		long packetsMs = System.currentTimeMillis();
		List<String> coilNumbers = packetsList.stream().map(r -> (String) r[2]).filter(Objects::nonNull).distinct()
				.collect(Collectors.toList());
		Map<String, String> wipQtyMap = inwdEntrySvc.getWipQtyByCoilNumbersFromBaseTables(coilNumbers);
		long wipQtyMs = System.currentTimeMillis();
		Map<Integer, String> userMap = userInfoService.getAllActiveUserNameMap();

		Map<Integer, WIPListResponseDTO> inwardMap = new LinkedHashMap<>();
		List<WIPChildListResponseDTO> childList = new ArrayList<WIPChildListResponseDTO>();
		for (Object[] result : packetsList) {
			WIPChildListResponseDTO child = new WIPChildListResponseDTO();
			WIPListResponseDTO parent = new WIPListResponseDTO();
			parent.setInwardEntryId(toInt(result[1]));
			parent.setCoilNumber(result[2] != null ? (String) result[2] : null);
			parent.setCustomerBatchId(result[3] != null ? (String) result[3] : null);
			parent.setCoilAge( toInt(result[4]));
			parent.setPartyName(result[5] != null ? (String) result[5] : null);
			parent.setInwardStatus( result[6] != null ? (String) result[6] : null);
			parent.setMaterialDesc(result[7] != null ? (String) result[7] : null);
			parent.setMaterialGrade(result[8] != null ? (String) result[8] : null);
			parent.setMaterialSubGrade(result[9] != null ? (String) result[9] : null);
			parent.setMmId(result[10] != null ? (String) result[10] : null);
			parent.setFLength(result[11] != null ? (Float) result[11] : null);
			parent.setFThickness(result[12] != null ? (Float) result[12] : null);
			parent.setFWidth(result[13] != null ? (Float) result[13] : null);
			parent.setFpresent(result[14] != null ? (Float) result[14] : null);
			//parent.setGrossWeight(result[15] != null ? (Float) result[15] : null);

			parent.setCreatedByName(userMap.get(result[32] != null ? toInt(result[32]) : 0));
			String wipQty = parent.getCoilNumber() != null ? wipQtyMap.get(parent.getCoilNumber()) : null;
			if (wipQty != null && !wipQty.trim().isEmpty()) {
				try {
					parent.setWipQty(Float.parseFloat(wipQty.trim()));
					parent.setGrossWeight(Float.parseFloat(wipQty.trim()));
				} catch (NumberFormatException e) {
					log.warn("Invalid wipQty '{}' for coil {}", wipQty, parent.getCoilNumber());
				}
			}

			child.setInstructionId(toInt(result[0]));
			child.setActualLength(result[16] != null ? (Float) result[16] : null);
			child.setActualNoOfPieces(toInt(result[17]));
			child.setActualWeight(result[18] != null ? (Float) result[18] : null);
			child.setActualWidth(result[19] != null ? (Float) result[19] : null);
			child.setInstructionDate(result[21] != null ? (Date) result[21] : null);
			child.setPlannedLength(result[22] != null ? (Float) result[22] : null);
			child.setPlannedNoOfPieces(toInt(result[23]));
			child.setPlannedWeight(result[24] != null ? (Float) result[24] : null);
			child.setPlannedWidth(result[25] != null ? (Float) result[25] : null);
			child.setAdditionalWeight( result[26] != null ? ((Number) result[26]).floatValue() : null);
			child.setClassificationName(result[27] != null ? (String) result[27] : null);
			child.setEndUserTagName(result[28] != null ? (String) result[28] : null);
			child.setStatusName(result[29] != null ? (String) result[29] : null);
			child.setProcessName(result[30] != null ? (String) result[30] : null);
			//child.setSoNo(result[31] != null ? (String) result[31] : null);

			if (inwardMap.get(parent.getInwardEntryId()) != null) {
				childList = inwardMap.get(parent.getInwardEntryId()).getInstruction();
				childList.add(child);
				parent.setInstruction(childList);
			} else {
				childList = new ArrayList<WIPChildListResponseDTO>();
				childList.add(child);
				parent.setInstruction(childList);
			}
			inwardMap.put(parent.getInwardEntryId(), parent);
		}
		List<WIPListResponseDTO> inwardList = new ArrayList<>(inwardMap.values());
		log.info("In wiplist === " + inwardIdList);
		log.info("wiplist timings ms: page={}, packets={}, wipQty={}, total={}", pageMs - startMs, packetsMs - pageMs,
				wipQtyMs - packetsMs,
				System.currentTimeMillis() - startMs);
		response.put("content", inwardList);
		response.put("currentPage", packetsList1.getNumber());
		response.put("totalItems", packetsList1.getTotalElements());
		response.put("totalPages", packetsList1.getTotalPages());
		return new ResponseEntity<Object>(response, HttpStatus.OK);
	}

	//  This is for WIP List
	@GetMapping({ "/wiplistold/{pageNo}/{pageSize}" })
	public ResponseEntity<Object> findAllWIPlistWithPagination(@PathVariable int pageNo, @PathVariable int pageSize,
			@RequestParam(required = false, name = "searchText") String searchText,
			@RequestParam(required = false, name = "partyId") String partyId) {

		Map<String, Object> response = new HashMap<>();
		Page<InwardEntry> pageResult = inwdEntrySvc.findAllWIPlistWithPagination(pageNo, pageSize, searchText, partyId);

		// fetch wipQty for all coils on this page in a single query
		List<String> coilNumbers = pageResult.stream().map(InwardEntry::getCoilNumber)
				.filter(Objects::nonNull).distinct().collect(Collectors.toList());
		Map<String, String> wipQtyMap = inwdEntrySvc.getWipQtyByCoilNumbers(coilNumbers);

		List<Object> inwardList = pageResult.stream().map(inw -> {
			InwardEntryResponseDto dto = InwardEntry.valueOfResponse(inw);
			String wipQty = wipQtyMap.get(inw.getCoilNumber());
			if (wipQty != null && !wipQty.trim().isEmpty()) {
				try {
					dto.setfQuantity(Float.parseFloat(wipQty.trim()));
				} catch (NumberFormatException e) {
					log.warn("Invalid wipQty '{}' for coil {}", wipQty, inw.getCoilNumber());
				}
			}
			return dto;
		}).collect(Collectors.toList());
		response.put("content", inwardList);
		response.put("currentPage", pageResult.getNumber());
		response.put("totalItems", pageResult.getTotalElements());
		response.put("totalPages", pageResult.getTotalPages());
		return new ResponseEntity<Object>(response, HttpStatus.OK);
	}
 
	@GetMapping({ "/pwr/list" })
	public ResponseEntity<Object> findAllEntriesPwr() {
		try {
			List<InwardEntry> inwardEntries = inwdEntrySvc.getAllEntriesPwr();
			return new ResponseEntity<Object>(
					inwardEntries.stream().map(inw -> InwardEntry.valueOfResponse(inw)).collect(Collectors.toList()),
					HttpStatus.OK);
		} catch (Exception e) {
			e.printStackTrace();
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@GetMapping({ "/getById/{inwardEntryId}" })
	public ResponseEntity<Object> getById(@PathVariable int inwardEntryId) {
		try {
			InwardEntry entry = this.inwdEntrySvc.getByEntryId(inwardEntryId);
			if (entry == null)
				throw new RuntimeException("Entry id not found - " + inwardEntryId);
			return new ResponseEntity<Object>(InwardEntry.valueOfResponse(entry), HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@GetMapping({ "/getByCoilId/{coilNumber}" })
	public ResponseEntity<Object> getById(@PathVariable String coilNumber) {
		try {
			InwardEntry entry = this.inwdEntrySvc.getByCoilNumber(coilNumber.replace("\n", ""));
			if (entry == null)
				throw new RuntimeException("Entry coilNumber id not found - " + coilNumber);
			return new ResponseEntity<Object>(InwardEntry.valueOfResponse(entry), HttpStatus.OK);
		} catch (Exception e) {
			e.printStackTrace();
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}
	
	@PostMapping({ "/getByCoilNo" })
	public ResponseEntity<Object> getById(@RequestBody InwardDto req) {
		try {
			InwardEntry entry = this.inwdEntrySvc.getByCoilNumber(req.getCoilNumber());
			if (entry == null)
				throw new RuntimeException("Entry coilNumber id not found - " + req.getCoilNumber());
			return new ResponseEntity<Object>(InwardEntry.valueOfResponse(entry), HttpStatus.OK);
		} catch (Exception e) {
			e.printStackTrace();
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@GetMapping({ "/getByPartyId/{partyId}" })
	public ResponseEntity<Object> getInwardEntriesByPartyId(@PathVariable int partyId) {
		try {
			ResponseEntity<Object> entry = this.inwdEntrySvc.getInwardEntriesByPartyId(partyId);
			return new ResponseEntity<Object>(entry, HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@DeleteMapping({ "/deleteById" })
	public ResponseEntity<Object> deleteById(@RequestParam int[] ids) {
		try {

			for (int id : ids) {

				InwardEntry entry = this.inwdEntrySvc.getByEntryId(id);
				System.out.println("entry " + entry);
				if (entry == null)
					throw new RuntimeException("InwardEntry id not found - " + id);
				this.inwdEntrySvc.deleteById(id);
				// this.inwdEntrySvc.deleteEntity(entry);
			}

			return new ResponseEntity<Object>("delete success!", HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@GetMapping({ "/isBatchNoPresent" })
	public ResponseEntity<Object> isBatchNoPresent(@RequestParam String batchNumber) {
		try {
			boolean isPresent = this.inwdEntrySvc.isBatchNoPresent(batchNumber);
			return new ResponseEntity<Object>(Boolean.valueOf(isPresent), HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@GetMapping({ "/isCoilPresent" })
	public ResponseEntity<Object> isCoilNumberPresent(@RequestParam String coilNumber) {
		try {
			boolean isPresent = this.inwdEntrySvc.isCoilNumberPresent(coilNumber);
			return new ResponseEntity<Object>(Boolean.valueOf(isPresent), HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@GetMapping({ "/isCustomerBatchIdPresent" })
	public ResponseEntity<Object> isCustomerBatchPresent(@RequestParam String customerBatchId) {
		try {
			boolean isPresent = this.inwdEntrySvc.isCustomerBatchIdPresent(customerBatchId);
			return new ResponseEntity<Object>(Boolean.valueOf(isPresent), HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@GetMapping({ "/getPlanPDFs/{inwardEntryId}" })
	public ResponseEntity<Object> getPlanPDFs(@PathVariable int inwardEntryId) {
		try {
			JSONObject entry = this.inwdEntrySvc.getPlanPDFs(inwardEntryId);
			if (entry == null)
				throw new RuntimeException("Entry id not found - " + inwardEntryId);
			return new ResponseEntity<Object>(entry, HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@PostMapping({ "/getLabels/{processType}/{inwardEntryId}" })
	public ResponseEntity<Object> getLabels(@PathVariable int inwardEntryId, @PathVariable String processType) {
		try {
			JSONObject entry = this.inwdEntrySvc.getLabels(inwardEntryId, processType);
			if (entry == null)
				throw new RuntimeException("Entry id not found - " + inwardEntryId);
			return new ResponseEntity<Object>(entry, HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@PostMapping({ "/getdcpdfs" })
	public ResponseEntity<Object> getdcpdf(@RequestBody DeliveryPDFRequestDTO req) {
		try {
			JSONObject entry = this.inwdEntrySvc.getdcpdf(req);
			if (entry == null)
				throw new RuntimeException("Entry id not found - ");
			return new ResponseEntity<Object>(entry, HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(e.getMessage(), HttpStatus.INTERNAL_SERVER_ERROR);
		}
	}

	@ExceptionHandler(BindException.class)
	public ResponseEntity<String> handleBindException(BindException ex) {
		String message = ex.getBindingResult().getFieldErrors().stream().findFirst().map(this::resolveFieldErrorMessage)
				.orElse("Invalid input");
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"" + message + "\"}", headers,
				HttpStatus.BAD_REQUEST);
	}

	private String resolveFieldErrorMessage(FieldError error) {
		// typeMismatch errors don't carry your custom @NotNull/@Pattern message,
		// so build a friendly one manually based on the field name
		if ("typeMismatch".equals(error.getCode())) {
			return error.getField() + " must be a valid number";
		}
		return error.getDefaultMessage();
	}

	// null-safe converters for native query columns (MySQL may return Integer/Long/BigInteger/Float/Double/BigDecimal)
	private static Integer toInt(Object v) {
		return v != null ? ((Number) v).intValue() : null;
	}

	private static Float toFloat(Object v) {
		return v != null ? ((Number) v).floatValue() : null;
	}

	private static String toStr(Object v) {
		return v != null ? v.toString() : null;
	}

	// BIT(1) may come back as Boolean, Number or byte[] depending on the driver; null -> false
	private static Boolean toBool(Object v) {
		if (v == null) {
			return false;
		}
		if (v instanceof Boolean) {
			return (Boolean) v;
		}
		if (v instanceof Number) {
			return ((Number) v).intValue() != 0;
		}
		if (v instanceof byte[]) {
			byte[] b = (byte[]) v;
			return b.length > 0 && b[0] != 0;
		}
		return Boolean.parseBoolean(v.toString()) || "1".equals(v.toString());
	}

	private static java.math.BigDecimal toThreeDecimals(Object value) {
		if (value == null) {
			return java.math.BigDecimal.ZERO.setScale(3);
		}
		return new java.math.BigDecimal(value.toString())
				.divide(java.math.BigDecimal.valueOf(1000))
				.setScale(3, java.math.RoundingMode.HALF_UP);
	}

}
