package com.steel.product.application.entity;

import com.steel.product.application.company.CompanyOwned;
import lombok.Data;
import lombok.ToString;

import javax.persistence.*;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Entity
@Table(name = "packing_bucket_child")
@Data
@ToString
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class PackingBucketChildEntity implements CompanyOwned {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "id")
	private Integer id;

	@Column(name = "bucket_id")
	private Integer bucketId;
	
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "item_id")
	private PackingItemEntity itemEntity=new PackingItemEntity();

	@Column(name = "company_id")
	private Integer companyId;
	
	

}