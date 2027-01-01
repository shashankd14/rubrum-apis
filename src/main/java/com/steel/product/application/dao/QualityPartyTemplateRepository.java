package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.QualityPartyTemplateEntity;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface QualityPartyTemplateRepository extends JpaRepository<QualityPartyTemplateEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or ins.companyId is null or ins.companyId = " + CompanyFilter.ID + ") ";

	@Query("select ins from QualityPartyTemplateEntity ins where ins.templateEntity.templateId =:templateId and ins.party.nPartyId=:partyId and " + COMPANY)
	List<QualityPartyTemplateEntity> findByPartyIdAndTemplateId(@Param("partyId") Integer partyId,
			@Param("templateId") Integer templateId);

	@Query("select ins from QualityPartyTemplateEntity ins where ins.party.nPartyId=:partyId and " + COMPANY)
	List<QualityPartyTemplateEntity> findByPartyId(@Param("partyId") Integer partyId);	
	
	@Query("select ins from QualityPartyTemplateEntity ins where ins.templateEntity.stageName =:stageName and ins.party.nPartyId=:partyId and " + COMPANY)
	List<QualityPartyTemplateEntity> getByPartyIdAndStageName(@Param("partyId") Integer partyId, @Param("stageName") String stageName);
	
	@Query("select ins from QualityPartyTemplateEntity ins where ins.templateEntity.templateId=:templateId and " + COMPANY)
	List<QualityPartyTemplateEntity> findByTemplateId(@Param("templateId") Integer templateId);	
	
}
