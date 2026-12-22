package com.steel.product.application.service;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import com.steel.product.application.dao.InwardEntryRepository;
import com.steel.product.application.dao.StockSummaryReportViewRepository;
import com.steel.product.application.dao.UserRepository;
import com.steel.product.application.dto.delivery.DeliveryPDFRequestDTO;
import com.steel.product.application.dto.inward.InwardEntryResponseDto;
import com.steel.product.application.dto.inward.SearchListPageRequest;
import com.steel.product.application.dto.partDetails.PartDetailsLabelsResponse;
import com.steel.product.application.dto.partDetails.PartDetailsPDFResponse;
import com.steel.product.application.dto.qrcode.QRCodeResponse;
import com.steel.product.application.entity.AdminUserEntity;
import com.steel.product.application.entity.DeliveryDetails;
import com.steel.product.application.entity.InwardEntry;
import com.steel.product.application.entity.UserLocationMappingEntity;
import com.steel.product.application.entity.UserPartyMap;
import com.steel.product.application.util.CommonUtil;

import lombok.extern.log4j.Log4j2;
import net.minidev.json.JSONObject;

@Service
@Log4j2
public class InwardEntryServiceImpl implements InwardEntryService {

	// UI sortColumn -> InwardEntry entity property path (only these are allowed for partywiselist)
	private static final Map<String, String> PARTYWISE_SORT_COLUMNS = new HashMap<>();
	static {
		PARTYWISE_SORT_COLUMNS.put("inwardEntryId", "inwardEntryId");
		PARTYWISE_SORT_COLUMNS.put("coilNumber", "coilNumber");
		PARTYWISE_SORT_COLUMNS.put("customerBatchId", "customerBatchId");
		PARTYWISE_SORT_COLUMNS.put("material.description", "material.description");
		PARTYWISE_SORT_COLUMNS.put("fThickness", "fThickness");
		PARTYWISE_SORT_COLUMNS.put("fWidth", "fWidth");
		PARTYWISE_SORT_COLUMNS.put("fLength", "fLength");
		// actualNoOfPieces exists only on Instruction; InwardEntry stores it as noofpieces
		PARTYWISE_SORT_COLUMNS.put("actualNoOfPieces", "noofpieces");
		PARTYWISE_SORT_COLUMNS.put("noofpieces", "noofpieces");
		PARTYWISE_SORT_COLUMNS.put("inStockWeight", "inStockWeight");
		PARTYWISE_SORT_COLUMNS.put("status.statusName", "status.statusName");
	}

	private final UserRepository userRepository;
	private final InwardEntryRepository inwdEntryRepo;
	private final StockSummaryReportViewRepository stockSummaryReportViewRepository;
	private AWSS3Service awsS3Service;
	private CommonUtil commonUtil;
    private static final DecimalFormat decfor = new DecimalFormat("0.00");

	@Autowired
	public InwardEntryServiceImpl(InwardEntryRepository theInwdEntryRepo, AWSS3Service awsS3Service,
			CommonUtil commonUtil,	UserRepository userRepository,
			StockSummaryReportViewRepository stockSummaryReportViewRepository) {
		this.inwdEntryRepo = theInwdEntryRepo;
		this.awsS3Service = awsS3Service;
		this.commonUtil = commonUtil;
		this.userRepository = userRepository;
		this.stockSummaryReportViewRepository = stockSummaryReportViewRepository;
	}

	public InwardEntry saveEntry(InwardEntry entry) {
		return (InwardEntry) this.inwdEntryRepo.save(entry);
	}

	public List<InwardEntry> getAllEntries() {
		return this.inwdEntryRepo.findAll();
	}

	public InwardEntry getByEntryId(int id) {
		Optional<InwardEntry> result = this.inwdEntryRepo.findById(Integer.valueOf(id));
		InwardEntry theEntry = null;
		if (result.isPresent()) {
			theEntry = result.get();
		} else {
			throw new RuntimeException("Did not find inward id - " + id);
		}
		return theEntry;
	}

	public ResponseEntity<Object> getInwardEntriesByPartyId(int partyId) {
		List<InwardEntry> entities = new ArrayList<>();
		entities = this.inwdEntryRepo.getInwardEntriesByPartyId(Integer.valueOf(partyId));
		return new ResponseEntity(entities.stream().map(inw -> InwardEntry.valueOfResponse(inw)).collect(Collectors.toList()), HttpStatus.OK);
	}

	public void deleteById(int id) {
		this.inwdEntryRepo.deleteById(Integer.valueOf(id));
	}

	public void deleteEntity(InwardEntry entry) {
		this.inwdEntryRepo.delete(entry);
	}

	public boolean isBatchNoPresent(String batchNo) {
		boolean isPresent = false;
		String value = this.inwdEntryRepo.isBatchNoPresent(batchNo);
		if (value != null && value.length() != 0) {
			isPresent = true;
		}
		return isPresent;
	}

	public boolean isCoilNumberPresent(String coilNumber) {
		boolean isPresent = false;
		String value = this.inwdEntryRepo.isCoilNumberPresent(coilNumber);
		if (value != null && value.length() != 0) {
			isPresent = true;
		}
		return isPresent;
	}

	@Override
	public boolean isCustomerBatchIdPresent(String customerBatchId) {
		boolean isPresent = false;
		String value = this.inwdEntryRepo.isCustomerBatchIdPresent(customerBatchId);
		if (value != null && value.length() != 0) {
			isPresent = true;
		}
		return isPresent;
	}

	@Override
	public List<InwardEntry> saveAll(Set<InwardEntry> inwardEntries) {
		return inwdEntryRepo.saveAll(inwardEntries);
	}

	@Override
	public InwardEntry getByInwardEntryId(Integer inwardId) {
		InwardEntry inwardEntry;
		try{
			inwardEntry = inwdEntryRepo.getOne(inwardId);
		}catch (Exception ex){
			throw new RuntimeException("inward with id "+inwardId+" not found");
		}
		return inwardEntry;
	}

	@Override
	public Page<InwardEntry> inwardList(SearchListPageRequest searchListPageRequest) {
		log.info("In findAllWithPagination page ");
		Pageable pageable = null;
		if (searchListPageRequest.getSortColumn() != null && searchListPageRequest.getSortColumn().length() > 0
				&& searchListPageRequest.getSortOrder() != null && searchListPageRequest.getSortOrder().length() > 0
				&& "ASC".equalsIgnoreCase(searchListPageRequest.getSortOrder())) {
			pageable = PageRequest.of((searchListPageRequest.getPageNo() - 1), searchListPageRequest.getPageSize(),
					Sort.by(searchListPageRequest.getSortColumn()).ascending());
		} else if (searchListPageRequest.getSortColumn() != null && searchListPageRequest.getSortColumn().length() > 0
				&& searchListPageRequest.getSortOrder() != null && searchListPageRequest.getSortOrder().length() > 0
				&& "DESC".equalsIgnoreCase(searchListPageRequest.getSortOrder())) {
			pageable = PageRequest.of((searchListPageRequest.getPageNo() - 1), searchListPageRequest.getPageSize(),
					Sort.by(searchListPageRequest.getSortColumn()).descending());
		} else {
			pageable = PageRequest.of((searchListPageRequest.getPageNo() - 1), searchListPageRequest.getPageSize(),
					Sort.by("inwardEntryId").descending());
		}
		
		AdminUserEntity adminUserEntity = commonUtil.getUserDetails();
				
		List<Integer> partyIds = null;
		if (!CollectionUtils.isEmpty(adminUserEntity.getUserPartyMap())) {
			partyIds = adminUserEntity.getUserPartyMap().stream().map(UserPartyMap::getPartyId).collect(Collectors.toList());
			log.info("Fetching locations for partyIds: {}", partyIds);
		}
		if (searchListPageRequest.getPartyId() != null && searchListPageRequest.getPartyId().length() > 0) {
			partyIds = new ArrayList<>();
			partyIds.add(Integer.parseInt(searchListPageRequest.getPartyId()));			
		}
		
		List<Integer> locationIds =null;
		if (!CollectionUtils.isEmpty(adminUserEntity.getLocationMap())) {
			locationIds = adminUserEntity.getLocationMap().stream().map(UserLocationMappingEntity::getLocationId).collect(Collectors.toList());
			log.info("Fetching locations for locationIds: {}", locationIds);
		}
		if(searchListPageRequest.getLocationId() >0 ) {
			locationIds=new ArrayList<>();
			locationIds.add(searchListPageRequest.getLocationId());
		}
		Page<InwardEntry> pageResult = inwdEntryRepo.findAllInwardList(searchListPageRequest.getSearchText(), partyIds,
				locationIds, pageable);
		return pageResult;
	}

	@Override
	public Page<InwardEntry> partywiselist(SearchListPageRequest searchListPageRequest) {
		log.info("In findAllPartyWiseWithPagination page ");
		if (searchListPageRequest.getPageNo() == null || searchListPageRequest.getPageNo() < 1) {
			searchListPageRequest.setPageNo(1);
		}
		String sortProperty = PARTYWISE_SORT_COLUMNS.get(
				searchListPageRequest.getSortColumn() != null ? searchListPageRequest.getSortColumn().trim() : "");
		Sort sort;
		if (sortProperty != null && "ASC".equalsIgnoreCase(searchListPageRequest.getSortOrder())) {
			sort = Sort.by(sortProperty).ascending();
		} else if (sortProperty != null && "DESC".equalsIgnoreCase(searchListPageRequest.getSortOrder())) {
			sort = Sort.by(sortProperty).descending();
		} else {
			if (searchListPageRequest.getSortColumn() != null && !searchListPageRequest.getSortColumn().isEmpty()
					&& sortProperty == null) {
				log.warn("Unsupported sortColumn '{}' for partywiselist, using default sort",
						searchListPageRequest.getSortColumn());
			}
			sort = Sort.by("inwardEntryId").descending();
		}
		Pageable pageable = PageRequest.of((searchListPageRequest.getPageNo() - 1),
				searchListPageRequest.getPageSize(), sort);
		AdminUserEntity adminUserEntity = commonUtil.getUserDetails();
		
		List<Integer> partyIds = null;
		if (!CollectionUtils.isEmpty(adminUserEntity.getUserPartyMap())) {
			partyIds = adminUserEntity.getUserPartyMap().stream().map(UserPartyMap::getPartyId).collect(Collectors.toList());
			log.info("Fetching locations for partyIds: {}", partyIds);
		}
		if (searchListPageRequest.getPartyId() != null && searchListPageRequest.getPartyId().length() > 0) {
			partyIds = new ArrayList<>();
			partyIds.add(Integer.parseInt(searchListPageRequest.getPartyId()));			
		}
		
		List<Integer> locationIds =null;
		if (!CollectionUtils.isEmpty(adminUserEntity.getLocationMap())) {
			locationIds = adminUserEntity.getLocationMap().stream().map(UserLocationMappingEntity::getLocationId).collect(Collectors.toList());
			log.info("Fetching locations for locationIds: {}", locationIds);
		}
		if(searchListPageRequest.getLocationId() >0 ) {
			locationIds=new ArrayList<>();
			locationIds.add(searchListPageRequest.getLocationId());
		}
		Page<InwardEntry> pageResult = inwdEntryRepo.findAll(searchListPageRequest.getSearchText(), partyIds, locationIds, pageable);
		return pageResult;
	}
	
	@Override
	public Object[] getPartyWeightTotals(Integer partyId) {
		List<Object[]> result = inwdEntryRepo.getPartyWeightTotals(partyId);
		if (result == null || result.isEmpty()) {
			return new Object[] { 0, 0 };
		}
		return result.get(0);
	}

	/**
	 * Sortable fields of the party wise register (native query columns). Keys are the request's sortColumn,
	 * lower-cased; the older frontend keys (fThickness, status.statusName, ...) are kept working.
	 */
	private static final Map<String, String> LOCATIONWISE_SORT_COLUMNS = new HashMap<>();
	/** Same for the ENDUSER login view (fewer columns available). */
	private static final Map<String, String> ENDUSER_SORT_COLUMNS = new HashMap<>();
	/** Inward list (POST /inwardlist): coil number, customer batch id, thickness, width, net weight, end user, created on. */
	private static final Map<String, String> INWARDLIST_SORT_COLUMNS = new HashMap<>();
	static {
		for (Map<String, String> m : java.util.Arrays.asList(LOCATIONWISE_SORT_COLUMNS, ENDUSER_SORT_COLUMNS)) {
			m.put("coilnumber", "coilnumber");
			m.put("customerbatchid", "customerbatchid");
			m.put("status", "statusname");
			m.put("statusname", "statusname");
			m.put("status.statusname", "statusname");
			m.put("inwardstatus", "statusname");
			m.put("thickness", "fthickness");
			m.put("fthickness", "fthickness");
			m.put("width", "fwidth");
			m.put("fwidth", "fwidth");
			m.put("length", "flength");
			m.put("flength", "flength");
			m.put("inwardentryid", "inwardentryid");
			m.put("createdon", "createdon");
			m.put("createdOn", "createdon");
			m.put("created_on", "createdon");
		}
		LOCATIONWISE_SORT_COLUMNS.put("material.description", "matdesc");
		LOCATIONWISE_SORT_COLUMNS.put("instockweight", "in_stock_weight");
		LOCATIONWISE_SORT_COLUMNS.put("noofpieces", "noofpieces");
		LOCATIONWISE_SORT_COLUMNS.put("actualnoofpieces", "noofpieces");
		ENDUSER_SORT_COLUMNS.put("materialdesc", "material_desc");

		INWARDLIST_SORT_COLUMNS.put("coilnumber", "coilnumber");
		INWARDLIST_SORT_COLUMNS.put("customerbatchid", "customerbatchid");
		INWARDLIST_SORT_COLUMNS.put("thickness", "fthickness");
		INWARDLIST_SORT_COLUMNS.put("fthickness", "fthickness");
		INWARDLIST_SORT_COLUMNS.put("width", "fwidth");
		INWARDLIST_SORT_COLUMNS.put("fwidth", "fwidth");
		INWARDLIST_SORT_COLUMNS.put("netweight", "netweight");
		INWARDLIST_SORT_COLUMNS.put("fquantity", "netweight");
		INWARDLIST_SORT_COLUMNS.put("enduser", "endusername");
		INWARDLIST_SORT_COLUMNS.put("endusername", "endusername");
		INWARDLIST_SORT_COLUMNS.put("endusertagname", "endusername");
		// response field names of InwardEntryResponseDto (what a table column's dataIndex would send)
		INWARDLIST_SORT_COLUMNS.put("endusertagsentity", "endusername");
		INWARDLIST_SORT_COLUMNS.put("endusertagsentity.tagname", "endusername");
		INWARDLIST_SORT_COLUMNS.put("inwardentryid", "inwardentryid");
		INWARDLIST_SORT_COLUMNS.put("createdon", "createdon");
		INWARDLIST_SORT_COLUMNS.put("createdOn", "createdon");
	}

	/** Pageable with a whitelisted sort column (ASC/DESC or ascend/descend); default / tie-breaker: latest inward first. */
	private Pageable partywisePageable(SearchListPageRequest req, Map<String, String> sortColumns) {
		if (req.getPageNo() == null || req.getPageNo() < 1) {
			req.setPageNo(1);
		}
		int pageSize = req.getPageSize() != null && req.getPageSize() > 0 ? req.getPageSize() : 15;
		Sort defaultSort = Sort.by("inwardentryid").descending();
		Sort sort = defaultSort;
		String column = req.getSortColumn() != null ? sortColumns.get(req.getSortColumn().trim().toLowerCase()) : null;
		if (column != null) {
			String order = req.getSortOrder() != null ? req.getSortOrder().trim().toLowerCase() : "";
			Sort columnSort = Sort.by(column);
			columnSort = ("desc".equals(order) || "descend".equals(order)) ? columnSort.descending() : columnSort.ascending();
			sort = "inwardentryid".equals(column) ? columnSort : columnSort.and(defaultSort);
		} else if (req.getSortColumn() != null && !req.getSortColumn().trim().isEmpty()) {
			log.warn("Unsupported sortColumn '{}' for partywiselist, using default sort", req.getSortColumn());
		}
		return PageRequest.of(req.getPageNo() - 1, pageSize, sort);
	}

	@Override
	public Page<Object[]> listAllLocationWiseInwards(SearchListPageRequest req) {
		log.info("In listAllLocationWiseInwards page ");
		return locationWiseInwardPage(req, LOCATIONWISE_SORT_COLUMNS);
	}

	@Override
	public Page<Object[]> inwardListPage(SearchListPageRequest req) {
		log.info("In inwardListPage ");
		return locationWiseInwardPage(req, INWARDLIST_SORT_COLUMNS);
	}

	/** Page of inward ids (party wise register / inward list) with the given sort whitelist. */
	private Page<Object[]> locationWiseInwardPage(SearchListPageRequest req, Map<String, String> sortColumns) {
		AdminUserEntity user = commonUtil.getUserDetails();
		List<Integer> partyIds = wipPartyIds(req, user);
		List<Integer> locationIds;
		if (req.getLocationId() > 0) {
			locationIds = new ArrayList<>();
			locationIds.add(req.getLocationId());
		} else {
			locationIds = wipLocationIds(user);
		}
		return inwdEntryRepo.listAllLocationWiseInwards(
				req.getSearchText() != null ? req.getSearchText().trim() : "",
				req.getStatus(),
				nonEmpty(partyIds), !partyIds.isEmpty(),
				nonEmpty(locationIds), !locationIds.isEmpty(),
				req.getMaterialFilterValue(),
				req.getGradeFilterValue(),
				req.getThicknessMinValue(), req.getThicknessMaxValue(),
				req.getLengthMinValue(), req.getLengthMaxValue(),
				req.getWidthMinValue(), req.getWidthMaxValue(),
				req.getAgeingMinValue(), req.getAgeingMaxValue(),
				req.getScInwardIdFilter(),
				req.getBatchNoFilter(),
				partywisePageable(req, sortColumns));
	}

	@Override
	public List<Object[]> partyWiseListDetails(List<Integer> inwardIdList) {
		if (CollectionUtils.isEmpty(inwardIdList)) {
			return new ArrayList<>();
		}
		return inwdEntryRepo.partyWiseListDetails(inwardIdList);
	}

	@Override
	public Page<Object[]> partywiselistEndUserTagWise(SearchListPageRequest searchListPageRequest) {
		log.info("In partywiselistEndUserTagWise page ");
		Pageable pageable = partywisePageable(searchListPageRequest, ENDUSER_SORT_COLUMNS);
		int userId = commonUtil.getUserId();
		Integer endUserTagId = 0;

		List<Object[]> kk = userRepository.getEndUserDetails(userId);
		for (Object[] result : kk) {
			endUserTagId = result[0] != null ? (Integer) result[0] : 0 ;
		}
		Page<Object[]> pageResult = inwdEntryRepo.findAllEndUserTagWiseData(endUserTagId, pageable);
		return pageResult;
	}
	
	@Override
	public Page<InwardEntry> findAllWIPlistWithPagination(int pageNo, int pageSize, String searchText, String partyId) {
		log.info("In findAllWithPagination page ");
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

		Page<InwardEntry> pageResult = inwdEntryRepo.findAllWIP(searchText, partyIds, locationIds, pageable);
		return pageResult;
	}

	/** Sortable WIP list fields: request field name (lower-cased) -> column of the WIP inward query. */
	private static final Map<String, String> WIP_SORT_COLUMNS = new HashMap<>();
	static {
		WIP_SORT_COLUMNS.put("coilnumber", "coilnumber");
		WIP_SORT_COLUMNS.put("customerbatchid", "customerbatchid");
		WIP_SORT_COLUMNS.put("fthickness", "fthickness");
		WIP_SORT_COLUMNS.put("thickness", "fthickness");
		WIP_SORT_COLUMNS.put("fwidth", "fwidth");
		WIP_SORT_COLUMNS.put("width", "fwidth");
		WIP_SORT_COLUMNS.put("age", "coilage");
		WIP_SORT_COLUMNS.put("coilage", "coilage");
	}

	/**
	 * Page request for the WIP list. Sorting is allowed on coil number, customer batch id, thickness, width and age
	 * (sortOrder: ASC/DESC or ascend/descend); anything else falls back to latest inward first.
	 */
	private Pageable wipPageable(SearchListPageRequest req) {
		if (req.getPageNo() == null) {
			req.setPageNo(1);
		}
		Sort defaultSort = Sort.by("inwardentryid").descending();
		Sort sort = defaultSort;
		String column = req.getSortColumn() != null ? WIP_SORT_COLUMNS.get(req.getSortColumn().trim().toLowerCase()) : null;
		String order = req.getSortOrder() != null ? req.getSortOrder().trim().toLowerCase() : "";
		if (column != null) {
			Sort columnSort = Sort.by(column);
			columnSort = ("desc".equalsIgnoreCase(order) || "descend".equalsIgnoreCase(order)) ? columnSort.descending() : columnSort.ascending();
			sort = columnSort.and(defaultSort); // inward id as tie-breaker keeps paging stable
		}
		return PageRequest.of(req.getPageNo() - 1, req.getPageSize(), sort);
	}

	/** Party ids for the WIP list: the requested party, else the user's mapped parties (empty = all). */
	private List<Integer> wipPartyIds(SearchListPageRequest req, AdminUserEntity user) {
		List<Integer> partyIds = new ArrayList<>();
		if (req.getPartyId() != null && req.getPartyId().length() > 0) {
			partyIds.add(Integer.parseInt(req.getPartyId()));
		} else if (!CollectionUtils.isEmpty(user.getUserPartyMap())) {
			partyIds = user.getUserPartyMap().stream().map(UserPartyMap::getPartyId).collect(Collectors.toList());
		}
		return partyIds;
	}

	/** Location ids mapped to the user (empty = all). */
	private List<Integer> wipLocationIds(AdminUserEntity user) {
		if (!CollectionUtils.isEmpty(user.getLocationMap())) {
			return user.getLocationMap().stream().map(UserLocationMappingEntity::getLocationId).collect(Collectors.toList());
		}
		return new ArrayList<>();
	}

	// MySQL rejects "in ()", so an unused filter list gets a dummy value (the flag disables the filter).
	private static List<Integer> nonEmpty(List<Integer> ids) {
		return ids.isEmpty() ? Collections.singletonList(-1) : ids;
	}

	@Override
	public Page<Object[]> listWIPInwards(SearchListPageRequest req) {
		log.info("In listWIPInwards page ");
		AdminUserEntity user = commonUtil.getUserDetails();
		List<Integer> partyIds = wipPartyIds(req, user);
		List<Integer> locationIds = wipLocationIds(user);
		return inwdEntryRepo.listWIPInwards(
				req.getSearchText() != null ? req.getSearchText() : "",
				nonEmpty(partyIds), !partyIds.isEmpty(),
				nonEmpty(locationIds), !locationIds.isEmpty(),
				req.getMaterialFilterValue(),
				req.getGradeFilterValue(),
				req.getThicknessMinValue(), req.getThicknessMaxValue(),
				req.getLengthMinValue(), req.getLengthMaxValue(),
				req.getWidthMinValue(), req.getWidthMaxValue(),
				req.getAgeingMinValue(), req.getAgeingMaxValue(),
				req.getScInwardIdFilter(),
				req.getBatchNoFilter(),
				wipPageable(req));
	}

	@Override
	public Page<Object[]> wipInwardIdListPlanId(SearchListPageRequest req) {
		log.info("In wipInwardIdListPlanId page ");
		AdminUserEntity user = commonUtil.getUserDetails();
		List<Integer> partyIds = wipPartyIds(req, user);
		List<Integer> locationIds = wipLocationIds(user);
		return inwdEntryRepo.wipInwardIdListPlanId(
				req.getSearchText(),
				req.getStatus(),
				nonEmpty(partyIds), !partyIds.isEmpty(),
				nonEmpty(locationIds), !locationIds.isEmpty(),
				wipPageable(req));
	}

	@Override
	public List<Object[]> wipListNewQuery(List<Integer> inwardIdList) {
		if (CollectionUtils.isEmpty(inwardIdList)) {
			return new ArrayList<>();
		}
		return inwdEntryRepo.wipListNewQuery(inwardIdList);
	}

	@Override
	public List<Object[]> wipListNewQueryWithPlanId(String searchText) {
		return inwdEntryRepo.wipListNewQueryWithPlanId(searchText);
	}

	@Override
	public Map<String, String> getWipQtyByCoilNumbers(List<String> coilNumbers) {
		Map<String, String> wipQtyMap = new HashMap<>();
		if (CollectionUtils.isEmpty(coilNumbers)) {
			return wipQtyMap;
		}
		List<Object[]> rows = stockSummaryReportViewRepository.findWipQtyByCoilNumbers(coilNumbers);
		for (Object[] row : rows) {
			if (row[0] != null) {
				// putIfAbsent: keep the first value if the view returns duplicate coil rows
				wipQtyMap.putIfAbsent((String) row[0], row[1] != null ? row[1].toString() : null);
			}
		}
		return wipQtyMap;
	}

	@Override
	public Map<String, String> getWipQtyByCoilNumbersFromBaseTables(List<String> coilNumbers) {
		Map<String, String> wipQtyMap = new HashMap<>();
		if (CollectionUtils.isEmpty(coilNumbers)) {
			return wipQtyMap;
		}
		for (Object[] row : inwdEntryRepo.wipQtyByCoilNumbers(coilNumbers)) {
			if (row[0] != null) {
				// putIfAbsent: keep the first value if a coil number appears on more than one inward
				wipQtyMap.putIfAbsent((String) row[0], row[1] != null ? row[1].toString() : null);
			}
		}
		return wipQtyMap;
	}

	@Override
	public List<InwardEntryResponseDto> findAllInwards() {
		return inwdEntryRepo.findAll().stream()
				.map(inw -> InwardEntry.valueOfResponse(inw)).collect(Collectors.toList());
	}

	@Override
	public List<InwardEntry> findInwardByPartyId(Integer partyId) {
		return inwdEntryRepo.findInwardByPartyId(partyId);
	}

	@Override
	public List<InwardEntry> getAllEntriesPwr() {
		return inwdEntryRepo.findAll().stream()
				.filter(inwardEntry -> inwardEntry.getStatus().getStatusId() != 4 && inwardEntry.getStatus().getStatusId() != 5)
				.peek(inwardEntry -> inwardEntry.getInstructions().stream().filter(ins -> ins.getStatus().getStatusId() != 4 &&
						ins.getStatus().getStatusId() != 5)).collect(Collectors.toList());
	}

	@Override
	public List<InwardEntry> findDeliveryItemsByInstructionIds(List<Integer> instructionIds) {
		return inwdEntryRepo.findDeliveryItemsByInstructionIds(instructionIds);
	}

	@Override
	public InwardEntry getByCoilNumber(String coilNumber) {
		
		Optional<InwardEntry> result = this.inwdEntryRepo.findByCoilNumber(coilNumber);
		InwardEntry theEntry = null;
		if (result.isPresent()) {
			theEntry = result.get();
		} else {
			throw new RuntimeException("Did not find entry with coilNumber - " + coilNumber);
		}
		return theEntry;
	}

	public JSONObject getPlanPDFs(int inwardId) {
		JSONObject finalResp =new JSONObject();
		List<PartDetailsPDFResponse> response = new ArrayList<PartDetailsPDFResponse>();
		List<Object[]> results = this.inwdEntryRepo.getPlanPDFs(inwardId);
		Iterator itr = results.iterator();
		while (itr.hasNext()) {
			PartDetailsPDFResponse kk = new PartDetailsPDFResponse();
			Object result[] = (Object[]) itr.next();
			kk.setId(result[0] != null ? (String) result[0] : null);
			kk.setFileName(result[0] != null ? (String) result[0] : null);
			kk.setPdfS3Url(result[1] != null ? (String) result[1] : null);
			if(kk.getPdfS3Url()!=null && kk.getPdfS3Url().length()>0) {
				kk.setPdfS3Url(awsS3Service.generatePresignedUrl(kk.getFileName()));
			}
			//String qrcodeS3Url =  (result[2] != null ? (String) result[2] : null);
			//if(qrcodeS3Url !=null && qrcodeS3Url.length()>0) {
				//kk.setQrcodeS3Url(awsS3Service.generatePresignedUrl(qrcodeS3Url));			
			//}
			response.add(kk);
		}
		finalResp.put("plan_pdfs", response);
		finalResp.put("inward_pdf", "");
		
		String s3URL = this.inwdEntryRepo.getS3URL(inwardId);
		if(s3URL !=null && s3URL.length()>0) {
			finalResp.put("inward_pdf", awsS3Service.generatePresignedUrl(s3URL) );
		}
		//String qrcodeInwardPdf = this.inwdEntryRepo.getQRCodeS3URL(inwardId);
		//if(qrcodeInwardPdf !=null && qrcodeInwardPdf.length()>0) {
			//finalResp.put("qrcode_inward_pdf", awsS3Service.generatePresignedUrl(qrcodeInwardPdf));
		//}
		//String qrCodeEditFinishS3URL = this.inwdEntryRepo.getQRCodeEditFinishS3URL(inwardId);
		//if(qrCodeEditFinishS3URL !=null && qrCodeEditFinishS3URL.length()>0) {
			//finalResp.put("qrcode_editfinish_pdf", awsS3Service.generatePresignedUrl(qrCodeEditFinishS3URL));
		//}
		
		List<PartDetailsPDFResponse> response2 = new ArrayList<PartDetailsPDFResponse>();
		List<Object[]> result2 = this.inwdEntryRepo.getDCPDFs(inwardId);

		for (Object[] obj2 : result2) {

			PartDetailsPDFResponse kk = new PartDetailsPDFResponse();
			DeliveryDetails partDetails = (DeliveryDetails) obj2[0];
			kk.setId(partDetails.getDeliveryId().toString());
			kk.setFileName(partDetails.getPdfS3Url());
			kk.setPdfS3Url(awsS3Service.generatePresignedUrl(partDetails.getPdfS3Url()));
			response2.add(kk);
		}
		finalResp.put("dc_pdfs", response2);
		
		return finalResp;
	} 

	public JSONObject getLabels(int inwardId, String processType) {
		JSONObject finalResp =new JSONObject();
		finalResp.put("wip_labels", "");
		finalResp.put("inward_label", "");
		finalResp.put("fg_labels", "");
		
		if ("wip".equalsIgnoreCase(processType)) {
			List<PartDetailsLabelsResponse> response = new ArrayList<PartDetailsLabelsResponse>();
			List<Object[]> results = this.inwdEntryRepo.getLabels(inwardId);
			Iterator itr = results.iterator();
			while (itr.hasNext()) {
				PartDetailsLabelsResponse kk = new PartDetailsLabelsResponse();
				Object result[] = (Object[]) itr.next();
				kk.setId(result[0] != null ? (String) result[0] : null);
				kk.setFileName(result[1] != null ? (String) result[1] : null);
				String labelUrl = result[1] != null ? (String) result[1] : null;
				kk.setLabelUrl(labelUrl);
				if (labelUrl != null && labelUrl.length() > 0) {
					kk.setLabelUrl(awsS3Service.generatePresignedUrl(labelUrl));
				}
				response.add(kk);
			}
			finalResp.put("wip_labels", response);
		}
		
		if ("inward".equalsIgnoreCase(processType)) {
			String s3URL = this.inwdEntryRepo.getLabelS3URL(inwardId);
			if (s3URL != null && s3URL.length() > 0) {
				finalResp.put("inward_label", awsS3Service.generatePresignedUrl(s3URL));
			}
		}
			
		if ("fg".equalsIgnoreCase(processType)) {
			List<PartDetailsLabelsResponse> response = new ArrayList<PartDetailsLabelsResponse>();
			List<Object[]> results = this.inwdEntryRepo.getLabels(inwardId);
			Iterator itr = results.iterator();
			while (itr.hasNext()) {
				PartDetailsLabelsResponse kk = new PartDetailsLabelsResponse();
				Object result[] = (Object[]) itr.next();
				kk.setId(result[0] != null ? (String) result[0] : null);
				kk.setFileName(result[2] != null ? (String) result[2] : null);
				kk.setModifiedTime(result[3] != null ? (Date) result[3] : null);
				String labelUrl = result[2] != null ? (String) result[2] : null;
				kk.setLabelUrl(labelUrl);
				if (labelUrl != null && labelUrl.length() > 0) {
					kk.setLabelUrl(awsS3Service.generatePresignedUrl(labelUrl));
				}
				response.add(kk);
			}
			finalResp.put("fg_labels", response);
		}
		return finalResp;
	} 
	public JSONObject getdcpdf(DeliveryPDFRequestDTO req) {
		JSONObject finalResp =new JSONObject();
		List<PartDetailsPDFResponse> response2 = new ArrayList<PartDetailsPDFResponse>();
		List<Object[]> result2 = this.inwdEntryRepo.getDCALLPDFs(req.getDcIds());

		for (Object[] obj2 : result2) {

			PartDetailsPDFResponse kk = new PartDetailsPDFResponse();
			DeliveryDetails partDetails = (DeliveryDetails) obj2[0];
			kk.setId(partDetails.getDeliveryId().toString());
			kk.setFileName(partDetails.getPdfS3Url());
			kk.setPdfS3Url(awsS3Service.generatePresignedUrl(partDetails.getPdfS3Url()));
			response2.add(kk);
		}
		finalResp.put("dc_pdfs", response2);
		
		return finalResp;
	} 

	@Override
	public QRCodeResponse getInwardQRCodeDetails(int inwardEntryId) {
		List<Object[]> packetsList = inwdEntryRepo.getQRCodeDetails(inwardEntryId);
		QRCodeResponse resp = new QRCodeResponse();

		for (Object[] result : packetsList) {
			resp.setCoilNo(result[0] != null ? (String) result[0] : null);
			resp.setCustomerBatchNo(result[1] != null ? (String) result[1] : null);
			resp.setMaterialDesc(result[2] != null ? (String) result[2] : null);
			resp.setMaterialGrade( result[3] != null ? (String) result[3] : null);
			
			Double fThickness = result[4] != null ? (Double) result[4]: 0.00;
			Double netWeight  =  result[5] != null ? (Double) result[5] : 0.00;
			Double grossWeight  =  result[6] != null ? (Double) result[6] : 0.00;
			Double fWidth =  result[7] != null ? (Double) result[7] : 0.00;
			Double fLength  =  result[8] != null ? (Double) result[8] : 0.00;
			resp.setReceivedDate( result[9] != null ? (String) result[9] : (String) result[10]);
			resp.setMotherCoilNo( result[11] != null ? (String) result[11] : "");
			resp.setPartyName( result[12] != null ? (String) result[12] : "");
			resp.setCoilBatchNo(result[13] != null ? (String) result[13] : "");
			resp.setCustomerInvoiceNo(result[14] != null ? (String) result[14] : "");
			resp.setCompanyName(result[15] != null ? (String) result[15] : "");
			resp.setCompanyEmail(result[16] != null ? (String) result[16] : "");
			resp.setInwardType(result[17] != null ? (String) result[17] : "Coil");

			resp.setFthickness(decfor.format(fThickness));
			resp.setFwidth(decfor.format(fWidth));
			resp.setFweight(decfor.format(netWeight));
			resp.setGrossWeight(decfor.format(grossWeight));
			resp.setFlength( decfor.format(fLength));
		}
		return resp;
	}

	@Override
	public void updateQRCodeS3InwardPDF(String inwardId, String url) {
		inwdEntryRepo.updateQRCodeS3InwardPDF(Integer.parseInt(inwardId), url);
	}
	@Override
	public void updateQRCodeEditFinish(String inwardId, String url) {
		inwdEntryRepo.updateQRCodeEditFinish( Integer.parseInt(inwardId), url);
	}
	
	@Override
	public void updateS3InwardLabelPDF(Integer inwardId, String url) {
		inwdEntryRepo.updateS3InwardLabelPDF(inwardId, url);
	}
	
	@Override
	public void updateStockTrasferSeq(Integer inwardId, Integer coilseq) {
		inwdEntryRepo.updateStockTrasferSeq(inwardId, coilseq);
	}

	@Override
	public List<InwardEntry> findInwardByDeliveryId(Integer id) {
		return inwdEntryRepo.findInwardByDeliveryId(id);
	}
	
	

}
