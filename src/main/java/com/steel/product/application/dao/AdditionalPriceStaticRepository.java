package com.steel.product.application.dao;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.AdditionalPriceStaticEntity;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AdditionalPriceStaticRepository extends JpaRepository<AdditionalPriceStaticEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or ap.companyId is null or ap.companyId = " + CompanyFilter.ID + ") ";

	
	@Query("select ap from AdditionalPriceStaticEntity ap where ap.processId = :processId and " + COMPANY)
	List<AdditionalPriceStaticEntity> findByProcessId(@Param("processId") Integer processId);

}
