package com.steel.product.application.dto.admin;

import com.steel.product.application.entity.AdminUserEntity;
import com.steel.product.application.entity.UserLocationMappingEntity;
import com.steel.product.application.entity.UserPartyMap;
import com.steel.product.application.entity.UserRoleMap;
import lombok.Data;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** User as sent to the screen: same fields as AdminUserEntity, without password and rawPassword. */
@Data
public class UserResponseDto {

	private int userId;

	private String userName;

	private String firstName;

	private String lastName;

	private String emailId;

	private short enabled;

	private String mobileNo;

	private String userDataVisible;

	private int failLgnCounter;

	private Integer companyId;

	private Date currentLoginTime;

	private Date lastLoginTime;

	private List<UserRoleMap> userRoleMap = new ArrayList<>();

	private List<UserPartyMap> userPartyMap = new ArrayList<>();

	private List<UserLocationMappingEntity> locationMap = new ArrayList<>();

	public static UserResponseDto valueOf(AdminUserEntity user) {
		if (user == null) {
			return null;
		}
		UserResponseDto dto = new UserResponseDto();
		dto.setUserId(user.getUserId());
		dto.setUserName(user.getUserName());
		dto.setFirstName(user.getFirstName());
		dto.setLastName(user.getLastName());
		dto.setEmailId(user.getEmailId());
		dto.setEnabled(user.getEnabled());
		dto.setMobileNo(user.getMobileNo());
		dto.setUserDataVisible(user.getUserDataVisible());
		dto.setFailLgnCounter(user.getFailLgnCounter());
		dto.setCompanyId(user.getCompanyId());
		dto.setCurrentLoginTime(user.getCurrentLoginTime());
		dto.setLastLoginTime(user.getLastLoginTime());
		dto.setUserRoleMap(user.getUserRoleMap());
		dto.setUserPartyMap(user.getUserPartyMap());
		dto.setLocationMap(user.getLocationMap());
		return dto;
	}
}
