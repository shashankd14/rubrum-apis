package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.steel.product.application.entity.LocationMasterEntity;

public interface LocationMasterRepository extends JpaRepository<LocationMasterEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or l.companyId is null or l.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_NATIVE = " (" + CompanyFilter.ID + " = 0 or location_master.company_id is null or location_master.company_id = " + CompanyFilter.ID + ") ";

	@Query("SELECT l FROM LocationMasterEntity l WHERE (l.isDeleted = false OR l.isDeleted IS NULL) and " + COMPANY + " ORDER BY l.id DESC")
	List<LocationMasterEntity> findAllActive();
	
	@Query("SELECT l FROM LocationMasterEntity l "
		+ " WHERE (:locationIds IS NULL OR l.locationId IN :locationIds) "
		+ " AND (l.isDeleted = false OR l.isDeleted IS NULL) and " + COMPANY 
		+ " ORDER BY l.id DESC")
	List<LocationMasterEntity> findAllLocations(@Param("locationIds") List<Integer> locationIds);

	@Query(value = "SELECT * FROM location_master WHERE location_id = :locationId AND is_deleted = 0 and " + COMPANY_NATIVE, nativeQuery = true)
	Optional<LocationMasterEntity> findByLocationId(@Param("locationId") Integer locationId);

}
