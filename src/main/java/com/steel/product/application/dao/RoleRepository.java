package com.steel.product.application.dao;

import com.steel.product.application.company.CompanyFilter;
import java.util.List;

import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.PagingAndSortingRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import com.steel.product.application.entity.RoleEntity;

@Transactional(readOnly = false)
public interface RoleRepository extends PagingAndSortingRepository<RoleEntity, Integer>, JpaSpecificationExecutor<RoleEntity> {

	// own company, or no company (see CompanyFilter)
	String COMPANY = " (" + CompanyFilter.ID + " = 0 or re.companyId is null or re.companyId = " + CompanyFilter.ID + ") ";


	@Query("SELECT count(re) FROM RoleEntity re where upper(re.roleName) = upper(:roleName) and " + COMPANY)
	int countByRoleNameIgnoreCase(@Param("roleName") String roleName);
	
	@Query("SELECT MAX(roleId) FROM RoleEntity")
	Integer getLastRoleId();
	
	/** 1 if the logged-in user may change the role: own company, or a role without company. */
	@Query("SELECT count(re) FROM RoleEntity re where re.roleId = :roleId and " + COMPANY)
	long countVisible(@Param("roleId") Integer roleId);

	RoleEntity findByRoleId (int roleId );
	
	void deleteByRoleId (Integer roleId );
	
	@Query("SELECT re.roleName FROM RoleEntity re where re.roleId In(:roleId) and " + COMPANY)
	List<String> findRoleNameByRoleIdIn (@Param("roleId") List<Integer> roleId );
	
	@Query(value = "SELECT nextval('SEQ_ADMIN_ROLE_ID')", nativeQuery =true)
	Integer getNextRoleId();

}
