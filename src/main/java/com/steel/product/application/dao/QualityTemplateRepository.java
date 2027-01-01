package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.QualityTemplateEntity;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface QualityTemplateRepository extends JpaRepository<QualityTemplateEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or q.companyId is null or q.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_INWARD = " (" + CompanyFilter.ID + " = 0 or product_tblinwardentry.company_id is null or product_tblinwardentry.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY_PACKET = " (" + CompanyFilter.ID + " = 0 or product_instruction.company_id is null or product_instruction.company_id = " + CompanyFilter.ID + ") ";

	@Query("select q from QualityTemplateEntity q where q.templateId = :templateId and " + COMPANY)
	QualityTemplateEntity findByTemplateId(@Param("templateId") Integer templateId);

	@Query("select distinct q from QualityTemplateEntity q where templateName in (select distinct templateName from QualityTemplateEntity where templateId= :templateId) and " + COMPANY)
	List<QualityTemplateEntity> findByTemplateName(@Param("templateId") Integer templateId);

	@Query("select distinct q from QualityTemplateEntity q where q.templateName = :templateName and q.stageName = :stageName and " + COMPANY)
	 QualityTemplateEntity findByTemplateNameAndStageName(@Param("templateName") String templateName,
			@Param("stageName") String stageName);

	@Query("select distinct q from QualityTemplateEntity q where templateName in (select distinct templateName from QualityTemplateEntity where 1=1) and " + COMPANY)
	List<QualityTemplateEntity> findAllTemplates();

	void deleteByTemplateName(@Param("templateName") String templateName);

	@Query(nativeQuery = true, value = "select distinct fthickness from product_tblinwardentry where " + COMPANY_INWARD)
	List<Object[]> getAllThickness();

	@Query(nativeQuery = true, value = "select distinct fwidth from product_tblinwardentry where " + COMPANY_INWARD)
	List<Object[]> getAllWidth();

	@Query(nativeQuery = true, value = "select distinct flength from product_instruction where " + COMPANY_PACKET)
	List<Object[]> getAllLength();
	    
}
