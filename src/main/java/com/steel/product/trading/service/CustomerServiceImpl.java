package com.steel.product.trading.service;

import com.steel.product.trading.exception.TradingErrors;
import com.steel.product.trading.entity.CustomerEntity;
import com.steel.product.trading.repository.CustomerRepository;
import com.steel.product.trading.request.DeleteRequest;
import com.steel.product.trading.request.SearchRequest;
import com.steel.product.trading.request.CustomerRequest;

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
public class CustomerServiceImpl implements CustomerService {

	@Autowired
	CustomerRepository customerRepository;

	@Autowired
	SharedContactAddressService sharedContactAddressService;
	
	@Override
	@Transactional
	public ResponseEntity<Object> save(CustomerRequest customerRequest) {
		log.debug("In CustomerSave page ");
		ResponseEntity<Object> response = null;
		HttpHeaders header = new HttpHeaders();
		header.set("Content-Type", "application/json");
		String message="Customer details saved successfully..! ";
		try {
			CustomerEntity customerEntity = new CustomerEntity();
			BeanUtils.copyProperties(customerRequest, customerEntity, "additionalContacts", "additionalAddresses");
			customerEntity.setIsDeleted(false);
			if (customerEntity.getCustomerId() != null && customerEntity.getCustomerId() > 0) {
				CustomerEntity oldEntity = null;

				Optional<CustomerEntity> kk = customerRepository.findById(customerEntity.getCustomerId());
				if (kk.isPresent()) {
					oldEntity = kk.get();
				}
				if(oldEntity!=null && oldEntity.getCustomerId()>0) {
					
					List<CustomerEntity> testItemName = customerRepository.findByCustomerName( customerEntity.getCustomerName(), oldEntity.getCustomerId());
					if(testItemName!=null && testItemName.size()>0) {
						return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Entered Customer Name already used\"}", header, HttpStatus.CONFLICT);
					}
					// Only a changed GST is checked, so older records that already share one can still be edited.
					if (!gst(customerEntity.getGstNumber()).equals(gst(oldEntity.getGstNumber()))) {
						ResponseEntity<Object> duplicate = duplicateGst(customerEntity.getGstNumber(), oldEntity.getCustomerId());
						if (duplicate != null) return duplicate;
					}
					customerEntity.setUpdatedBy( customerRequest.getUserId());
					customerEntity.setUpdatedOn(new Date());
					customerEntity.setCreatedBy(oldEntity.getCreatedBy());
					customerEntity.setCreatedOn(oldEntity.getCreatedOn());
					message="Customer details updated successfully..! ";
				} else {
					return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Please enter valid data\"}", header, HttpStatus.BAD_REQUEST);
				}
			} else {
				List<CustomerEntity> testItemName = customerRepository.findByCustomerName(customerEntity.getCustomerName());
				if(testItemName!=null && testItemName.size()>0) {
					return new ResponseEntity<>("{\"status\": \"fail\", \"message\": \"Entered Customer Name already used\"}", header, HttpStatus.CONFLICT);
				}
				ResponseEntity<Object> duplicate = duplicateGst(customerEntity.getGstNumber(), null);
				if (duplicate != null) return duplicate;
				customerEntity.setCreatedBy(customerRequest.getUserId());
				customerEntity.setCreatedOn(new Date());
			}
			customerEntity = customerRepository.save(customerEntity);
			sharedContactAddressService.syncContacts(
					"CUSTOMER", customerEntity.getCustomerId(),
					customerRequest.getAdditionalContacts(), customerRequest.getUserId());
			sharedContactAddressService.syncAddresses(
					"CUSTOMER", customerEntity.getCustomerId(),
					customerRequest.getAdditionalAddresses(), customerRequest.getUserId());
			response = new ResponseEntity<>("{\"status\": \"success\", \"message\": \""+message+" \"}",	new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
			response = TradingErrors.failure("save the customer", e);
		}
		return response;
	}

	private static String gst(String value) {
		return value == null ? "" : value.trim().toUpperCase();
	}

	/** The error to return when another active customer has this GST number; null when it is free or blank. */
	private ResponseEntity<Object> duplicateGst(String gstNumber, Integer ownId) {
		String gst = gst(gstNumber);
		if (gst.isEmpty()) return null;
		for (CustomerEntity other : customerRepository.findByGstNumber(gst)) {
			if (!other.getCustomerId().equals(ownId)) {
				return TradingErrors.body(HttpStatus.CONFLICT, "GST number " + gst + " is already used by customer " + other.getCustomerName() + ".", null);
			}
		}
		return null;
	}

	/** Sortable list columns and the entity property each orders by. */
	private static final java.util.Map<String, String> CUSTOMER_SORT;
	static {
		java.util.Map<String, String> sort = new java.util.HashMap<>();
		sort.put("id", "customerId");
		sort.put("name", "customerName");
		sort.put("gst", "gstNumber");
		sort.put("location", "city");
		sort.put("contact", "contactName");
		CUSTOMER_SORT = java.util.Collections.unmodifiableMap(sort);
	}

	@Override
	public Page<CustomerEntity> getCustomerList(SearchRequest searchListPageRequest) {
		log.debug("In getCustomerList page ");
		Pageable pageable = ListSort.page(searchListPageRequest.getPageNo(), searchListPageRequest.getPageSize(),
				searchListPageRequest.getSortColumn(), searchListPageRequest.getSortOrder(), CUSTOMER_SORT, Sort.by("customerId").descending());

		if (searchListPageRequest.getSearchText() != null && searchListPageRequest.getSearchText().length() > 0) {
			Page<CustomerEntity> pageResult = customerRepository.findAllWithSearchText(searchListPageRequest.getSearchText(), pageable);
			pageResult.forEach(this::populateAdditionalDetails);
			return pageResult;
		} else {
			Page<CustomerEntity> pageResult = customerRepository.findAll(pageable);
			pageResult.forEach(this::populateAdditionalDetails);
			return pageResult;
		}
	}

	@Override
	public CustomerEntity findByCustomerId(Integer id) {
		log.debug("In findByCustomerId page ");
		Optional<CustomerEntity> kk = customerRepository.findByCustomerIdAndIsDeleted(id, false);
		CustomerEntity categoryEntity = null;
		if (kk.isPresent()) {
			categoryEntity = kk.get();
			populateAdditionalDetails(categoryEntity);
		}
		return categoryEntity;
	}

	@Override
	public ResponseEntity<Object> customerDelete(DeleteRequest deleteRequest) {
		log.debug("In customerDelete page ");
		ResponseEntity<Object> response = null;
		HttpHeaders header = new HttpHeaders();
		header.set("Content-Type", "application/json");
		
		try {
			customerRepository.deleteData(deleteRequest.getIds(), deleteRequest.getUserId());
			response = new ResponseEntity<>("{\"status\": \"success\", \"message\": \"Selected Customer has been deleted successfully..! \"}", new HttpHeaders(), HttpStatus.OK);
		} catch (Exception e) {
			response = TradingErrors.failure("delete the selected customers", e);
		}
		return response;
	}

	private void populateAdditionalDetails(CustomerEntity customer) {
		customer.setAdditionalContacts(
				sharedContactAddressService.getContacts("CUSTOMER", customer.getCustomerId()));
		customer.setAdditionalAddresses(
				sharedContactAddressService.getAddresses("CUSTOMER", customer.getCustomerId()));
	}
	
}
