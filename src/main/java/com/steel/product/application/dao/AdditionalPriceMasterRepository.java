package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.AdditionalPriceMasterEntity;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AdditionalPriceMasterRepository extends JpaRepository<AdditionalPriceMasterEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or pc.companyId is null or pc.companyId = " + CompanyFilter.ID + ") ";

	@Query("select pc from AdditionalPriceMasterEntity pc where pc.partyId = :partyId  and pc.processId = :processId and "
			+ " pc.additionalPriceId = :additionalPriceId and :rangeValue between pc.rangeFrom and pc.rangeTo and " + COMPANY)
	List<AdditionalPriceMasterEntity> validateRange(@Param("partyId") Integer partyId, @Param("processId") Integer processId,
			@Param("additionalPriceId") Integer additionalPriceId, @Param("rangeValue") BigDecimal rangeValue);

	Optional<AdditionalPriceMasterEntity> findById(Integer id);

	@Query("select pc from AdditionalPriceMasterEntity pc where pc.partyId = :partyId and " + COMPANY)
	List<AdditionalPriceMasterEntity> findByPartyId(@Param("partyId") Integer partyId);

	@Query("select pc from AdditionalPriceMasterEntity pc where pc.processId = :processId and " + COMPANY)
	List<AdditionalPriceMasterEntity> findByProcessId(@Param("processId") Integer processId);

	@Query("select pc from AdditionalPriceMasterEntity pc where pc.partyId = :partyId and pc.processId = :processId and " + COMPANY)
	List<AdditionalPriceMasterEntity> findByPartyIdAndProcessId(@Param("partyId") Integer partyId, @Param("processId") Integer processId);

	@Query("select pc from AdditionalPriceMasterEntity pc where pc.partyId = :partyId and pc.processId = :processId"
			+ " and pc.additionalPriceId = :additionalPriceId and " + COMPANY)
	List<AdditionalPriceMasterEntity> findByPartyIdAndProcessIdAndAdditionalPriceId(@Param("partyId") Integer partyId, @Param("processId") Integer processId, @Param("additionalPriceId") Integer additionalPriceId);

	//List<AdditionalPriceMasterEntity> findAll();
	
	@Query("select id, partyId, processId, additionalPriceId, rangeFrom, rangeTo, price, createdBy, updatedBy, createdOn, updatedOn, "
            + " (SELECT partyName from Party party where party.nPartyId=pc.partyId) as partyName, "
            + " (SELECT processName from Process process where process.processId=pc.processId) as processName, "
            + " (SELECT priceDesc from AdditionalPriceStaticEntity ap where ap.id = pc.additionalPriceId) as additionalPriceDesc"
			+ " from AdditionalPriceMasterEntity pc where pc.id = :id and " + COMPANY)
	List<Object[]> findById1(@Param("id") Integer id);
	
	
	@Query("select id, partyId, processId, additionalPriceId, rangeFrom, rangeTo, price, createdBy, updatedBy, createdOn, updatedOn, "
            + " (SELECT partyName from Party party where party.nPartyId=pc.partyId) as partyName, "
            + " (SELECT processName from Process process where process.processId=pc.processId) as processName, "
            + " (SELECT priceDesc from AdditionalPriceStaticEntity ap where ap.id = pc.additionalPriceId) as additionalPriceDesc"
			+ " from AdditionalPriceMasterEntity pc where pc.partyId is not null and " + COMPANY)
	List<Object[]> findAll1();
	
}
