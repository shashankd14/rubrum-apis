package com.steel.product.application.entity;

import com.steel.product.application.company.CompanyOwned;
import com.steel.product.application.dto.process.ProcessDto;

import javax.persistence.*;
import java.util.List;

@Entity
@Table(name = "product_process")
public class Process implements CompanyOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "processid")
    private int processId;

    @Column(name = "processname")
    private String processName;

    @OneToMany(mappedBy = "process")
    private List<Rates> rates;

    @Column(name = "company_id")
    private Integer companyId;

    public int getProcessId() {
        return processId;
    }

    public void setProcessId(int processId) {
        this.processId = processId;
    }

    public String getProcessName() {
        return processName;
    }

    public void setProcessName(String processName) {
        this.processName = processName;
    }

    public List<Rates> getRates() {
        return rates;
    }

    public void setRates(List<Rates> rates) {
        this.rates = rates;
    }

    public static ProcessDto valueOf(Process process){
        ProcessDto processDto = new ProcessDto();
        processDto.setProcessId(process.getProcessId());
        processDto.setProcessName(process.getProcessName());
        return processDto;
    }

    public Integer getCompanyId() {
        return this.companyId;
    }

    public void setCompanyId(Integer companyId) {
        this.companyId = companyId;
    }
}
