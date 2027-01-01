package com.steel.product.application.dao;

import com.steel.product.application.entity.AdminUserEntity;

import java.util.List;
import java.util.Optional;

import javax.transaction.Transactional;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.CrudRepository;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
@Transactional
public interface UserRepository extends CrudRepository< AdminUserEntity, Integer >
{
    public AdminUserEntity findByUserNameAndEnabled( String userName, short enabled );

    public AdminUserEntity findByEmailId( String email );

    public List< AdminUserEntity > findAllByEnabled( short enabled );

	@Query("select u.userId as userId, u.userName as userName,u.firstName as firstName, u.lastName as lastName from AdminUserEntity u where u.enabled = :enabled")
	List<java.util.Map<String, Object>> findActiveUserMap(@Param("enabled") short enabled);

    public void deleteById( Integer id );

    public Optional<AdminUserEntity> findByUserName( String name );

    public AdminUserEntity findByUserId( Integer userId );

	/** Saved values an edit keeps when the request does not send them. */
	@Query("select u.companyId as companyId, u.password as password, u.rawPassword as rawPassword from AdminUserEntity u where u.userId = :userId")
	List<java.util.Map<String, Object>> findKeptValuesByUserId(@Param("userId") Integer userId);
    
    @Modifying
	@Transactional
	@Query("delete from UserPartyMap where userId = :userId")
	public void deletePartyMapByUserId(@Param("userId") Integer userId );

    @Modifying
	@Transactional
	@Query("delete from UserRoleMap where userId = :userId")
	public void deleteRoleMapByUserId(@Param("userId") Integer userId );
    
    @Query(value = "SELECT enduser_tag_id, user_id FROM admin_user_enduser_mapping where user_id= :userId ", nativeQuery = true)
	public List<Object[]> getEndUserDetails(@Param("userId") Integer userId );
    
}