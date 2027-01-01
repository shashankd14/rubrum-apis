package com.steel.product.application.entity;

import com.steel.product.application.company.CompanyOwned;
import javax.persistence.*;

@Entity
@Table(name = "lamination_charges_static_data")
public class LaminationStaticDataEntity implements CompanyOwned {

	@Id
	@Column(name = "lamination_details_id")
	private Integer laminationDetailsId;

	@Column(name = "lamination_desc")
	private String laminationDetailsDesc;

	@Column(name = "company_id")
	private Integer companyId;

	public Integer getLaminationDetailsId() {
		return laminationDetailsId;
	}

	public void setLaminationDetailsId(Integer laminationDetailsId) {
		this.laminationDetailsId = laminationDetailsId;
	}

	public String getLaminationDetailsDesc() {
		return laminationDetailsDesc;
	}

	public void setLaminationDetailsDesc(String laminationDetailsDesc) {
		this.laminationDetailsDesc = laminationDetailsDesc;
	}

	public Integer getCompanyId() {
		return this.companyId;
	}

	public void setCompanyId(Integer companyId) {
		this.companyId = companyId;
	}
}
