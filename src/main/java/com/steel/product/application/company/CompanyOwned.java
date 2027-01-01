package com.steel.product.application.company;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * A record that belongs to a company (company_id column). Saves and updates get the company from
 * {@link CompanyInterceptor}; reads are limited by {@link CompanyRepository} and by the conditions in {@link CompanyFilter}.
 */
public interface CompanyOwned {

	/** Used in where conditions only, not sent in API responses. */
	@JsonIgnore
	Integer getCompanyId();

	void setCompanyId(Integer companyId);
}
