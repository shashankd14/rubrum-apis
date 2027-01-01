package com.steel.product.application.entity;

import com.steel.product.application.company.CompanyOwned;
import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;

@Entity
@Table(name = "product_tblinwarddocs")
public class InwardDoc implements CompanyOwned {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	@Column(name = "docid")
	private int docId;

	@Column(name = "docurl")
	private String docUrl;

	@ManyToOne(fetch = FetchType.EAGER)
	@JoinColumn(name = "inwardid")
	private InwardEntry inwardEntry;

	@Column(name = "company_id")
	private Integer companyId;

	public int getDocId() {
		return docId;
	}

	public void setDocId(int docId) {
		this.docId = docId;
	}

	public String getDocUrl() {
		return docUrl;
	}

	public void setDocUrl(String docUrl) {
		this.docUrl = docUrl;
	}

	public InwardEntry getInwardEntry() {
		return inwardEntry;
	}

	public void setInwardEntry(InwardEntry inwardEntry) {
		this.inwardEntry = inwardEntry;
	}

	@Override
	public String toString() {
		return "InwardDoc [docId=" + docId + ", docUrl=" + docUrl + ", inwardEntry=" + inwardEntry + "]";
	}

	public Integer getCompanyId() {
		return this.companyId;
	}

	public void setCompanyId(Integer companyId) {
		this.companyId = companyId;
	}
}
