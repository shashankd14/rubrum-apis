package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.LaminationChargesEntity;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface LaminationChargesRepository extends JpaRepository<LaminationChargesEntity, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or lamcharges.companyId is null or lamcharges.companyId = " + CompanyFilter.ID + ") ";

	@Query("select lamcharges from LaminationChargesEntity lamcharges where lamcharges.partyId = :partyId"
			+ " and lamcharges.laminationDetailsId = :laminationDetailsId and " + COMPANY)
	List<LaminationChargesEntity> findByPartyIdAndLaminationDetailsId(@Param("partyId") Integer partyId, @Param("laminationDetailsId") Integer laminationDetailsId);

	@Query(" select lamcharges.laminationId, lamcharges.partyId, lamcharges.laminationDetailsId, lamcharges.charges, "
			+ " party.partyName, lami.laminationDetailsDesc, lamcharges.createdBy, lamcharges.updatedBy,"
			+ " lamcharges.createdOn, lamcharges.updatedOn "
			+ " from LaminationChargesEntity lamcharges, Party party, LaminationStaticDataEntity lami"
			+ " where lamcharges.partyId = party.nPartyId and lami.laminationDetailsId = lamcharges.laminationDetailsId "
			+ " and lamcharges.partyId = :partyId and " + COMPANY)
	List<Object[]> findByPartyId(@Param("partyId") Integer partyId);

	@Query(" select lamcharges.laminationId, lamcharges.partyId, lamcharges.laminationDetailsId, lamcharges.charges, "
			+ " party.partyName, lami.laminationDetailsDesc, lamcharges.createdBy, lamcharges.updatedBy,"
			+ " lamcharges.createdOn, lamcharges.updatedOn "
			+ " from LaminationChargesEntity lamcharges, Party party, LaminationStaticDataEntity lami"
			+ " where lamcharges.partyId = party.nPartyId and lami.laminationDetailsId = lamcharges.laminationDetailsId "
			+ " and lamcharges.laminationId = :laminationId and " + COMPANY)
	List<Object[]> findByLaminationId(@Param("laminationId") Integer laminationId);

	@Query(" select lamcharges.laminationId, lamcharges.partyId, lamcharges.laminationDetailsId, lamcharges.charges, "
			+ " party.partyName, lami.laminationDetailsDesc, lamcharges.createdBy, lamcharges.updatedBy,"
			+ " lamcharges.createdOn, lamcharges.updatedOn "
			+ " from LaminationChargesEntity lamcharges, Party party, LaminationStaticDataEntity lami"
			+ " where lamcharges.partyId = party.nPartyId and lami.laminationDetailsId = lamcharges.laminationDetailsId and " + COMPANY)
	List<Object[]> findAll1();

}
