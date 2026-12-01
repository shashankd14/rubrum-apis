package com.steel.product.application.dao;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.steel.product.application.entity.DeliveryDeleteAudit;

@Repository
public interface DeliveryDeleteAuditRepository extends JpaRepository<DeliveryDeleteAudit, Integer> {

	List<DeliveryDeleteAudit> findByDeliveryId(Integer deliveryId);
}
