package com.steel.product.application.company;

import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Company of the logged-in user. Static because queries (see {@link CompanyFilter}) and Hibernate call it.
 * Reads admin_user with plain JDBC: it is also called while Hibernate is flushing, when a JPA query is not allowed.
 */
@Component
public class CurrentCompany {

	private static final String CACHE_KEY = CurrentCompany.class.getName() + ".";

	private static JdbcTemplate jdbcTemplate;

	public CurrentCompany(JdbcTemplate jdbcTemplate) {
		CurrentCompany.jdbcTemplate = jdbcTemplate;
	}

	/** Company id of the logged-in user; 0 when nobody is logged in (login, schedulers) or the user has no company. */
	public static int id() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || authentication instanceof AnonymousAuthenticationToken) {
			return 0;
		}
		String userName = authentication.getName();
		// looked up once per request
		RequestAttributes request = RequestContextHolder.getRequestAttributes();
		Object cached = request != null ? request.getAttribute(CACHE_KEY + userName, RequestAttributes.SCOPE_REQUEST) : null;
		if (cached != null) {
			return (Integer) cached;
		}
		List<Integer> companyIds = jdbcTemplate.queryForList("select company_id from admin_user where user_name = ?",
				Integer.class, userName);
		int companyId = companyIds.isEmpty() || companyIds.get(0) == null ? 0 : companyIds.get(0);
		if (request != null) {
			request.setAttribute(CACHE_KEY + userName, companyId, RequestAttributes.SCOPE_REQUEST);
		}
		return companyId;
	}

	/** True if the logged-in user may see the record: same company, a record without company, or a user without company. */
	public static boolean canSee(Object entity) {
		if (!(entity instanceof CompanyOwned)) {
			return true;
		}
		Integer owner = ((CompanyOwned) entity).getCompanyId();
		if (owner == null) {
			return true;
		}
		int companyId = id();
		return companyId == 0 || companyId == owner;
	}
}
