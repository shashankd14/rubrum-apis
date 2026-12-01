package com.steel.product.application.entity;

import java.util.Date;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.Table;

import lombok.Getter;
import lombok.Setter;

/**
 * Audit row written for every packet (instruction) removed by /delivery/deleteDC.
 */
@Entity
@Table(name = "product_delivery_delete_audit")
@Getter
@Setter
public class DeliveryDeleteAudit {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "audit_id")
	private Integer auditId;

	@Column(name = "delivery_id")
	private Integer deliveryId;

	@Column(name = "instruction_id")
	private Integer instructionId;

	@Column(name = "inward_id")
	private Integer inwardId;

	@Column(name = "coil_number")
	private String coilNumber;

	@Column(name = "actual_weight")
	private Float actualWeight;

	@Column(name = "fpresent_before")
	private Float fpresentBefore;

	@Column(name = "fpresent_after")
	private Float fpresentAfter;

	@Column(name = "instock_weight_before")
	private Float inStockWeightBefore;

	@Column(name = "instock_weight_after")
	private Float inStockWeightAfter;

	@Column(name = "deleted_by")
	private Integer deletedBy;

	@Column(name = "deleted_on")
	private Date deletedOn;
}
