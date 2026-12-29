package com.steel.product.jswone.service;

import java.io.File;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StringUtils;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.steel.product.application.dao.DeliveryDetailsRepository;
import com.steel.product.application.dao.InstructionRepository;
import com.steel.product.application.dao.InwardEntryRepository;
import com.steel.product.application.dto.delivery.DeliveryDto;
import com.steel.product.application.dto.quality.ListPageSearchRequest;
import com.steel.product.application.dto.salesorder.InventoryAdjustmentStatusUpdate;
import com.steel.product.application.dto.salesorder.SalesOrderListDTO;
import com.steel.product.application.entity.DeliveryDetails;
import com.steel.product.application.service.AWSS3Service;
import com.steel.product.application.util.CommonUtil;
import com.steel.product.jswone.entity.JswoneAuditTrailEntity;
import com.steel.product.jswone.entity.MaterialMasterFileDataEntity;
import com.steel.product.jswone.entity.MaterialMasterJswEntity;
import com.steel.product.jswone.entity.POReceiveDetailsEntity;
import com.steel.product.jswone.entity.POWiseMmidDetailsEntity;
import com.steel.product.jswone.entity.SOReceiveDetailsEntity;
import com.steel.product.jswone.entity.WarehouseMasterJswEntity;
import com.steel.product.jswone.repository.JswoneAuditTrailRepository;
import com.steel.product.jswone.repository.MaterialMasterFiledataRepository;
import com.steel.product.jswone.repository.MaterialMasterJswRepository;
import com.steel.product.jswone.repository.POReceiveDetailsRepository;
import com.steel.product.jswone.repository.POWiseMmidDetailsRepository;
import com.steel.product.jswone.repository.SOReceiveDetailsRepository;
import com.steel.product.jswone.repository.SalesOrderAllocationJswRepository;
import com.steel.product.jswone.repository.WarehouseMasterRepository;
import com.steel.product.jswone.request.ApiResponse;
import com.steel.product.jswone.request.MMIDReceiveMainRequest;
import com.steel.product.jswone.request.MaterialMasterFileDataDTO;
import com.steel.product.jswone.request.POSOIntegrationRequest;
import com.steel.product.jswone.response.DC_InventoryAdjustmentLineItem;
import com.steel.product.jswone.response.DC_InventoryAdjustmentMainRequest;
import com.steel.product.jswone.response.DC_InventoryLineItem;
import com.steel.product.jswone.response.FG_InventoryAdjustmentMainRequest;
import com.steel.product.jswone.response.FromSku;
import com.steel.product.jswone.response.InventoryAdjustmentBatch;
import com.steel.product.jswone.response.InventoryAdjustmentResponse;
import com.steel.product.jswone.response.PODetailsLineItemResponse;
import com.steel.product.jswone.response.PODetailsMainResponse;
import com.steel.product.jswone.response.POInvoiceListChildResponse;
import com.steel.product.jswone.response.POInvoiceListResponse;
import com.steel.product.jswone.response.POWiseInwardListMainResponse;
import com.steel.product.jswone.response.POWiseInwardListResponse;
import com.steel.product.jswone.response.PoGrnCustomType;
import com.steel.product.jswone.response.PoGrnLineItem;
import com.steel.product.jswone.response.PoGrnLineItemBatches;
import com.steel.product.jswone.response.PoGrnMainRequest;
import com.steel.product.jswone.response.PoGrnMainResponse;
import com.steel.product.jswone.response.PtQuantity;
import com.steel.product.jswone.response.ToSku;
import com.steel.product.jswone.response.WarehouseReassignmentLineItemsDto;
import com.steel.product.jswone.response.WarehouseReassignmentMainRequest;

import lombok.extern.log4j.Log4j2;

@Service
@Log4j2
public class JSWIntegrationServiceImpl implements JSWIntegrationService {

	@Autowired
	private POReceiveDetailsRepository poReceiveDetailsRepository;
	
	@Autowired
	private JswoneAuditTrailRepository jswoneAuditTrailRepository;

	@Autowired
	private SOReceiveDetailsRepository soReceiveDetailsRepository;

	@Autowired
	private WarehouseMasterRepository warehouseMasterRepository;

	@Autowired
	private MaterialMasterFiledataRepository repository;

	@Autowired
	private MaterialMasterJswRepository materialMasterRepository;

	@Autowired
	private MaterialUploadService materialUploadService;

	@Autowired
	private ObjectMapper objectMapper;

	@Autowired
	private POWiseMmidDetailsRepository powseMmidDetailsRepository;

	@Autowired
	private InwardEntryRepository inwardEntryRepository;

	@Autowired
	private DeliveryDetailsRepository deliveryDetailsRepository;

	@Autowired
	private InstructionRepository instructionRepository;

	@Autowired
	private SalesOrderAllocationJswRepository sollocationJswRepository;
	
	@Autowired
	CommonUtil commonUtil;

	@Autowired
	AWSS3Service awsS3Service;

	@Value("${email.gcpreportspath}")
	private String gcpReportsPath;
	
	@Override
	public ResponseEntity<Object> poReceive(POSOIntegrationRequest request) {
		log.info("******JSWIntegrationServiceImpl.poReceive*****");
		POReceiveDetailsEntity entity = new POReceiveDetailsEntity();
		HttpHeaders headers = new HttpHeaders();
		headers.set("Content-Type", "application/json");
		log.info("obj.getReqObj() == " + request);
		String message = "PO details saved successfully";
		List<String> errorList = new ArrayList<>();
		try {
			if (!(request.getPoReference() != null && request.getPoReference().length() > 0)) {
				errorList.add("PoReference");
			}
			if (request.getWarehouseId() != null && request.getWarehouseId().length() > 0) {
				List<WarehouseMasterJswEntity> duplentity = warehouseMasterRepository
						.findByWareHouseId(request.getWarehouseId());
				if (!(duplentity != null && duplentity.size() > 0)) {
					errorList.add("WarehouseId details not available");
				}
			} else {
				errorList.add("WarehouseId");
			}
			if (!(request.getStatus() != null && request.getStatus().length() > 0)) {
				errorList.add("Status");
			}
			if (!(request.getPoId() != null && request.getPoId().length() > 0)) {
				errorList.add("PoId");
			}
			if (errorList != null && errorList.size() > 0) {
				return new ResponseEntity<Object>(
						"{\"code\": \"6024\",\"message\":\" Invalid Params\", \"error_info\":\""
								+ String.join(", ", errorList) + "\"}",
						headers, HttpStatus.BAD_REQUEST);
			}

			POReceiveDetailsEntity duplentity = poReceiveDetailsRepository.findByPoReference(request.getPoReference());
			if (duplentity != null && duplentity.getId() > 0) {
				entity.setId(duplentity.getId());
				message = "PO details updated successfully";
				entity.setUpdatedOn(new Date());
				entity.setCreatedOn(duplentity.getCreatedOn());
			} else {
				entity.setCreatedOn(new Date());
			}
			entity.setPoReference(request.getPoReference());
			entity.setWarehouseId(request.getWarehouseId());
			entity.setPoId(request.getPoId());
			entity.setPoStatus(request.getStatus());
			entity.setIpAddress(request.getIpAddress());
			entity = poReceiveDetailsRepository.save(entity);
			return new ResponseEntity<Object>(
					"{\"code\": \"0\",\"message\":\"" + message + "\", \"referenceNo\":\"" + entity.getId() + "\"}",
					headers, HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(
					"{\"status\": \"fail\",\"message\":\"" + e.getMessage() + "\", \"referenceNo\":\"\"}",
					HttpStatus.BAD_REQUEST);
		}
	}

	@Override
	public ResponseEntity<Object> soReceive(POSOIntegrationRequest request) {
		log.info("******JSWIntegrationServiceImpl.soReceive*****");
		SOReceiveDetailsEntity entity = new SOReceiveDetailsEntity();
		HttpHeaders headers = new HttpHeaders();
		headers.set("Content-Type", "application/json");
		log.info("obj.getReqObj() == " + request);
		String message = "SO details received successfully";
		List<String> errorList = new ArrayList<>();
		try {
			if (!(request.getSoNo() != null && request.getSoNo().length() > 0)) {
				errorList.add("SoNo");
			}
			if (request.getWarehouseId() != null && request.getWarehouseId().length() > 0) {
				List<WarehouseMasterJswEntity> duplentity = warehouseMasterRepository
						.findByWareHouseId(request.getWarehouseId());
				if (!(duplentity != null && duplentity.size() > 0)) {
					errorList.add("WarehouseId details not available");
				}
			} else {
				errorList.add("WarehouseId");
			}
			if (!(request.getStatus() != null && request.getStatus().length() > 0)) {
				errorList.add("Status");
			}
			if (!(request.getSoId() != null && request.getSoId().length() > 0)) {
				errorList.add("SoId");
			}
			if (errorList != null && errorList.size() > 0) {
				return new ResponseEntity<Object>(
						"{\"code\": \"6024\",\"message\":\" Invalid Params\", \"error_info\":\""
								+ String.join(", ", errorList) + "\"}",
						headers, HttpStatus.BAD_REQUEST);
			}

			SOReceiveDetailsEntity duplentity = soReceiveDetailsRepository.findBySoNo(request.getPoReference());
			if (duplentity != null && duplentity.getId() > 0) {
				entity.setId(duplentity.getId());
				message = "SO details received successfully";
				entity.setUpdatedOn(new Date());
				entity.setCreatedOn(duplentity.getCreatedOn());
			} else {
				entity.setCreatedOn(new Date());
			}
			entity.setSoNo(request.getSoNo());
			entity.setWarehouseId(request.getWarehouseId());
			entity.setSoId(request.getSoId());
			entity.setSoStatus(request.getStatus());
			entity.setIpAddress(request.getIpAddress());
			entity = soReceiveDetailsRepository.save(entity);
			return new ResponseEntity<Object>(
					"{\"code\": \"0\",\"message\":\"" + message + "\", \"referenceNo\":\"" + entity.getId() + "\"}",
					headers, HttpStatus.OK);
		} catch (Exception e) {
			return new ResponseEntity<Object>(
					"{\"status\": \"fail\",\"message\":\"" + e.getMessage() + "\", \"referenceNo\":\"\"}",
					HttpStatus.BAD_REQUEST);
		}
	}

	/** Optional MMID sizes can arrive as "-" or other text: store 0 instead of failing the whole request. */
	private static BigDecimal mmidDecimal(String field, String value) {
		if (value == null || value.trim().isEmpty()) {
			return BigDecimal.ZERO;
		}
		try {
			return new BigDecimal(value.trim());
		} catch (NumberFormatException e) {
			log.info("MMID " + field + " is not a number, saving 0: " + value);
			return BigDecimal.ZERO;
		}
	}

	@Override
	@Transactional
	public ResponseEntity<Object> mmidreceive(MMIDReceiveMainRequest request) {

		log.info("******JSWIntegrationServiceImpl.mmidreceive*****");
		String message = "MMID details saved successfully.";
		JswoneAuditTrailEntity audit = new JswoneAuditTrailEntity();
		ResponseEntity<Object> finalResponse = null;
		try {
			// ----------------------- AUDIT INIT -----------------------
			audit.setProcessType("MMID_RECEIVE");
			audit.setCreatedOn(new Date());
			audit.setRequestUrl("/xternal/mmidreceive");
			if (request != null && request.getData() != null) {
				audit.setPoId(request.getData().getMmid());
			}

			String jsonReq = objectMapper.writeValueAsString(request);
			audit.setRequestObj(jsonReq);
			log.info("full req is : " + jsonReq);

			MaterialMasterJswEntity destEntity = new MaterialMasterJswEntity();
			if (request.getData().getMmid() != null && request.getData().getMmid().length() > 0) {

				MaterialMasterFileDataDTO dummy = new MaterialMasterFileDataDTO();
				dummy.setMmId(request.getData().getMmid());
				dummy.setMmDescription(request.getData().getVariant().getMaterial_info());
				dummy.setCategory(request.getData().getCategory().getMaster_category());
				dummy.setSubcategory(request.getData().getCategory().getSub_category());
				dummy.setBrand(request.getData().getProduct().getBrand());
				dummy.setLeafcategory(request.getData().getCategory().getLeaf_category());
				dummy.setForm(request.getData().getCategory().getForm());
				dummy.setProducttype(request.getData().getCategory().getProduct_type());
				dummy.setGrade(request.getData().getProduct().getGrade());
				dummy.setSubgrade(request.getData().getProduct().getSub_grade());
				dummy.setThickness(request.getData().getVariant().getThickness());
				dummy.setDepth(request.getData().getVariant().getDepth());
				dummy.setWidth(request.getData().getVariant().getWidth());
				dummy.setLength(request.getData().getVariant().getLength());
				dummy.setCoatingtype(request.getData().getVariant().getCoating_grade_gsm());
				dummy.setUom(request.getData().getCategory().getUom().get(0).getName());
				dummy.setHsn(request.getData().getVariant().getHsn());
				dummy.setVariantKey(request.getData().getVariant().getVariant_key());
				dummy.setTax(request.getData().getVariant().getTax());
				dummy.setSurfacetype(request.getData().getProduct().getSurface_condition());
				dummy.setDiameter(request.getData().getVariant().getDiameter());
				dummy.setODiameter(request.getData().getVariant().getOutside_diameter());
				dummy.setNb(request.getData().getVariant().getNominal_bore());
				dummy.setSpangletype(request.getData().getVariant().getSpangle_type());
				dummy.setColour(request.getData().getVariant().getColour());
				MaterialMasterFileDataEntity sourceEntity = new MaterialMasterFileDataEntity();
				BeanUtils.copyProperties(dummy, sourceEntity);
				sourceEntity.setFilename("mmidreceive API");
				sourceEntity.setCreatedOn(new Date());
				sourceEntity.setMmidStatus(request.getData().getVariant().getStatus());

				MaterialMasterFileDataEntity dummyEntity = repository.findFirstByMmId(sourceEntity.getMmId());
				if (dummyEntity != null && dummyEntity.getMateraiId() > 0) {
					sourceEntity.setMateraiId(dummyEntity.getMateraiId());
				}
				repository.save(sourceEntity);
				log.info("MMID saved into jsw_material_file_data table ");

				BeanUtils.copyProperties(sourceEntity, destEntity);
				MaterialMasterJswEntity oldEntity = materialMasterRepository.findFirstByMmId(sourceEntity.getMmId());

				if (oldEntity != null && oldEntity.getMaterialId() > 0) {
					destEntity.setMaterialId(oldEntity.getMaterialId());
					message = "MMID details updated successfully.";
				}
				if (sourceEntity.getLength() != null && sourceEntity.getLength().length() > 0) {
					destEntity.setLength(new BigDecimal(sourceEntity.getLength()));
				} else {
					destEntity.setLength(BigDecimal.ZERO);
				}
				if (sourceEntity.getWidth() != null && sourceEntity.getWidth().length() > 0) {
					destEntity.setWidth(new BigDecimal(sourceEntity.getWidth()));
				} else {
					destEntity.setWidth(BigDecimal.ZERO);
				}
				if (sourceEntity.getThickness() != null && sourceEntity.getThickness().length() > 0) {
					destEntity.setThickness(new BigDecimal(sourceEntity.getThickness()));
				} else {
					destEntity.setThickness(BigDecimal.ZERO);
				}
				destEntity.setDiameter(mmidDecimal("diameter", sourceEntity.getDiameter()));
				destEntity.setODiameter(mmidDecimal("outside_diameter", sourceEntity.getODiameter()));
				// property names differ (spangletype / spangleType), so copyProperties skips it
				destEntity.setSpangleType(sourceEntity.getSpangletype());
				destEntity.setNb(mmidDecimal("nominal_bore", sourceEntity.getNb()));
				if (sourceEntity.getIDiameter() != null && sourceEntity.getIDiameter().length() > 0) {
					destEntity.setIDiameter(new BigDecimal(sourceEntity.getIDiameter()));
				} else {
					destEntity.setIDiameter(BigDecimal.ZERO);
				}

				if (!(sourceEntity.getBrand() != null && sourceEntity.getBrand().length() > 0)) {
					sourceEntity.setBrand("UnBrand");
				}
				// Brand Master
				destEntity.setCategoryId(materialUploadService.setCategoryMaster(sourceEntity.getCategory()));
				destEntity.setSubcategoryId(materialUploadService.setSubCategoryMaster(sourceEntity.getSubcategory(),
						destEntity.getCategoryId()));
				destEntity.setLeafcategoryId(materialUploadService.setLeafCategoryMaster(sourceEntity.getLeafcategory(),
						destEntity.getSubcategoryId()));
				destEntity.setBrandId(materialUploadService.setBrandNameMaster(sourceEntity.getBrand(),
						destEntity.getLeafcategoryId()));
				// Product Master
				destEntity.setProducttypeId(
						materialUploadService.setProductMaster(sourceEntity.getProducttype(), destEntity));
				destEntity.setGradeId(
						materialUploadService.setGradeMaster(sourceEntity.getGrade(), destEntity.getProducttypeId()));
				destEntity.setSubgradeId(
						materialUploadService.setSubGradeMaster(sourceEntity.getSubgrade(), destEntity.getGradeId()));
				destEntity.setCoatingtypeId(materialUploadService.setCoatingtypeMaster(sourceEntity.getCoatingtype(),
						destEntity.getProducttypeId()));
				destEntity.setSurfacetypeId(materialUploadService.setSurfacetypeMaster(sourceEntity.getSurfacetype(),
						destEntity.getProducttypeId()));
				destEntity.setUomId(
						materialUploadService.setUomMaster(sourceEntity.getUom(), destEntity.getProducttypeId()));
				destEntity.setFormId(
						materialUploadService.setFormMaster(sourceEntity.getForm(), destEntity.getProducttypeId()));
				try {
					destEntity = materialMasterRepository.save(destEntity);
				} catch (Exception e) {
					log.info("error while save --  " + e.getMessage());
				}
			} else {
				finalResponse = new ResponseEntity<Object>("{\"code\": \"6024\", \"message\": \"Please enter valid MMID\"}",
						new HttpHeaders(), HttpStatus.BAD_REQUEST);
				audit.setStatusCode("400");
				audit.setSourceRespone((String) finalResponse.getBody());
				audit.setDestinationResponse("");
				jswoneAuditTrailRepository.save(audit);
				return finalResponse;
			}

			HttpHeaders headers = new HttpHeaders();
			headers.add("Content-Type", "application/json");
			String json = objectMapper.writeValueAsString(destEntity);
			ApiResponse response = new ApiResponse("0", message, objectMapper.readValue(json, Map.class));
			finalResponse = new ResponseEntity<Object>(response, HttpStatus.OK);
			audit.setStatusCode("200");
			audit.setSourceRespone(objectMapper.writeValueAsString(response));
			audit.setDestinationResponse("");
			jswoneAuditTrailRepository.save(audit);
			return finalResponse;
		} catch (Exception e) {
			// e.printStackTrace();
			log.info("Error in mmidreceive == " + e.getMessage());
			finalResponse = new ResponseEntity<Object>("{\"code\": \"404\", \"message\": \"Failed to save the MMID details\"}",
					new HttpHeaders(), HttpStatus.INTERNAL_SERVER_ERROR);
			try {
				audit.setStatusCode("500");
				audit.setDestinationResponse(e.getMessage());
				audit.setSourceRespone((String) finalResponse.getBody());
				jswoneAuditTrailRepository.save(audit);
			} catch (Exception saveEx) {
				log.error("MMID_RECEIVE audit save failed", saveEx);
			}
			return finalResponse;
		}
	}

	@Override
	public List<Object[]> locationwisePOList(POSOIntegrationRequest request) {
		List<Object[]> locationwisePOList = poReceiveDetailsRepository.locationwisePOList(request.getLocationId());
		return locationwisePOList;
	}

	@Override
	public List<Object[]> locationwiseSOList(POSOIntegrationRequest request) {
		List<Object[]> locationwisePOList = soReceiveDetailsRepository.locationwiseSOList(request.getLocationId());
		return locationwisePOList;
	}

	@Override
	public PODetailsMainResponse podetails(POSOIntegrationRequest requ) {
		PODetailsMainResponse response = new PODetailsMainResponse();
		JswoneAuditTrailEntity kk =new JswoneAuditTrailEntity();
		ObjectMapper mapper = new ObjectMapper();
		try {
			RestTemplate restTemplate = new RestTemplate();
			Map<String, String> propertyMap = commonUtil.getAllProperties();

			kk.setPoId(requ.getPoId());
			HttpHeaders headers = new HttpHeaders();
			headers.set("Content-Type", "application/json");
			headers.set("Authorization", propertyMap.get("podetails_Authorization"));
			HttpEntity<String> request = new HttpEntity<>("{}", headers);
			String url = propertyMap.get("podetails_url") + "?purchaseorder_id=" + requ.getPoId();
			log.info("request is  == " + request + ", url - " + url);
			kk.setRequestObj("");
			kk.setProcessType("PO_DETAILS");
			kk.setRequestUrl(url);
			ResponseEntity<String> res = restTemplate.exchange(url, HttpMethod.GET, request, String.class);
			log.info("response is == " + res);
			kk.setDestinationResponse(res.getBody().toString());
			if (res.getBody() != null) {
				ObjectMapper om = new ObjectMapper();
				om.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
				response = om.readValue(res.getBody().toString(), PODetailsMainResponse.class);
			}
			if (response != null && response.getPurchaseorder() != null && response.getPurchaseorder().getLine_items() != null) {
				createPODetails(response);
				response.setCode("0");
				response.setMessage("Success");
				kk.setStatusCode("200");
			} else {
				response.setCode("1002");
				response.setMessage("Resource does not exist.");
			}
			jswoneAuditTrailRepository.save(kk);
		} catch (HttpClientErrorException | HttpServerErrorException ex) {
			String error = ex.getResponseBodyAsString();
			kk.setDestinationResponse( error);
			try {
				JsonNode outer = mapper.readTree(error);
				String outerMessage = outer.path("message").asText();
				int start = outerMessage.indexOf("{");
				int end = outerMessage.lastIndexOf("}");
				if (start != -1 && end != -1 && end > start) {
					String innerJson = outerMessage.substring(start, end + 1);
					// Parse the inner JSON
					JsonNode inner = mapper.readTree(innerJson);
					String code = inner.path("code").asText();
					String message = inner.path("message").asText();
					response.setCode(code);
					response.setMessage(message);
					kk.setSourceRespone( mapper.writeValueAsString(response));
				} else {
					log.info("No inner JSON found in message");
				}
			} catch (Exception w) {
				
			}
			kk.setStatusCode("" + ex.getStatusCode().value());
		} catch (Exception e) {
			log.info("Error response is == " + e.getMessage());
            kk.setDestinationResponse( e.getMessage());
			if (e.getMessage().contains("404")) {
				kk.setStatusCode("404");
				response.setCode("1002");
				response.setMessage("Resource does not exist.");
			}
			if (e.getMessage().contains("400")) {
				kk.setStatusCode("400");
				response.setCode("4198");
				response.setMessage("Invalid Params");
			}
			if (e.getMessage().contains("401")) {
				kk.setStatusCode("401");
				response.setCode("57");
				response.setMessage("You are not authorized to perform this operation");
			}
			if (e.getMessage().contains("500")) {
				kk.setStatusCode(""+500);
				response.setCode("57");
				response.setMessage("JSW Connector API Not Working, Please Contact JSW Admin Team ");
			}
		}
		try {
			kk.setSourceRespone( mapper.writeValueAsString(response));
		} catch (Exception e) {
			kk.setStatusCode(""+500);
			response.setCode("57");
			response.setMessage("JSW Connector API Not Working, Please Contact JSW Admin Team ");
		}
		jswoneAuditTrailRepository.save(kk);
		return response;
	}

	private void createPODetails(PODetailsMainResponse resp) {

		List<String> locationwisePOList = new ArrayList<String>();
		ObjectMapper mapper = new ObjectMapper();

		if (resp != null && resp.getPurchaseorder() != null) {
			for (PODetailsLineItemResponse result1 : resp.getPurchaseorder().getLine_items()) {
				locationwisePOList.add(result1.getSku());
				POWiseMmidDetailsEntity kk = new POWiseMmidDetailsEntity();
				kk.setMmId(result1.getSku());
				kk.setPoId(resp.getPurchaseorder().getPurchaseorder_id());
				kk.setPoReference(resp.getPurchaseorder().getPurchaseorder_number());
				String jsonString = "";
				try {
					jsonString = mapper.writeValueAsString(result1);
					kk.setMmidDetailsObject(jsonString);
				} catch (JsonProcessingException e) {
				}

				log.info("Hi lineItem == " + jsonString);
				if (result1.getSku() != null) {
					POWiseMmidDetailsEntity existingEntity = powseMmidDetailsRepository.findByMmIdAndPoId(result1.getSku(), resp.getPurchaseorder().getPurchaseorder_id());
					if (existingEntity != null && existingEntity.getId() > 0) {
						kk.setId(existingEntity.getId());
						kk.setCreatedOn(existingEntity.getCreatedOn());
						kk.setUpdatedOn(new Date());
					} else {
						kk.setCreatedOn(new Date());
						kk.setUpdatedOn(new Date());
					}
				}
				powseMmidDetailsRepository.save(kk);
			}
		}
	}

	@Override
	public PoGrnMainResponse postgrn(POSOIntegrationRequest req) {
		PoGrnMainResponse response = new PoGrnMainResponse();
		ResponseEntity<String> res = null;
		JswoneAuditTrailEntity kk =new JswoneAuditTrailEntity();
		ObjectMapper mapper = new ObjectMapper();
		String billId="";
		try {
			RestTemplate restTemplate = new RestTemplate();
			Map<String, String> propertyMap = commonUtil.getAllProperties();
			kk.setPoInvoiceNo(req.getPoInvoiceNo());
			kk.setProcessType("GRN_POST");
			HttpHeaders headers = new HttpHeaders();
			headers.set("Content-Type", "application/json");
			headers.set(propertyMap.get("post_grn_headerkey"), propertyMap.get("post_grn_headervalue"));
			PoGrnMainRequest postGRN = prepareGRNRequest(req.getPoInvoiceNo());
			String postGRNReq = objectMapper.writeValueAsString(postGRN);
			kk.setRequestObj(postGRNReq );
			HttpEntity<String> request = new HttpEntity<>(postGRNReq, headers);
			String url = propertyMap.get("post_grn_url");
			kk.setRequestUrl(url);
			log.info("url  is  == " + url + ", postGRNReq - " + request);
			res = restTemplate.exchange(url, HttpMethod.POST, request, String.class);
			log.info("response is == " + res);
			if (res.getBody() != null) {
				mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
				response = mapper.readValue(res.getBody().toString(), PoGrnMainResponse.class);
				if (response != null && response.getBill() != null && response.getBill().getBill_id() != null) {
					kk.setBillid(response.getBill().getBill_id());
					billId = response.getBill().getBill_id();
					req.setBillId(billId);
				}

				try {
					JsonNode root = mapper.readTree(res.getBody().toString());
					JsonNode bill = root.path("bill");
					JsonNode lineItems = bill.path("line_items");

					if (lineItems.isArray()) {
						for (JsonNode lineItem : lineItems) {
							JsonNode batches = lineItem.path("batches");
							if (batches.isArray()) {
								for (JsonNode batch : batches) {
									String batchId = batch.path("batch_id").asText(null);
									String coilNumber = batch.path("batch_number").asText(null);
									log.info("Batch ID: " + batchId+", Coil Number: " + coilNumber);
									inwardEntryRepository.updateBatchIdByPoInvNo(req.getPoInvoiceNo(), coilNumber, batchId);
								}
							}
						}
					}
				} catch (Exception e) {
				}
			}
			
			kk.setDestinationResponse(res.getBody().toString());
			jswoneAuditTrailRepository.save(kk);
			if (response != null && "0".equals( response.getCode()) ) {
				inwardEntryRepository.updateZohoSyncStatusByPoInvNo(req.getPoInvoiceNo(), "SUCCESS", billId);
				kk.setStatusCode(""+res.getStatusCode());
				response.setCode("0");
				response.setMessage( response.getMessage());
			} else {
				kk.setStatusCode(""+res.getStatusCode());
				response.setCode( response.getCode());
				response.setMessage( response.getMessage());
			}
			kk.setSourceRespone( mapper.writeValueAsString(response));
			inwardEntryRepository.updateZohoSyncRemarks(req.getPoInvoiceNo(), response.getMessage(), billId);
		} catch (HttpClientErrorException | HttpServerErrorException ex) {
			String error = ex.getResponseBodyAsString();
			kk.setStatusCode("" + ex.getStatusCode().value());
			kk.setDestinationResponse( error);
			try {
				JsonNode outer = mapper.readTree(error);
				String outerMessage = outer.path("message").asText();
				int start = outerMessage.indexOf("{");
				int end = outerMessage.lastIndexOf("}");
				if (start != -1 && end != -1 && end > start) {
					String innerJson = outerMessage.substring(start, end + 1);
					// Parse the inner JSON
					JsonNode inner = mapper.readTree(innerJson);
					String code = inner.path("code").asText();
					String message = inner.path("message").asText();
					response.setCode(code);
					response.setMessage(message);
					kk.setSourceRespone( mapper.writeValueAsString(response));
					inwardEntryRepository.updateZohoSyncRemarks(req.getPoInvoiceNo(), outerMessage, billId);
				} else {
					log.info("No inner JSON found in message");
				}
			} catch (Exception w) {
				
			}
		} catch (Exception e) {
            kk.setDestinationResponse( e.getMessage());
			if (e.getMessage().contains("404")) {
				kk.setStatusCode("404");
				response.setCode("1002");
				response.setMessage("Resource does not exist.");
			}
			if (e.getMessage().contains("400")) {
				kk.setStatusCode("400");
				response.setCode("4198");
				response.setMessage("Invalid Params");
			}
			if (e.getMessage().contains("401")) {
				kk.setStatusCode("401");
				response.setCode("57");
				response.setMessage("You are not authorized to perform this operation");
			}
			if (e.getMessage().contains("500")) {
				kk.setStatusCode("400");
				response.setCode("57");
				response.setMessage("JSW Connector API Not Working, Please Contact JSW Admin Team ");
			}
		}
		try {
			response.setUploadDocStatus("Document upload Failed");
			kk.setSourceRespone( mapper.writeValueAsString(response));
		} catch (Exception e) {
			kk.setStatusCode(""+500);
			response.setCode("57");
			response.setMessage("JSW Connector API Not Working, Please Contact JSW Admin Team ");
		}
 		if (billId != null && billId.length() > 0) {
			PODetailsMainResponse uploadDocStatusResponse = uploadDocument(req);
			if (uploadDocStatusResponse != null && "0".equals( uploadDocStatusResponse.getCode()) ) {
				response.setUploadDocStatus("Document uploaded successfully");
			}
		}
		try {
			kk.setSourceRespone( mapper.writeValueAsString(response));
			jswoneAuditTrailRepository.save(kk);
		} catch (JsonProcessingException e) {
		}
		return response;
	}

	private PoGrnMainRequest prepareGRNRequest(String poId) {
		PoGrnMainRequest req = new PoGrnMainRequest();
		List<PoGrnCustomType> customTypeList = new ArrayList<>();
		List<PoGrnLineItem> line_items = new ArrayList<>();

		List<Object[]> poDetails = powseMmidDetailsRepository.getInwardDetailsByPoId(poId);
		BigDecimal totalValueofgods = new BigDecimal("0.00"); 
		for (Object[] result : poDetails) {
			String po_reference = (result[0] != null ? result[0].toString() : null);
			String mmid_details_object = (result[1] != null ? result[1].toString() : null);
			String poinvno = (result[2] != null ? result[2].toString() : null);
			String coilNumber = ""; 
			String postdate = (result[3] != null ? result[3].toString() : null);
			BigDecimal fquantity = (result[4] != null ? new BigDecimal(result[4].toString()) : null);
			BigDecimal valueofgods = (result[5] != null ? new BigDecimal(result[5].toString()) : null);
			totalValueofgods=totalValueofgods.add(valueofgods);
			PODetailsLineItemResponse lineItems = new PODetailsLineItemResponse();
			try {
				lineItems = objectMapper.readValue(mmid_details_object, PODetailsLineItemResponse.class);
			} catch (Exception e) {
				e.printStackTrace();
			}
			req.setPo_number(po_reference);
			req.setBill_number(poinvno);
			req.setReference_number(po_reference);
			req.setDate(postdate);

			BigDecimal availQty = lineItems.getQuantity().subtract(lineItems.getQuantity_billed());
			BigDecimal extraQty = new BigDecimal("0.00");
			if (fquantity.compareTo(availQty) > 0) {
				extraQty = fquantity.subtract(availQty);
				fquantity = availQty;
			}
			PoGrnLineItem lineItem = new PoGrnLineItem();
			lineItem.setItem_id(lineItems.getItem_id());
			lineItem.setPurchase_order_line_item_id(lineItems.getLine_item_id());
			lineItem.setSku(lineItems.getSku());
			lineItem.setRate(lineItems.getRate());
			lineItem.setQuantity(fquantity);
			lineItem.setHsn_or_sac(lineItems.getHsn_or_sac());
			lineItem.setTax_id(lineItems.getTax_id());
			
			List<Object[]> poDetails1 = powseMmidDetailsRepository.getInwardDetailsByPoIdBatch(poId, lineItems.getSku());
			int coilCount = poDetails1.size();
			int counter=0;
			List<PoGrnLineItemBatches> batchesList = new ArrayList<>();
			for (Object[] resultbatch : poDetails1) {
				counter++;
				coilNumber = (resultbatch[0] != null ? resultbatch[0].toString() : null);
				BigDecimal fquantitycoil = (resultbatch[1] != null ? new BigDecimal(resultbatch[1].toString()) : null);
				
				PoGrnLineItemBatches batchObj = new PoGrnLineItemBatches();
				batchObj.setBatch_number(coilNumber);
				if (counter == coilCount) {
					batchObj.setIn_quantity(fquantitycoil.subtract(extraQty));
				} else {
					batchObj.setIn_quantity(fquantitycoil);
				}
				if(batchObj.getIn_quantity()!=null && batchObj.getIn_quantity().compareTo(BigDecimal.ZERO) > 0 ) {
					batchesList.add(batchObj);
				}
			}
			lineItem.setBatches(batchesList);
			line_items.add(lineItem);

			if (extraQty.compareTo(BigDecimal.ZERO) > 0) {
				List<PoGrnLineItemBatches> batches_pt = new ArrayList<>();
				PoGrnLineItem lineItem_pt = new PoGrnLineItem();
				lineItem_pt.setItem_id(lineItems.getItem_id());
				lineItem_pt.setPurchase_order_line_item_id(lineItems.getLine_item_id());
				lineItem_pt.setSku(lineItems.getSku());
				lineItem_pt.setRate(lineItems.getRate());
				lineItem_pt.setQuantity(extraQty);
				lineItem_pt.setHsn_or_sac(lineItems.getHsn_or_sac());
				lineItem_pt.setTax_id(lineItems.getTax_id());
				PoGrnLineItemBatches batchObj_pt = new PoGrnLineItemBatches();
				batchObj_pt.setBatch_number(coilNumber);
				batchObj_pt.setIn_quantity(extraQty);
				batches_pt.add(batchObj_pt);
				lineItem_pt.setBatches(batches_pt);
				line_items.add(lineItem_pt);
			}
		}
		req.setLine_items(line_items);

		PoGrnCustomType customParam = new PoGrnCustomType();
		customParam.setApi_name("cf_refrence_no");
		customParam.setLabel("Refrence No");
		customParam.setData_type("Text Box (Single Line)");
		customParam.setValue("");
		customTypeList.add(customParam);

		PoGrnCustomType customParam2 = new PoGrnCustomType();
		customParam2.setApi_name("cf_total_value_of_goods");
		customParam2.setLabel("Total Value Of Goods");
		customParam2.setData_type("Text Box (Single Line)");
		customParam2.setValue(totalValueofgods.toString());
		customTypeList.add(customParam2);
		req.setCustom_fields(customTypeList);
		return req;
	}
	
	@Override
	public Map<String, Object> poWiseInwardList(POSOIntegrationRequest request) {
		List<POWiseInwardListResponse> inwardList = new ArrayList<>();
		POWiseInwardListMainResponse mainReq = new POWiseInwardListMainResponse();
		List<Object[]> poDetails = powseMmidDetailsRepository.poWiseInwardList(request.getPoInvoiceNo());
		for (Object[] result : poDetails) {
			POWiseInwardListResponse kk = new POWiseInwardListResponse();
			kk.setPoReference(result[0] != null ? result[0].toString() : null);
			kk.setPoId(result[1] != null ? result[1].toString() : null);
			kk.setMmId(result[2] != null ? result[2].toString() : null);
			kk.setCoilNumber(result[3] != null ? result[3].toString() : null);
			kk.setCustomerBatchId(result[4] != null ? result[4].toString() : null);
			kk.setPostingDate(result[5] != null ? result[5].toString() : null);
			kk.setMmDesc(result[6] != null ? result[6].toString() : null);
			kk.setQty(result[7] != null ? result[7].toString() : null);
			kk.setValueOfGoods(result[8] != null ? result[8].toString() : null);
			mainReq.setTotalValueOfGoods( result[9] != null ? result[9].toString() : null);
			mainReq.setPoReference(result[0] != null ? result[0].toString() : null);
			mainReq.setPoId(result[1] != null ? result[1].toString() : null);
			inwardList.add(kk);
		}
		mainReq.setInwardList(inwardList);
		Map<String, Object> response = new HashMap<>();
		response.put("content", mainReq);
		response.put("currentPage", 1);
		response.put("totalItems", inwardList.size());
		response.put("totalPages", 1);
		return response;
	}

	@Override
	public Map<String, Object> allpoinvlist(ListPageSearchRequest request) {

		Pageable pageable = PageRequest.of((request.getPageNo() - 1), request.getPageSize());

		Page<Object[]> poDetails = powseMmidDetailsRepository.allpoinvlist(request.getSearchText(), (request.getPartyId() == null ? 0 : request.getPartyId()), pageable);
		
		Map<String, POInvoiceListResponse> soMap = new LinkedHashMap<>();

		for (Object[] result : poDetails) {
			POInvoiceListResponse kk = new POInvoiceListResponse();
			POInvoiceListChildResponse child = new POInvoiceListChildResponse();

			kk.setPoInvoiceNo(result[0] != null ? result[0].toString() : null);
			kk.setPoInvSyncStatus(result[1] != null ? result[1].toString() : "PENDING");
			kk.setPoInvSyncRemarks(result[2] != null ? result[2].toString() : "");
			kk.setManualPoFlag(result[3] != null ? result[3].toString() : "Y");
			kk.setBillId(result[4] != null ? result[4].toString() : "");
			kk.setZohoDocumentUploadStts(result[5] != null ? result[5].toString() : "PENDING");
			kk.setZohoDocumentUploadRemarks(result[6] != null ? result[6].toString() : "");
			kk.setInwardDate((result[11] != null ? result[11].toString() : null));
			kk.setLocationName((result[12] != null ? result[12].toString() : null));
			kk.setPoNumber((result[13] != null ? result[13].toString() : null));
			kk.setCreatedByName(result[14] != null ? result[14].toString() : null);

			child.setCoilNumber(result[7] != null ? (String) result[7] : null);
			child.setCustomerBatchId(result[8] != null ? (String) result[8] : null);
			child.setCoilStatus(result[9] != null ? (String) result[9] : null);
			child.setInvoiceDate((result[10] != null ? result[10].toString() : null));

			if (soMap != null && soMap.get(kk.getPoInvoiceNo()) != null) {
				POInvoiceListResponse addEntity = soMap.get(kk.getPoInvoiceNo());
				addEntity.getCoilList().add(child);
				soMap.put(kk.getPoInvoiceNo(), addEntity);
			} else {
				List<POInvoiceListChildResponse> coilList = new ArrayList<>();
				coilList.add(child);
				kk.setCoilList(coilList);
				soMap.put(kk.getPoInvoiceNo(), kk);
			}
		}
		List<POInvoiceListResponse> list = new ArrayList<>(soMap.values());

		Map<String, Object> response = new HashMap<>();
		response.put("content", list);
		response.put("currentPage", poDetails.getNumber());
		response.put("totalItems", poDetails.getTotalElements());
		response.put("totalPages", poDetails.getTotalPages());
		return response;
	}

	@Override
	public ResponseEntity<Object> coilSyncStts(List<POSOIntegrationRequest> request) {
		log.info("******JSWIntegrationServiceImpl.coilSyncStts*****");
		Map<String, String> sttsMap = new HashMap<>();
		try {
			for (POSOIntegrationRequest obj : request) {
				String batchNo = obj.getBatchNo();
				if (batchNo != null) {
					String value = inwardEntryRepository.isBatchNoPresent(batchNo);
					if (value != null && !value.isEmpty()) {
						int cnt = inwardEntryRepository.updateZohoSyncStatus(batchNo, obj.getZohoSyncStatus());
						if (cnt > 0) {
							sttsMap.put(batchNo, "Status Updated Successfully.");
						} else {
							sttsMap.put(batchNo, "Failed to update.");
						}
					} else {
						sttsMap.put(batchNo, "Invalid Batch No");
					}
				}
			}
			// Ensure no null keys sneak in
			sttsMap = sttsMap.entrySet().stream().filter(e -> e.getKey() != null).collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
			return ResponseEntity.ok(sttsMap);
		} catch (Exception e) {
			Map<String, Object> error = new HashMap<>();
			error.put("status", "fail");
			error.put("message", e.getMessage());
			error.put("referenceNo", "");
			return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(error);
		}
	}

	@Override
	public PODetailsMainResponse uploadDocument(POSOIntegrationRequest req) {
		PODetailsMainResponse response = new PODetailsMainResponse();
		ResponseEntity<String> res = null;
		JswoneAuditTrailEntity kk =new JswoneAuditTrailEntity();
		ObjectMapper mapper = new ObjectMapper();
		try {
			RestTemplate restTemplate = new RestTemplate();
			Map<String, String> propertyMap = commonUtil.getAllProperties();
			kk.setPoInvoiceNo(req.getPoInvoiceNo());
			kk.setProcessType("UPLOAD_DOC");
			kk.setBillid(req.getBillId());
			HttpHeaders headers = new HttpHeaders();
			headers.set("Content-Type", "application/json");
			headers.setContentType(MediaType.MULTIPART_FORM_DATA);
			headers.set(propertyMap.get("upload_doc_headerkey"), propertyMap.get("upload_doc_headervalue"));
			String url = propertyMap.get("upload_doc_url")+"/"+req.getBillId();
			kk.setRequestUrl(url);
			MultiValueMap<String, Object> docList = prepareDocumentUploadRequest(req.getBillId());
			docList.forEach((key, values) -> values.removeIf(Objects::isNull));
			HttpEntity<MultiValueMap<String, Object>> request = new HttpEntity<>(docList, headers);
			log.info("url  is  == " + url + ", request is  - " + request);
			kk.setRequestObj( request.toString());
			res = restTemplate.exchange(url, HttpMethod.POST, request, String.class);
			log.info("response is == " + res);
			if (res.getBody() != null) {
				mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
				response = mapper.readValue(res.getBody().toString(), PODetailsMainResponse.class);
			}
			kk.setDestinationResponse(res.getBody().toString());
			jswoneAuditTrailRepository.save(kk);
			if (response != null && "0".equals( response.getCode()) ) {
				response.setCode("0");
				kk.setStatusCode(""+res.getStatusCode());
				inwardEntryRepository.updateZohoDocUploadStatus(req.getBillId());
				response.setMessage( response.getMessage());
			} else {
				response.setCode( response.getCode());
				response.setMessage( response.getMessage());
			}
			kk.setSourceRespone( mapper.writeValueAsString(response));
		} catch (HttpClientErrorException | HttpServerErrorException ex) {
			String error = ex.getResponseBodyAsString();
			kk.setDestinationResponse( error);
			try {
				JsonNode outer = mapper.readTree(error);
				String outerMessage = outer.path("message").asText();
				int start = outerMessage.indexOf("{");
				int end = outerMessage.lastIndexOf("}");
				if (start != -1 && end != -1 && end > start) {
					String innerJson = outerMessage.substring(start, end + 1);
					// Parse the inner JSON
					JsonNode inner = mapper.readTree(innerJson);
					String code = inner.path("code").asText();
					String message = inner.path("message").asText();
					response.setCode(code);
					response.setMessage(message);
					kk.setSourceRespone( mapper.writeValueAsString(response));
				} else {
					log.info("No inner JSON found in message");
				}
			} catch (Exception w) {
				
			}
			kk.setStatusCode("" + ex.getStatusCode().value());
		} catch (Exception e) {
            kk.setDestinationResponse( e.getMessage());
			if (e.getMessage().contains("404")) {
				kk.setStatusCode("404");
				response.setCode("1002");
				response.setMessage("Resource does not exist.");
			}
			if (e.getMessage().contains("400")) {
				kk.setStatusCode("400");
				response.setCode("4198");
				response.setMessage("Invalid Params");
			}
			if (e.getMessage().contains("401")) {
				kk.setStatusCode("401");
				response.setCode("57");
				response.setMessage("You are not authorized to perform this operation");
			}
			if (e.getMessage().contains("500")) {
				kk.setStatusCode("400");
				response.setCode("57");
				response.setMessage("JSW Connector API Not Working, Please Contact JSW Admin Team ");
			}
		}
		try {
			kk.setSourceRespone( mapper.writeValueAsString(response));
		} catch (Exception e) {
			kk.setStatusCode(""+500);
			response.setCode("57");
			response.setMessage("JSW Connector API Not Working, Please Contact JSW Admin Team ");
		}
		jswoneAuditTrailRepository.save(kk);
		try {
			kk.setSourceRespone( mapper.writeValueAsString(response));
			jswoneAuditTrailRepository.save(kk);
			String responseStr = objectMapper.writeValueAsString(response);
			inwardEntryRepository.uploadDocumentZohoSyncRemarks(responseStr, req.getBillId());
		} catch (JsonProcessingException e) {
		}
		return response;
	}

	private MultiValueMap<String, Object> prepareDocumentUploadRequest(String billId) {
		MultiValueMap<String, Object> docList = new LinkedMultiValueMap<>();
		List<Object[]> poDetails = powseMmidDetailsRepository.getDocDetailsbyPoId(billId);
		for (Object[] result : poDetails) {
			String testcertificatefileurl = (result[1] != null ? result[1].toString() : null);
			String invoicecopy_fileur = (result[2] != null ? result[2].toString() : null);
			
			if(invoicecopy_fileur!=null && invoicecopy_fileur.length()>0) {
			    String testcertificatefileNamecc = invoicecopy_fileur.split("\\?")[0];
			    String testCertificateFileName = testcertificatefileNamecc.substring(testcertificatefileNamecc.lastIndexOf('/') + 1);
				try {
					String filaPath = awsS3Service.downloadS3toLocalFile(testCertificateFileName, gcpReportsPath+File.separator+"jswone_upload_temp"+File.separator+testCertificateFileName);
				    File file = new File(filaPath);
				    if (file.exists() && file.isFile()) {
				    	docList.add("Attachment", new FileSystemResource(file));
				    }
				} catch (Exception e) {
					log.info("File Available "+testcertificatefileNamecc);
				}
			}
			if(testcertificatefileurl!=null && testcertificatefileurl.length()>0) {
			    String testcertificatefileNamecc = testcertificatefileurl.split("\\?")[0];
			    String testCertificateFileName = testcertificatefileNamecc.substring(testcertificatefileNamecc.lastIndexOf('/') + 1);
				try {
					String filaPath = awsS3Service.downloadS3toLocalFile(testCertificateFileName, gcpReportsPath+File.separator+"jswone_upload_temp"+File.separator+testCertificateFileName);
				    File file = new File(filaPath);
				    if (file.exists() && file.isFile()) {
				    	docList.add("Attachment", new FileSystemResource(file));
				    }
				} catch (Exception e) {
					log.info("File Available "+testcertificatefileNamecc);
				}
			}
		}
		return docList;
	}

	@Override
	public InventoryAdjustmentResponse inventoryAdjustment(DeliveryDto request) {
		InventoryAdjustmentResponse response = new InventoryAdjustmentResponse();
		ResponseEntity<String> res = null;
		JswoneAuditTrailEntity audit =new JswoneAuditTrailEntity();
		ObjectMapper mapper = new ObjectMapper();
		try {
			RestTemplate restTemplate = new RestTemplate();
			Map<String, String> propertyMap = commonUtil.getAllProperties();
			audit.setPoId(""+request.getDeliveryId());
			audit.setProcessType("INVENTORY_ADJUSTEMNT");
			HttpHeaders headers = new HttpHeaders();
			headers.set("Content-Type", "application/json");
			headers.set(propertyMap.get("inventoryAdjustment_headerkey"), propertyMap.get("inventoryAdjustment_headervalue"));
			DC_InventoryAdjustmentMainRequest postGRN = prepareInvAdjustmentRequest(request.getDeliveryId());
			String inventoryAdjustmentReq = objectMapper.writeValueAsString(postGRN);
			audit.setRequestObj(inventoryAdjustmentReq);
			HttpEntity<String> extRequest = new HttpEntity<>(inventoryAdjustmentReq, headers);
			String url = propertyMap.get("inventoryAdjustment_url");
			audit.setRequestUrl(url);
			log.info("url  is  == " + url + ", inventoryAdjustment - " + extRequest);
			res = restTemplate.exchange(url, HttpMethod.POST, extRequest, String.class);
			log.info("response is == " + res);
			if (res.getBody() != null) {
				mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
				response = mapper.readValue(res.getBody().toString(), InventoryAdjustmentResponse.class);
			}
			
			audit.setDestinationResponse(res.getBody().toString());
			jswoneAuditTrailRepository.save(audit);
			if (response != null && "0".equals( response.getCode()) ) {
				audit.setStatusCode(""+res.getStatusCode());
				response.setCode("0");
				response.setMessage( response.getMessage());
			} else {
				audit.setStatusCode(""+res.getStatusCode());
				response.setCode( response.getCode());
				response.setMessage( response.getMessage());
			}
			audit.setSourceRespone(mapper.writeValueAsString(response));
			String zohoSyncStatus = "";
			if ("Invoice created".equalsIgnoreCase(response.getMessage())) {
				zohoSyncStatus = "SUCCESS";
			} else {
				zohoSyncStatus = response.getMessage();
			}
			deliveryDetailsRepository.updateZohoSyncRemarks(request.getDeliveryId(), response.getMessage(), zohoSyncStatus, response.getData() );
		} catch (HttpClientErrorException | HttpServerErrorException ex) {
			String error = ex.getResponseBodyAsString();
			audit.setStatusCode("" + ex.getStatusCode().value());
			audit.setDestinationResponse( error);
			try {
				JsonNode outer = mapper.readTree(error);
				String code = outer.path("code").asText();
				String message = outer.path("message").asText();
				response.setCode(code);
				response.setMessage(message);
				deliveryDetailsRepository.updateZohoSyncRemarks(request.getDeliveryId(), message, "FAIL", "");
			} catch (Exception w) {
				
			}
		} catch (Exception e) {
			log.error("DC inventory adjustment failed for delivery " + request.getDeliveryId(), e);
			String errMsg = e.getMessage() != null ? e.getMessage() : e.toString();
            audit.setDestinationResponse(errMsg);
			// default for errors that match none of the codes below (connection refused, NPE while building, ...)
			response.setCode("FAIL");
			response.setMessage("Inventory adjustment not sent: " + errMsg);
			if (errMsg.contains("404")) {
				audit.setStatusCode("404");
				response.setCode("1002");
				response.setMessage("Resource does not exist.");
			}
			if (errMsg.contains("400")) {
				audit.setStatusCode("400");
				response.setCode("4198");
				response.setMessage("Invalid Params");
			}
			if (errMsg.contains("401")) {
				audit.setStatusCode("401");
				response.setCode("57");
				response.setMessage("You are not authorized to perform this operation");
			}
			if (errMsg.contains("500")) {
				audit.setStatusCode("400");
				response.setCode("57");
				response.setMessage("JSW Connector API Not Working, Please Contact JSW Admin Team ");
			}
			try {
				// so the DC shows the failure instead of staying without any sync status
				deliveryDetailsRepository.updateZohoSyncRemarks(request.getDeliveryId(), response.getMessage(), "FAIL", "");
			} catch (Exception ex) {
				log.error("Could not update sync remarks for delivery " + request.getDeliveryId(), ex);
			}
 		}
		try {
			audit.setSourceRespone( mapper.writeValueAsString(response));
		} catch (JsonProcessingException e) {
			e.printStackTrace();
		}
		jswoneAuditTrailRepository.save(audit);
		return response;
	}

	private DC_InventoryAdjustmentMainRequest prepareInvAdjustmentRequest(Integer dcId) {
		
		List<Object[]> poDetails = instructionRepository.prepareInvAdjustmentRequest(dcId);
		
		DC_InventoryAdjustmentMainRequest req = new DC_InventoryAdjustmentMainRequest();
		List<DC_InventoryAdjustmentLineItem> lineItems = new ArrayList<>();

		for (Object[] result : poDetails) {
			DC_InventoryAdjustmentLineItem lineitem = new DC_InventoryAdjustmentLineItem();
			req.setSalesOrderNumber(result[8] != null ? result[8].toString() : null);
			req.setDate(result[1] != null ? result[1].toString() : null);
			req.setEwaybillVehicleNumber(result[2] != null ? result[2].toString() : null);
			String mmid = result[3] != null ? result[3].toString() : null;
			BigDecimal totalWeight = (result[4] == null ? null : new BigDecimal(String.valueOf(result[4])));
			req.setWarehouseId(result[5] != null ? result[5].toString() : null);
			req.setBranchID(result[6] != null ? result[6].toString() : null);
			BigDecimal totalPTWeight = (result[7] == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(result[7])));
			String fileName = (result[9] != null ? result[9].toString() : null);

			req.setReason("Stock conversion");
			req.setAdjustmentType("quantity");
			req.setAccount("Cost of goods sold");
			req.setShipmentReferenceNo("NA");
			req.setMotorVehicleNumber("NA");

			req.setFileName(fileName+".pdf");
			req.setPdf(awsS3Service.downloadPdfAsBase64(fileName));
			req.setDcNumber(""+dcId);

			ToSku toSku = new ToSku();
			toSku.setSkuId(mmid);
			toSku.setQuantity_adjusted(totalWeight.add(totalPTWeight));
			toSku.setUom("MT");
			lineitem.setToSku(toSku);

			List<Object[]> fromSkuDetails = instructionRepository.prepareInvAdjustmentFrom(dcId, mmid);
			for (Object[] resultfrom : fromSkuDetails) {
				BigDecimal totalWeight1 = (resultfrom[0] == null ? null : new BigDecimal(String.valueOf(resultfrom[0])));
				String mmid1 = resultfrom[1] != null ? resultfrom[1].toString() : null;
				String coilNumber = resultfrom[2] != null ? resultfrom[2].toString() : null;
				String batchId = resultfrom[3] != null ? resultfrom[3].toString() : null;
				BigDecimal ptWeight = (resultfrom[4] == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(resultfrom[4])));

				FromSku fromSku = new FromSku();
				fromSku.setSkuId(mmid1);
				//fromSku.setQuantity_adjusted(totalWeight1); 
				fromSku.setQuantity_adjusted(totalWeight1.abs().negate());
				fromSku.setUom("MT"); 
				lineitem.getFromSkus().add(fromSku);

				InventoryAdjustmentBatch batchesFrom=new InventoryAdjustmentBatch();
				batchesFrom.setBatch_number( coilNumber);
				batchesFrom.setBatch_id(batchId);
				batchesFrom.setIn_quantity(totalWeight1);
				fromSku.getBatches().add(batchesFrom); 
								
				if (ptWeight !=null && ptWeight.compareTo(BigDecimal.ZERO) > 0) {
					PtQuantity ptQuantity = new PtQuantity();
					ptQuantity.setSkuId(mmid1);
					ptQuantity.setQuantity(ptWeight);
					ptQuantity.setUom("MT");

					InventoryAdjustmentBatch batches = new InventoryAdjustmentBatch();
					batches.setBatch_number(coilNumber);
					batches.setBatch_id(batchId);
					batches.setIn_quantity(ptWeight);
					ptQuantity.getBatches().add(batches);
					lineitem.getPtQuantities().add(ptQuantity);
				}
			}
			lineItems.add(lineitem);
		}
		req.setLine_items(lineItems);

		// FG references (and their status) of the packets mapped to this DC
		List<DC_InventoryLineItem> fgLineItems = new ArrayList<>();
		for (Object[] fg : instructionRepository.prepareDcFgLineItems(dcId)) {
			DC_InventoryLineItem fgLineItem = new DC_InventoryLineItem();
			fgLineItem.setFgReferenceId(str(fg[0]));
			fgLineItem.setStatus(str(fg[1]));
			fgLineItems.add(fgLineItem);
		}
		req.setFg_line_items(fgLineItems);
		return req;
	}

	// ---------------------------------------------------------------------------------------------
	// FG (cut-to-length) inventory adjustment - same flow as inventoryAdjustment (DC)
	// ---------------------------------------------------------------------------------------------

	/** Audit row holding the full FG request/response (po_id = fgReferenceId). */
	private static final String FG_AUDIT_PROCESS = "INVENTORY_ADJUSTMENT_FG";

	@Override
	public InventoryAdjustmentResponse inventoryAdjustmentFG(Integer inwardId, List<Integer> instructionIds, 
			String taskType, String fgReferenceId) {
		if ("FGtoWIP".equalsIgnoreCase(taskType)) {
			return reverseInventoryAdjustmentFG(inwardId, instructionIds, taskType, fgReferenceId);
		}

		List<Integer> ids;
		if ("RETRY".equalsIgnoreCase(taskType) && fgReferenceId != null && !fgReferenceId.trim().isEmpty()) {
			// RETRY: resend the whole cut - take every packet already tagged with this fgReferenceId
			fgReferenceId = fgReferenceId.trim();
			List<Integer> packetIds = instructionRepository.findInstructionIdsByFgReferenceId(fgReferenceId);
			ids = packetIds == null ? new ArrayList<>()
					: packetIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
			log.info("FG inventory adjustment RETRY for fgReferenceId " + fgReferenceId + ", packets " + ids);
		} else {
			ids = instructionIds == null ? new ArrayList<>() : instructionIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
		}
		return sendInventoryAdjustmentFG(inwardId, ids, taskType, fgReferenceId);
	}

	/**
	 * FGtoWIP (cancel finish): packets cancelled together may have been finished in different cuts, so the
	 * API is called once per distinct fgReferenceId, each call carrying only the cancelled packets of that cut.
	 * Packets without an fgReferenceId were never sent as FG and have nothing to reverse.
	 * When only an fgReferenceId is given, all packets of that cut that are back in progress are sent.
	 */
	private InventoryAdjustmentResponse reverseInventoryAdjustmentFG(Integer inwardId, List<Integer> instructionIds,
			String taskType, String fgReferenceId) {
		List<Integer> ids = instructionIds == null ? new ArrayList<>()
				: instructionIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
		String onlyReferenceId = str(fgReferenceId);
		if (ids.isEmpty() && onlyReferenceId != null) {
			List<Integer> taggedIds = instructionRepository.findInstructionIdsByFgReferenceIdForCancel(onlyReferenceId);
			if (!taggedIds.isEmpty()) {
				ids = instructionRepository.findAllByInstructionIdInAndStatus(taggedIds, 2).stream()
						.map(i -> i.getInstructionId()).collect(Collectors.toList());
			}
		}

		Map<String, List<Integer>> idsByReference = new LinkedHashMap<>();
		if (!ids.isEmpty()) {
			for (Object[] row : instructionRepository.findFgReferenceIdsByInstructionIdsForCancel(ids)) {
				String reference = str(row[1]);
				if (reference != null && (onlyReferenceId == null || onlyReferenceId.equals(reference))) {
					idsByReference.computeIfAbsent(reference, k -> new ArrayList<>()).add(((Number) row[0]).intValue());
				}
			}
		}
		log.info("FG inventory adjustment FGtoWIP for inwardId " + inwardId + ", packets by fgReferenceId " + idsByReference);

		InventoryAdjustmentResponse result = new InventoryAdjustmentResponse();
		if (idsByReference.isEmpty()) {
			result.setCode("NO_PACKETS");
			result.setMessage("No packets with an fgReferenceId to move from FG to WIP (inwardId " + inwardId + ")");
			return result;
		}

		// One failing cut must not stop the others; the result is "0" only when every call succeeded.
		result.setCode("0");
		List<String> messages = new ArrayList<>();
		for (Map.Entry<String, List<Integer>> cut : idsByReference.entrySet()) {
			InventoryAdjustmentResponse cutResponse;
			try {
				cutResponse = sendInventoryAdjustmentFG(inwardId, cut.getValue(), taskType, cut.getKey());
			} catch (Exception e) {
				log.error("FG inventory adjustment FGtoWIP " + cut.getKey() + " failed", e);
				cutResponse = new InventoryAdjustmentResponse();
				cutResponse.setCode("FG_ERROR");
				cutResponse.setMessage("Inventory adjustment FG not sent: " + e.getMessage());
			}
			if ("0".equals(result.getCode()) && !"0".equals(cutResponse.getCode())) {
				result.setCode(cutResponse.getCode() != null ? cutResponse.getCode() : "FG_ERROR");
			}
			messages.add(cut.getKey() + ": " + cutResponse.getMessage());
		}
		result.setMessage(String.join("; ", messages));
		return result;
	}

	/** Sends one FG inventory adjustment (one cut = one fgReferenceId) and records the outcome on its packets. */
	private InventoryAdjustmentResponse sendInventoryAdjustmentFG(Integer inwardId, List<Integer> ids,
			String taskType, String fgReferenceId) {
		InventoryAdjustmentResponse response = new InventoryAdjustmentResponse();
		ResponseEntity<String> res = null;
		JswoneAuditTrailEntity audit = new JswoneAuditTrailEntity();
		ObjectMapper mapper = new ObjectMapper();

		log.info("FG inventory adjustment for inwardId " + inwardId + ", instructionIds " + ids);
		boolean cancelFinish = "FGtoWIP".equalsIgnoreCase(taskType);
		List<Object[]> fgDetails = (inwardId == null || ids.isEmpty()) ? new ArrayList<>()
				: cancelFinish ? instructionRepository.prepareFgReversalRequest(inwardId, ids)
						: instructionRepository.prepareFgInvAdjustmentRequest(inwardId, ids);

		// Header rows (one per toSku) - like prepareInvAdjustmentRequest for a DC
		if (fgDetails.isEmpty()) {
			response.setCode("NO_PACKETS");
			response.setMessage("No finished packets for FG inventory adjustment (inwardId " + inwardId + ")");
			return response;
		}
		if(!(fgReferenceId!=null && fgReferenceId.length()>0)) {
			fgReferenceId = buildFgReferenceId(fgDetails);
		}
		String fgInvStts = "FAILED";
		try {
			RestTemplate restTemplate = new RestTemplate();
			Map<String, String> propertyMap = commonUtil.getAllProperties();
			audit.setPoId(fgReferenceId);
			audit.setProcessType(FG_AUDIT_PROCESS);
			HttpHeaders headers = new HttpHeaders();
			headers.set("Content-Type", "application/json");
			headers.set(propertyMap.get("inventoryAdjustment_headerkey"), propertyMap.get("inventoryAdjustment_headervalue"));
			FG_InventoryAdjustmentMainRequest fgRequest = prepareFgInvAdjustmentRequest(inwardId, ids, fgDetails, fgReferenceId, taskType);
			String inventoryAdjustmentReq = objectMapper.writeValueAsString(fgRequest);
			audit.setRequestObj(inventoryAdjustmentReq);
			if (fgRequest.getLine_items().isEmpty() || fgRequest.getWarehouseId() == null || fgRequest.getBranchID() == null) {
				audit.setStatusCode("FG_INVALID");
				response.setCode("FG_INVALID");
				response.setMessage("FG adjustment not sent: missing SKU or warehouse/branch mapping for the coil");
				audit.setDestinationResponse(response.getMessage());
			} else if (cancelFinish && fgDetails.stream().anyMatch(r -> isReversalWeightMissing(r))) {
				// a zero or partial weight would be accepted by WMS without reversing the stock
				audit.setStatusCode("FG_NO_WEIGHT");
				response.setCode("FG_NO_WEIGHT");
				response.setMessage("FG adjustment not sent: finished weight not available for the cancelled packets");
				audit.setDestinationResponse(response.getMessage());
			} else {
				HttpEntity<String> extRequest = new HttpEntity<>(inventoryAdjustmentReq, headers);
				String url = propertyMap.get("inventoryAdjustment_url");
				audit.setRequestUrl(url);
				log.info("url  is  == " + url + ", inventoryAdjustment FG - " + extRequest);
				res = restTemplate.exchange(url, HttpMethod.POST, extRequest, String.class);
				log.info("FG response is == " + res);
				audit.setStatusCode("" + res.getStatusCode());
				if (res.getBody() != null) {
					mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
					audit.setDestinationResponse(res.getBody());
					response = mapper.readValue(res.getBody(), InventoryAdjustmentResponse.class);
				}
				if (response == null) {
					response = new InventoryAdjustmentResponse();
					response.setCode("FG_ERROR");
					response.setMessage("Empty response from WMS");
				}
				fgInvStts = "0".equals(response.getCode()) ? "SENT" : "FAILED";
			}
		} catch (HttpClientErrorException | HttpServerErrorException ex) {
			String error = ex.getResponseBodyAsString();
			audit.setStatusCode("" + ex.getStatusCode().value());
			audit.setDestinationResponse(error);
			try {
				JsonNode outer = mapper.readTree(error);
				response.setCode(outer.path("code").asText());
				response.setMessage(outer.path("message").asText());
			} catch (Exception w) {
				response.setCode("" + ex.getStatusCode().value());
				response.setMessage(error);
			}
		} catch (Exception e) {
			log.error("FG inventory adjustment " + fgReferenceId + " failed", e);
			String errMsg = e.getMessage() != null ? e.getMessage() : e.toString();
			audit.setDestinationResponse(errMsg);
			// default for errors that match none of the codes below (connection refused, NPE while building, ...)
			response.setCode("FG_ERROR");
			response.setMessage("Inventory adjustment FG not sent: " + errMsg);
			if (errMsg.contains("404")) {
				audit.setStatusCode("404");
				response.setCode("1002");
				response.setMessage("Resource does not exist.");
			}
			if (errMsg.contains("400")) {
				audit.setStatusCode("400");
				response.setCode("4198");
				response.setMessage("Invalid Params");
			}
			if (errMsg.contains("401")) {
				audit.setStatusCode("401");
				response.setCode("57");
				response.setMessage("You are not authorized to perform this operation");
			}
			if (errMsg.contains("500")) {
				audit.setStatusCode("400");
				response.setCode("57");
				response.setMessage("JSW Connector API Not Working, Please Contact JSW Admin Team ");
			}
		}
		try {
			// Store the reference on every packet of the cut so the WMS callback (invadj-status) can update
			// them by fgReferenceId; fg_inv_stts is SENT/FAILED here and overwritten by the callback status.
			// fg_inv_response keeps the full WMS response body (or the error body/message when the call failed).
			if (cancelFinish && "SENT".equals(fgInvStts)) {
				// FGtoWIP accepted: packets are WIP again, the old FG reference stays only in the audit trail.
				// A failed reversal keeps its reference, as the stock is still FG in WMS.
				instructionRepository.clearFgReferenceAndStatus(ids);
			} else {
				instructionRepository.updateFgReferenceAndStatus(ids, fgReferenceId, fgInvStts,
						audit.getDestinationResponse());
			}
		} catch (Exception ex) {
			log.error("Could not update FG reference/status for instructions " + ids, ex);
		}
		try {
			audit.setSourceRespone(mapper.writeValueAsString(response));
		} catch (JsonProcessingException e) {
			e.printStackTrace();
		}
		jswoneAuditTrailRepository.save(audit);
		log.info("FG inventory adjustment " + fgReferenceId + " " + fgInvStts + " for instructions " + ids);
		return response;
	}

	/** FGtoWIP header row (see prepareFgReversalRequest): no total weight, or some packets without a weight. */
	private static boolean isReversalWeightMissing(Object[] row) {
		return row[2] == null || new BigDecimal(String.valueOf(row[2])).signum() <= 0
				|| new BigDecimal(String.valueOf(row[10])).signum() > 0;
	}

	private static String str(Object o) {
		return o == null || o.toString().trim().isEmpty() ? null : o.toString().trim();
	}

	/**
	 * Unique per cut and stable for repeated requests: reuses the fgReferenceId already stored on the
	 * packets, otherwise builds one from persisted data (finish date and the lowest packet id of the cut).
	 * Header columns used: 0 date, 5 existing fg_reference_id, 6 lowest instructionid (rows ordered by it).
	 */
	private String buildFgReferenceId(List<Object[]> fgDetails) {
		Optional<String> existing = fgDetails.stream().map(r -> str(r[5])).filter(Objects::nonNull).findFirst();
		if (existing.isPresent()) {
			return existing.get();
		}
		Object[] first = fgDetails.get(0);
		return "CUT-" + str(first[0]).replace("-", "") + "-"
				+ String.format("%08d", Integer.parseInt(str(first[6])));
	}

	/**
	 * Same shape as {@link #prepareInvAdjustmentRequest}: one line item per toSku from the header query,
	 * fromSkus (negative quantity) from a second query per toSku. Weights in MT.
	 * <ul>
	 * <li>WIPtoFG (default, also when taskType is null): fromSku = coil SKU (product_tblinwardentry.mm_id)</li>
	 * <li>FGtoWIP: WIPtoFG with the SKUs interchanged - fromSku = packet SKU, toSku = coil SKU</li>
	 * <li>FGtoFG: fromSku = packet SKU (product_instruction.mmid), like toSku</li>
	 * </ul>
	 */
	private FG_InventoryAdjustmentMainRequest prepareFgInvAdjustmentRequest(Integer inwardId, List<Integer> ids,
			List<Object[]> fgDetails, String fgReferenceId, String taskType) {

		FG_InventoryAdjustmentMainRequest req = new FG_InventoryAdjustmentMainRequest();
		boolean fromSkuFromInstruction = "FGtoFG".equalsIgnoreCase(taskType);
		boolean interchangeSkus = "FGtoWIP".equalsIgnoreCase(taskType);

		for (Object[] result : fgDetails) {
			FG_InventoryAdjustmentMainRequest.LineItem lineitem = new FG_InventoryAdjustmentMainRequest.LineItem();
			req.setDate(str(result[0]));
			String mmid = str(result[1]);
			BigDecimal totalWeight = (result[2] == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(result[2])));
			req.setWarehouseId(str(result[3]));
			req.setBranchID(str(result[4]));

			req.setFgReferenceId(fgReferenceId);
			req.setReason("Finished goods - cut to length");
			req.setAdjustmentType("quantity");
			req.setAccount("Cost of goods sold");

			if (mmid == null) {
				log.info("FG adjustment " + fgReferenceId + ": skipping packets without SKU");
				continue;
			}

			ToSku toSku = new ToSku();
			toSku.setSkuId(mmid);
			toSku.setQuantity_adjusted(totalWeight);
			toSku.setUom("MT");
			lineitem.setToSku(toSku);

			// FGtoWIP: the header row already holds the coil SKU/batch and the finished weight
			List<Object[]> fromSkuDetails = interchangeSkus
					? Collections.<Object[]>singletonList(new Object[] { result[2], result[7], result[8], result[9] })
					: fromSkuFromInstruction ? instructionRepository.prepareFgInvAdjustmentFromInstruction(inwardId, ids, mmid)
					: instructionRepository.prepareFgInvAdjustmentFrom(inwardId, ids, mmid);
			for (Object[] resultfrom : fromSkuDetails) {
				BigDecimal totalWeight1 = (resultfrom[0] == null ? BigDecimal.ZERO : new BigDecimal(String.valueOf(resultfrom[0])));
				String mmid1 = str(resultfrom[1]);
				String coilNumber = str(resultfrom[2]);
				String batchId = str(resultfrom[3]);
				if (interchangeSkus) {
					// one coil per request, so there is a single from row: packet SKU goes out, coil SKU comes back
					toSku.setSkuId(mmid1);
					mmid1 = mmid;
				}

				FG_InventoryAdjustmentMainRequest.FromSku fromSku = new FG_InventoryAdjustmentMainRequest.FromSku();
				fromSku.setSkuId(mmid1);
				fromSku.setQuantity_adjusted(totalWeight1.abs().negate());
				fromSku.setUom("MT");

				FG_InventoryAdjustmentMainRequest.Batch batchesFrom = new FG_InventoryAdjustmentMainRequest.Batch();
				batchesFrom.setBatch_number(coilNumber);
				batchesFrom.setIn_quantity(totalWeight1);
				fromSku.getBatches().add(batchesFrom);
				lineitem.getFromSkus().add(fromSku);
			}
			if (lineitem.getFromSkus().isEmpty()) {
				log.info("FG adjustment " + fgReferenceId + ": no coil SKU/batch found for toSku " + mmid);
				continue;
			}
			req.getLine_items().add(lineitem);
		}
		return req;
	}

	@Override
	public InventoryAdjustmentResponse warehouseReassignment(SalesOrderListDTO request) {
		InventoryAdjustmentResponse response = new InventoryAdjustmentResponse();
		ResponseEntity<String> res = null;
		JswoneAuditTrailEntity audit = new JswoneAuditTrailEntity();
		ObjectMapper mapper = new ObjectMapper();

		audit.setPoId("" + request.getSoAllocationId());
		audit.setProcessType("WAREHOUSE_REASSIGNMENT");

		try {
			RestTemplate restTemplate = new RestTemplate();
			Map<String, String> propertyMap = commonUtil.getAllProperties();

			HttpHeaders headers = new HttpHeaders();
			headers.set("Content-Type", "application/json");
			headers.set(propertyMap.get("warehouseReassignment_headerkey"),
					propertyMap.get("warehouseReassignment_headervalue"));

			WarehouseReassignmentMainRequest postGRN = wareHouseReassignmentRequest(request.getSoAllocationId(), request.getOption());

			String inventoryAdjustmentReq = objectMapper.writeValueAsString(postGRN);
			audit.setRequestObj(inventoryAdjustmentReq);

			HttpEntity<String> extRequest = new HttpEntity<>(inventoryAdjustmentReq, headers);
			String url = propertyMap.get("warehouseReassignment_url") + "/" + postGRN.getSalesorder_id();
			audit.setRequestUrl(url);

			log.info("url is == {}, warehouseReassignment - {}", url, extRequest);
			res = restTemplate.exchange(url, HttpMethod.PUT, extRequest, String.class);
			log.info("response is == {}", res);

			String responseBody = (res != null && res.getBody() != null) ? res.getBody() : null;
			audit.setDestinationResponse(responseBody != null ? responseBody : "null");

			if (responseBody != null) {
				mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
				response = mapper.readValue(responseBody, InventoryAdjustmentResponse.class);
			}

			if (res != null) {
				audit.setStatusCode("" + res.getStatusCode());
			}

			if (response != null && "0".equals(response.getCode())) {
				response.setCode("0");
				response.setMessage(response.getMessage());
			} else if (response != null) {
				response.setCode(response.getCode());
				response.setMessage(response.getMessage());
			}

			if (response != null) {
				sollocationJswRepository.updateZohoSyncRemarks(request.getSoAllocationId(), response.getMessage(), "SUCCESS");
			}

		} catch (HttpClientErrorException | HttpServerErrorException ex) {
			String error = ex.getResponseBodyAsString();
			audit.setStatusCode("" + ex.getStatusCode().value());
			audit.setDestinationResponse(error != null ? error : "");

			try {
				JsonNode outer = mapper.readTree(error);
				String code = outer.path("code").asText();
				String message = outer.path("message").asText();
				response.setCode(code);
				response.setMessage(message);
				sollocationJswRepository.updateZohoSyncRemarks(request.getSoAllocationId(), message, "FAIL");
			} catch (Exception w) {
				log.warn("Failed to parse error response body for soAllocationId={}", request.getSoAllocationId(), w);
			}

		} catch (Exception e) {
			e.printStackTrace();
			String msg = e.getMessage() != null ? e.getMessage() : "";
			audit.setDestinationResponse(msg);

			if (msg.contains("404")) {
				audit.setStatusCode("404");
				response.setCode("1002");
				response.setMessage("Resource does not exist.");
			} else if (msg.contains("400")) {
				audit.setStatusCode("400");
				response.setCode("4198");
				response.setMessage("Invalid Params");
			} else if (msg.contains("401")) {
				audit.setStatusCode("401");
				response.setCode("57");
				response.setMessage("You are not authorized to perform this operation");
			} else if (msg.contains("500")) {
				audit.setStatusCode("400");
				response.setCode("57");
				response.setMessage("JSW Connector API Not Working, Please Contact JSW Admin Team ");
			} else {
				audit.setStatusCode("500");
				response.setCode("9999");
				response.setMessage("Unexpected error during warehouse reassignment");
			}
			log.error("warehouseReassignment error for soAllocationId={}", request.getSoAllocationId(), e);
		}

		try {
			audit.setSourceRespone(mapper.writeValueAsString(response));
		} catch (JsonProcessingException e) {
			log.warn("Failed to serialize response for audit, soAllocationId={}", request.getSoAllocationId(), e);
		}
		jswoneAuditTrailRepository.save(audit);
		return response;
	}

	private WarehouseReassignmentMainRequest wareHouseReassignmentRequest(Integer soAllocationId, String option) {
		List<Object[]> poDetails = sollocationJswRepository.wareHouseReassignmentDetails(soAllocationId);

		WarehouseReassignmentMainRequest req = new WarehouseReassignmentMainRequest();
		List<WarehouseReassignmentLineItemsDto> lineItems = new ArrayList<>();
		BigDecimal totalAllocatedQty = new BigDecimal("0.00");
		BigDecimal totalQty = null;
		String lastItemId = null;
		String itemWarehouseId = null;
		String itemWarehouseName = null;

		for (Object[] result : poDetails) {
			req.setCustomer_id("");
			req.setSalesorder_id(result[0] != null ? result[0].toString() : null);

			WarehouseReassignmentLineItemsDto lineitem = new WarehouseReassignmentLineItemsDto();
			lineitem.setItem_id(result[1] != null ? result[1].toString() : null);
			lineitem.setQuantity(result[2] == null ? null : new BigDecimal(String.valueOf(result[2])));
			lineitem.setWarehouse_id(result[3] != null ? result[3].toString() : null);
			lineitem.setWarehouse_name(result[4] != null ? result[4].toString() : null);
			totalQty = (result[5] == null ? null : new BigDecimal(String.valueOf(result[5])));
			itemWarehouseId = (result[6] != null ? result[6].toString() : null);
			itemWarehouseName = (result[7] != null ? result[7].toString() : null);
			lastItemId = lineitem.getItem_id();
			if (lineitem.getQuantity() == null) {
				continue;
			}
			totalAllocatedQty = totalAllocatedQty.add(lineitem.getQuantity());
			lineItems.add(lineitem);
		}

		if (totalQty != null && totalQty.subtract(totalAllocatedQty).compareTo(BigDecimal.ZERO) > 0) {
			BigDecimal remainingQty = totalQty.subtract(totalAllocatedQty);
			WarehouseReassignmentLineItemsDto remainingItem = new WarehouseReassignmentLineItemsDto();
			remainingItem.setItem_id(lastItemId);
			remainingItem.setQuantity(remainingQty);
			remainingItem.setWarehouse_id(itemWarehouseId);
			remainingItem.setWarehouse_name(itemWarehouseName);
			lineItems.add(remainingItem);
		}
		req.setLine_items(lineItems);
		return req;
	}

	@Override
	public ResponseEntity<Object> inventoryAdjustmentStatusUpdate(InventoryAdjustmentStatusUpdate request) {

		log.info("JSWIntegrationServiceImpl.inventoryAdjustmentStatusUpdate started");

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);

		JswoneAuditTrailEntity audit = new JswoneAuditTrailEntity();
		List<String> errorList = new ArrayList<>();

		try {
			// Set audit details
			audit.setPoId(String.valueOf(request.getDcNumber()));
			audit.setProcessType("INVADJ_STTS_UPDATE");

			String requestStr = objectMapper.writeValueAsString(request);
			audit.setRequestObj(requestStr);

			// FG callback: transactionType "FG", or an fgReferenceId without a DC number
			if ("FG".equalsIgnoreCase(request.getTransactionType())
					|| (StringUtils.hasText(request.getFgReferenceId()) && request.getDcNumber() <= 0)) {
				return fgInventoryAdjustmentStatusUpdate(request, audit, headers);
			}

			// Validate DC Number
			if (request.getDcNumber() <= 0) {
				errorList.add("DC Number should be greater than 0");
			} else {
				Optional<DeliveryDetails> deliveryDetails = deliveryDetailsRepository.findById(request.getDcNumber());

				if (!deliveryDetails.isPresent()) {
					errorList.add("Please enter a valid DC Number");
				}
			}

			// Validate Remarks
			if (!StringUtils.hasText(request.getInvAdjustmentRemarks())) {
				errorList.add("Please enter valid Remarks");
			}

			// Validate Sales Invoice Number
			if (!StringUtils.hasText(request.getSalesInvoiceNo())) {
				errorList.add("Please enter valid Sales Invoice No");
			}

			// Validate Zoho Sync Status
			if (!StringUtils.hasText(request.getZohoSyncStatus())) {
				errorList.add("Please enter valid Status");
			}

			// Return validation errors
			if (!errorList.isEmpty()) {
				Map<String, Object> errorResponse = new LinkedHashMap<>();
				errorResponse.put("code", "400");
				errorResponse.put("message", "Invalid request parameters");
				errorResponse.put("errorInfo", errorList);

				audit.setDestinationResponse(objectMapper.writeValueAsString(errorResponse));
				jswoneAuditTrailRepository.save(audit);

				return new ResponseEntity<Object>(errorResponse, headers, HttpStatus.BAD_REQUEST);
			}

			// Update Delivery Details
			deliveryDetailsRepository.updateZohoSyncRemarks(request.getDcNumber(), request.getInvAdjustmentRemarks(),
					request.getZohoSyncStatus(), request.getSalesInvoiceNo());

			Map<String, String> successResponse = new LinkedHashMap<>();
			successResponse.put("code", "200");
			successResponse.put("message", "Inventory Adjustment details updated successfully");
			audit.setDestinationResponse(objectMapper.writeValueAsString(successResponse));
			jswoneAuditTrailRepository.save(audit);
			return ResponseEntity.status(HttpStatus.OK).body(successResponse);
		} catch (Exception e) {
			// Validation errors return above; anything reaching here is a server-side failure (DB etc.),
			// so log it and answer 500 so WMS knows to retry instead of treating it as a bad request.
			log.error("Inventory adjustment status update failed for request " + audit.getRequestObj(), e);
			Map<String, Object> errorResponse = new LinkedHashMap<>();
			errorResponse.put("code", "500");
			errorResponse.put("message", "Unable to update inventory adjustment status, please retry");
			errorResponse.put("errorInfo", errorList);
			audit.setStatusCode("500");
			audit.setDestinationResponse(errorResponse + " : " + e);
			try {
				jswoneAuditTrailRepository.save(audit);
			} catch (Exception ex) {
				log.error("Could not save audit for inventory adjustment status update", ex);
			}
			return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(errorResponse);
		}
	}

	/** FG callback: sets fg_inv_stts on every packet sent under the given fgReferenceId. */
	private ResponseEntity<Object> fgInventoryAdjustmentStatusUpdate(InventoryAdjustmentStatusUpdate request,
			JswoneAuditTrailEntity audit, HttpHeaders headers) throws JsonProcessingException {
		audit.setProcessType("FG_INVADJ_STTS_UPDATE");
		audit.setPoId(request.getFgReferenceId());

		List<String> errorList = new ArrayList<>();
		if (!StringUtils.hasText(request.getFgReferenceId())) {
			errorList.add("Please enter valid fgReferenceId");
		} else if (instructionRepository.countByFgReferenceId(request.getFgReferenceId().trim()) == 0) {
			errorList.add("No packets found for fgReferenceId " + request.getFgReferenceId());
		}
		if (!StringUtils.hasText(request.getZohoSyncStatus())) {
			errorList.add("Please enter valid Status");
		}

		if (!errorList.isEmpty()) {
			Map<String, Object> errorResponse = new LinkedHashMap<>();
			errorResponse.put("code", "400");
			errorResponse.put("message", "Invalid request parameters");
			errorResponse.put("errorInfo", errorList);
			audit.setDestinationResponse(objectMapper.writeValueAsString(errorResponse));
			jswoneAuditTrailRepository.save(audit);
			return new ResponseEntity<Object>(errorResponse, headers, HttpStatus.BAD_REQUEST);
		}

		int updated = instructionRepository.updateFgInvStatus(request.getFgReferenceId().trim(),
				request.getZohoSyncStatus().trim());

		Map<String, Object> successResponse = new LinkedHashMap<>();
		successResponse.put("code", "200");
		successResponse.put("message", "FG Inventory Adjustment status updated successfully");
		successResponse.put("packetsUpdated", updated);
		audit.setDestinationResponse(objectMapper.writeValueAsString(successResponse));
		jswoneAuditTrailRepository.save(audit);
		return ResponseEntity.status(HttpStatus.OK).body(successResponse);
	}

}
