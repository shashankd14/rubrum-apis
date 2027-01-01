package com.steel.product.application.dao;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.PackingItemEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PackingItemRepository extends JpaRepository<PackingItemEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or item.companyId is null or item.companyId = " + CompanyFilter.ID + ") ";

	@Query("select item from PackingItemEntity item where item.packingItemId = :packingItemId and " + COMPANY)
	List<PackingItemEntity> findByPackingItemId(@Param("packingItemId") String packingItemId);

}
