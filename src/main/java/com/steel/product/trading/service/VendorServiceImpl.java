package com.steel.product.trading.service;

import com.steel.product.trading.exception.TradingErrors;
import com.steel.product.trading.entity.VendorEntity;
import com.steel.product.trading.repository.VendorRepository;
import com.steel.product.trading.request.DeleteRequest;
import com.steel.product.trading.request.SearchRequest;
import com.steel.product.trading.request.VendorRequest;

import lombok.extern.log4j.Log4j2;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;

@Service
@Log4j2
public class VendorServiceImpl implements VendorService {

	@Autowired
	VendorRepository vendorRepository;

	@Autowired
	SharedContactAddressService sharedContactAddressService;
	
	@Override
	@Transactional
	public ResponseEntity<Object> save(VendorRequest vendorRequest) {
		log.debug("In vendorsave page ");
		ResponseEntity<Object> response = null;
		HttpHeaders header = new HttpHeaders();
		header.set("Content-Type", "application/json");
		String message="Vendor details saved successfully..! ";
		try {
			VendorEntity vendorEntity = new VendorEntity();
			BeanUtils.copyProperties(vendorRequest, vendorEntity, "additionalContacts", "additionalAddresses");
			vendorEntity.setIsDeleted(false);
			if (vendorEntity.getVendorId() != null && vendorEntity.getVendorId() > 0) {
				VendorEntity oldEntity = null;

				Optional<VendorEntity> kk = vendorRepository.findById(vendorEntity.getVendorId());
				if (kk.isPresent()) {
					oldEntity = kk.get();
				}
				if(oldEntity!=null && oldEntity.getVendorId()>0) {
					
					List<VendorEntity> testItemName = vendorRepository.findByVendorName( vendorEntity.getVendorName(), oldEntity.getVendorId());
					if(testItemName!=null && testItemName.size()>0) {
						return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Entered Vendor Name already used\"}", header, HttpStatus.CONFLICT);
					}
					// Only a changed GST is checked, so older records that already share one can still be edited.
					if (!gst(vendorEntity.getGstNumber()).equals(gst(oldEntity.getGstNumber()))) {
						ResponseEntity<Object> duplicate = duplicateGst(vendorEntity.getGstNumber(), oldEntity.getVendorId());
						if (duplicate != null) return duplicate;
					}
					vendorEntity.setUpdatedBy( vendorRequest.getUserId());
					vendorEntity.setUpdatedOn(new Date());
					vendorEntity.setCreatedBy(oldEntity.getCreatedBy());
					vendorEntity.setCreatedOn(oldEntity.getCreatedOn());
					message="Vendor details updated successfully..! ";
				} else {
					return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Please enter valid data\"}", header, HttpStatus.BAD_REQUEST);
				}
			} else {
				List<VendorEntity> testItemName = vendorRepository.findByVendorName(vendorEntity.getVendorName());
				if(testItemName!=null && testItemName.size()>0) {
					return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Entered Vendor Name already used\"}", header, HttpStatus.CONFLICT);
				}
				ResponseEntity<Object> duplicate = duplicateGst(vendorEntity.getGstNumber(), null);
				if (duplicate != null) return duplicate;
				vendorEntity.setCreatedBy(vendorRequest.getUserId());
				vendorEntity.setCreatedOn(new Date());
			}
			vendorEntity = vendorRepository.save(vendorEntity);
			sharedContactAddressService.syncContacts(
					"VENDOR", vendorEntity.getVendorId(),
					vendorRequest.getAdditionalContacts(), vendorRequest.getUserId());
			sharedContactAddressService.syncAddresses(
					"VENDOR", vendorEntity.getVendorId(),
					vendorRequest.getAdditionalAddresses(), vendorRequest.getUserId());
			response = new ResponseEntity<>("{\"status\": \"success\", \"message\": \""+message+" \"}",	new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
			response = TradingErrors.failure("save the vendor", e);
		}
		return response;
	}

	private static String gst(String value) {
		return value == null ? "" : value.trim().toUpperCase();
	}

	/** The error to return when another active vendor has this GST number; null when it is free or blank. */
	private ResponseEntity<Object> duplicateGst(String gstNumber, Integer ownId) {
		String gst = gst(gstNumber);
		if (gst.isEmpty()) return null;
		for (VendorEntity other : vendorRepository.findByGstNumber(gst)) {
			if (!other.getVendorId().equals(ownId)) {
				return TradingErrors.body(HttpStatus.CONFLICT, "GST number " + gst + " is already used by vendor " + other.getVendorName() + ".", null);
			}
		}
		return null;
	}

	/** Sortable list columns and the entity property each orders by. */
	private static final java.util.Map<String, String> VENDOR_SORT;
	static {
		java.util.Map<String, String> sort = new java.util.HashMap<>();
		sort.put("vendorDetails", "vendorName");
		sort.put("name", "vendorName");
		sort.put("contact", "contactName");
		sort.put("gst", "gstNumber");
		sort.put("location", "city");
		VENDOR_SORT = java.util.Collections.unmodifiableMap(sort);
	}

	@Override
	public Page<VendorEntity> getVendorList(SearchRequest searchListPageRequest) {
		log.debug("In getVendorList page ");
		Pageable pageable = ListSort.page(searchListPageRequest.getPageNo(), searchListPageRequest.getPageSize(),
				searchListPageRequest.getSortColumn(), searchListPageRequest.getSortOrder(), VENDOR_SORT, Sort.by("vendorId").descending());

		if (searchListPageRequest.getSearchText() != null && searchListPageRequest.getSearchText().length() > 0) {
			Page<VendorEntity> pageResult = vendorRepository.findAllWithSearchText(searchListPageRequest.getSearchText(), pageable);
			pageResult.forEach(this::populateAdditionalDetails);
			return pageResult;
		} else {
			Page<VendorEntity> pageResult = vendorRepository.findAll(pageable);
			pageResult.forEach(this::populateAdditionalDetails);
			return pageResult;
		}
	}

	@Override
	public VendorEntity findByVendorId(Integer id) {
		log.debug("In findByVendorId page ");
		Optional<VendorEntity> kk = vendorRepository.findByVendorIdAndIsDeleted(id, false);
		VendorEntity categoryEntity = null;
		if (kk.isPresent()) {
			categoryEntity = kk.get();
			populateAdditionalDetails(categoryEntity);
		}
		return categoryEntity;
	}

	@Override
	public ResponseEntity<Object> vendorDelete(DeleteRequest deleteRequest) {
		log.debug("In vendorDelete page ");
		ResponseEntity<Object> response = null;
		HttpHeaders header = new HttpHeaders();
		header.set("Content-Type", "application/json");
		
		try {
			vendorRepository.deleteData(deleteRequest.getIds(), deleteRequest.getUserId());
			response = new ResponseEntity<>("{\"status\": \"success\", \"message\": \"Selected vendor has been deleted successfully..! \"}", new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			response = TradingErrors.failure("delete the selected vendors", e);
		}
		return response;
	}

	private void populateAdditionalDetails(VendorEntity vendor) {
		vendor.setAdditionalContacts(sharedContactAddressService.getContacts("VENDOR", vendor.getVendorId()));
		vendor.setAdditionalAddresses(sharedContactAddressService.getAddresses("VENDOR", vendor.getVendorId()));
	}

}
