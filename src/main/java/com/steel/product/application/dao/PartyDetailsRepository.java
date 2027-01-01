package com.steel.product.application.dao;

import com.steel.product.application.entity.Party;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface PartyDetailsRepository extends JpaRepository<Party, Integer> {

	@Query("SELECT p FROM Party p " +
	       "WHERE (p.isDeleted = false OR p.isDeleted IS NULL) " +
	       "AND p.email1 IS NOT NULL AND TRIM(p.email1) <> '' " +
	       "AND p.dailyReportsList IS NOT NULL AND TRIM(p.dailyReportsList) <> ''  " +
	       "ORDER BY p.nPartyId DESC")
	List<Party> findAllDailyReportParties();

	@Query("select party from Party party where 1=1 order by nPartyId desc")
	List<Party> findAllParties();
	
	// companyId null (user without a company) = no company filter. Parties saved before company_id existed
	// have no company and are shown to every company until one is set.
	@Query("select party from Party party where (:companyId is null or party.companyId is null or party.companyId = :companyId) order by nPartyId desc")
	List<Party> findAllParties(@Param("companyId") Integer companyId);

	@Query("select party from Party party where party.nPartyId in :partyIds and (:companyId is null or party.companyId is null or party.companyId = :companyId) order by nPartyId desc")
	List<Party> findAllParties(@Param("partyIds") List<Integer> partyIds, @Param("companyId") Integer companyId);

	@Query("select party from Party party where (:companyId is null or party.companyId is null or party.companyId = :companyId) order by nPartyId desc")
	Page<Party> findAllParties(Pageable pageable, @Param("companyId") Integer companyId);

	@Query("select party from Party party where party.nPartyId in :partyIds and (:companyId is null or party.companyId is null or party.companyId = :companyId) order by nPartyId desc")
	Page<Party> findAllParties(Pageable pageable, @Param("partyIds") List<Integer> partyIds, @Param("companyId") Integer companyId);

	List<Party> findByPartyName(String partyName);
}
