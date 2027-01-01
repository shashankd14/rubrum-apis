package com.steel.product.application.dao;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.Material;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface MaterialDescriptionRepository extends JpaRepository<Material, Integer> {

    // own company, or no company (see CompanyFilter)
    String COMPANY = " (" + CompanyFilter.ID + " = 0 or mat.companyId is null or mat.companyId = " + CompanyFilter.ID + ") ";

    @Query("select mat from Material mat where mat.description = :description and " + COMPANY)
    Material findByDescription(@Param("description") String description);
}
