package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.EndUserTagsEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;

@Repository
public interface EndUserTagsRepository extends JpaRepository<EndUserTagsEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or pc.companyId is null or pc.companyId = " + CompanyFilter.ID + ") ";

	@Query("select pc from EndUserTagsEntity pc where pc.tagId in :tagIds and " + COMPANY)
	List<EndUserTagsEntity> findAllByTagIdIn(@Param("tagIds") List<Integer> tagIds);

	@Query("select pc from EndUserTagsEntity pc where pc.tagName in (:tagNames) and " + COMPANY)
	Set<EndUserTagsEntity> findAllByTagNameIn(@Param("tagNames") List<String> tagNames);

	@Query("select pc from EndUserTagsEntity pc where pc.tagName = :tagName and " + COMPANY)
	EndUserTagsEntity findByTagName(@Param("tagName") String tagName);

	@Query("select pc from EndUserTagsEntity pc left join fetch pc.parties p where p.nPartyId = :partyId and " + COMPANY)
	List<EndUserTagsEntity> findByPartyId(@Param("partyId") Integer partyId);
}
