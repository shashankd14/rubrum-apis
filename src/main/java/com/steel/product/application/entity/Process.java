package com.steel.product.application.entity;

import java.util.List;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.OneToMany;
import javax.persistence.Table;

import com.steel.product.application.dto.process.ProcessDto;

@Entity
@Table(name = "product_process")
public class Process {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "processid")
    private int processId;

    @Column(name = "processname")
    private String processName;

    @OneToMany(mappedBy = "process")
    private List<Rates> rates; 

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
 
}
