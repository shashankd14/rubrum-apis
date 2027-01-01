package com.steel.product.application.dao;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import com.steel.product.application.company.CompanyFilter;
import com.steel.product.application.entity.Status;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StatusRepository extends JpaRepository<Status, Integer> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or st.companyId is null or st.companyId = " + CompanyFilter.ID + ") ";

    @Query("select st from Status st where st.statusId in :statusIds and " + COMPANY)
    List<Status> getByStatusIdIn(@Param("statusIds") List<Integer> statusIds);
}
