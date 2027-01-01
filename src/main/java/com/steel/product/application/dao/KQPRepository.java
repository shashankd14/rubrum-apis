package com.steel.product.application.dao;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.KQPEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface KQPRepository extends JpaRepository<KQPEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY_NATIVE = " (" + CompanyFilter.ID + " = 0 or quality_kqp_dtls.company_id is null or quality_kqp_dtls.company_id = " + CompanyFilter.ID + ") ";
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or kqp.companyId is null or kqp.companyId = " + CompanyFilter.ID + ") ";

	@Query(value = "select * from quality_kqp_dtls where kqp_name = :kqpName and " + COMPANY_NATIVE + " limit 1", nativeQuery = true)
	KQPEntity findFirstByKqpName(@Param("kqpName") String kqpName);
	
	@Query("select kqp from KQPEntity kqp where kqp.kqpId = :kqpId and " + COMPANY)
	KQPEntity findByKqpId(@Param("kqpId") int kqpId);
}
