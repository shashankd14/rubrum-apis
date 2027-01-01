package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.MaterialGrade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface MaterialGradeRepository extends JpaRepository<MaterialGrade, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or matg.companyId is null or matg.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_NATIVE = " (" + CompanyFilter.ID + " = 0 or product_material_grades.company_id is null or product_material_grades.company_id = " + CompanyFilter.ID + ") ";

	@Query(nativeQuery = true, value = "select * from product_material_grades where nMatId= :materialId and " + COMPANY_NATIVE)
	List<MaterialGrade> getGradesByMaterialId(@Param("materialId") Integer materialId);

	@Transactional
	@Modifying
	@Query(nativeQuery = true, value = "delete from product_material_grades where nMatId= :materialId and " + COMPANY_NATIVE)
	void deleteGradesByMaterialId(@Param("materialId") Integer materialId);

	@Query("select matg from MaterialGrade matg where matg.gradeName = :gradeName and " + COMPANY)
	MaterialGrade findByGradeName(@Param("gradeName") String gradeName);
	
	@Query("select matg from MaterialGrade matg where matg.parentMaterial.matId = :materialId and upper(gradeName) = upper(:matGradeName) and " + COMPANY)
	List<MaterialGrade> getGradesByMaterialIdName(@Param("materialId") Integer materialId,
			@Param("matGradeName") String matGradeName);

}
