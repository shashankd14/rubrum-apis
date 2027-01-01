package com.steel.product.application.entity;

import com.steel.product.application.company.CompanyOwned;
import javax.persistence.*;

@Entity
@Table(name = "product_instruction_group")
public class InstructionGroup implements CompanyOwned {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "groupid")
    private int groupId;

    @Column(name = "instructioncount")
    private int instructionCount;

    @Column(name = "company_id")
    private Integer companyId;

    public int getGroupId() {
        return groupId;
    }

    public void setGroupId(int groupId) {
        this.groupId = groupId;
    }

    public int getInstructionCount() {
        return instructionCount;
    }

    public void setInstructionCount(int instructionCount) {
        this.instructionCount = instructionCount;
    }

    public Integer getCompanyId() {
        return this.companyId;
    }

    public void setCompanyId(Integer companyId) {
        this.companyId = companyId;
    }
}
