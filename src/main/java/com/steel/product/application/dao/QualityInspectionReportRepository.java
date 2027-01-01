package com.steel.product.application.dao;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.steel.product.application.company.CompanyFilter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.steel.product.application.entity.QualityInspectionReportEntity;

@Repository
public interface QualityInspectionReportRepository extends JpaRepository<QualityInspectionReportEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or qir.companyId is null or qir.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_NATIVE = " (" + CompanyFilter.ID + " = 0 or quality_inspection_report.company_id is null or quality_inspection_report.company_id = " + CompanyFilter.ID + ") ";

	@Query(nativeQuery = true, value = "select * from quality_inspection_report where coil_no = :coilNo and plan_id = :planId and " + COMPANY_NATIVE + " limit 1")
	QualityInspectionReportEntity findTop1ByCoilNoAndPlanId(@Param("coilNo") String coilNo, @Param("planId") String planId);

	@Query(nativeQuery = true, value = "select * from quality_inspection_report where coil_no = :coilNo and delivery_chalan_no = :deliveryChalanNo and " + COMPANY_NATIVE + " limit 1")
	QualityInspectionReportEntity findTop1ByCoilNoAndDeliveryChalanNo(@Param("coilNo") String coilNo, @Param("deliveryChalanNo") String deliveryChalanNo);

	@Query(nativeQuery = true, value = "select * from quality_inspection_report where coil_no = :coilNo and " + COMPANY_NATIVE + " order by qir_id desc limit 1")
	QualityInspectionReportEntity findTop1ByCoilNoOrderByQirIdDesc(@Param("coilNo") String coilNo);
	
	@Query("select qir from QualityInspectionReportEntity qir where qir.qirId = :qirId and " + COMPANY)
	QualityInspectionReportEntity findByQirId(@Param("qirId") Integer qirId); 
}
