package com.steel.product.application.dao;


import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.steel.product.application.company.CompanyFilter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.steel.product.application.entity.QualityReportEntity;

@Repository
public interface QualityReportRepository extends JpaRepository<QualityReportEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or report.companyId is null or report.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_NATIVE = " (" + CompanyFilter.ID + " = 0 or quality_report.company_id is null or quality_report.company_id = " + CompanyFilter.ID + ") ";

	@Query("select report from QualityReportEntity report where report.inspectionId = :inspectionId and " + COMPANY)
	QualityReportEntity findByInspectionId(@Param("inspectionId") Integer inspectionId);

	@Query(nativeQuery = true, value = "select * from quality_report where coil_number = :coilNumber and " + COMPANY_NATIVE + " limit 1")
	QualityReportEntity findFirstByCoilNumber(@Param("coilNumber") String coilNumber);

}
