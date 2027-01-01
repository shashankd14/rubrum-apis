package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.PackingBucketEntity;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface PackingBucketRepository extends JpaRepository<PackingBucketEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or bucket.companyId is null or bucket.companyId = " + CompanyFilter.ID + ") ";
	String COMPANY_CHILD = " (" + CompanyFilter.ID + " = 0 or child.companyId is null or child.companyId = " + CompanyFilter.ID + ") ";

	@Query("select bucket from PackingBucketEntity bucket where bucket.packingBucketId = :packingBucketId and " + COMPANY)
	List<PackingBucketEntity> findByPackingBucketId(@Param("packingBucketId") String packingBucketId);

	@Modifying
	@Transactional
	@Query("delete from PackingBucketChildEntity child where child.bucketId = :bucketId and " + COMPANY_CHILD)
	void deleteByBucketId(@Param("bucketId") Integer partyId);

}
