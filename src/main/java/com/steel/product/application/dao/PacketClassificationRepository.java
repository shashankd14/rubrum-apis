package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.PacketClassification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Set;

@Repository
public interface PacketClassificationRepository extends JpaRepository<PacketClassification, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or pc.companyId is null or pc.companyId = " + CompanyFilter.ID + ") ";

	@Query("select pc from PacketClassification pc where pc.classificationId in :ids and " + COMPANY)
	List<PacketClassification> findAllByClassificationIdIn(@Param("ids") List<Integer> packetClassificationIds);

	@Query("select pc from PacketClassification pc where pc.classificationName in (:classificationNames) and " + COMPANY)
	Set<PacketClassification> findAllByClassificationNameIn(@Param("classificationNames") List<String> classificationNames);

	@Query("select pc from PacketClassification pc where pc.classificationName = :classificationName and " + COMPANY)
	PacketClassification findByClassificationName(@Param("classificationName") String classificationName);

	@Query("select pc from PacketClassification pc left join fetch pc.parties p where p.nPartyId = :partyId and " + COMPANY)
	List<PacketClassification> findByPartyId(@Param("partyId") Integer partyId);
}
