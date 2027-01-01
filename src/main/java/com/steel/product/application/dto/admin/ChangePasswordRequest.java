package com.steel.product.application.dto.admin;

import lombok.Data;
import lombok.ToString;

@Data
@ToString(onlyExplicitlyIncluded = true)
public class ChangePasswordRequest {

	/** Optional; when sent it must be the logged-in user. */
	@ToString.Include
	private Integer userId;

	private String oldPassword;

	/** New password. */
	private String password;
}
