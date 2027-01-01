package com.steel.product.application.company;

import java.io.Serializable;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

import org.hibernate.EmptyInterceptor;
import org.hibernate.type.Type;

import com.steel.product.application.entity.AdditionalPriceStaticEntity;
import com.steel.product.application.entity.AdminMenuEntity;
import com.steel.product.application.entity.LaminationStaticDataEntity;
import com.steel.product.application.entity.Process;
import com.steel.product.application.entity.RoleEntity;
import com.steel.product.application.entity.RolePermissionMap;
import com.steel.product.application.entity.Status;

/**
 * Sets company_id on every insert and update of a {@link CompanyOwned} entity, whatever the service or the request put in it.
 * New record: the user's company. Update: the saved company is kept; a record without a company gets the user's.
 */
public class CompanyInterceptor extends EmptyInterceptor {

	private static final long serialVersionUID = 1L;

	private static final String COMPANY_ID = "companyId";

	/** Lists used by every company: an edit must not take a row that has no company away from the other companies. */
	private static final Set<Class<?>> SHARED = new HashSet<>(Arrays.asList(AdminMenuEntity.class, RoleEntity.class,
			RolePermissionMap.class, Status.class, Process.class, AdditionalPriceStaticEntity.class,
			LaminationStaticDataEntity.class));

	@Override
	public boolean onSave(Object entity, Serializable id, Object[] state, String[] propertyNames, Type[] types) {
		return entity instanceof CompanyOwned && setCompany(state, propertyNames, userCompany());
	}

	@Override
	public boolean onFlushDirty(Object entity, Serializable id, Object[] currentState, Object[] previousState,
			String[] propertyNames, Type[] types) {
		if (!(entity instanceof CompanyOwned) || previousState == null) {
			return false;
		}
		Integer companyId = (Integer) previousState[indexOfCompany(propertyNames)];
		if (companyId == null && !SHARED.contains(entity.getClass())) {
			companyId = userCompany();
		}
		return setCompany(currentState, propertyNames, companyId);
	}

	private static boolean setCompany(Object[] state, String[] propertyNames, Integer companyId) {
		int index = indexOfCompany(propertyNames);
		if (Objects.equals(state[index], companyId)) {
			return false;
		}
		state[index] = companyId;
		return true;
	}

	private static Integer userCompany() {
		int companyId = CurrentCompany.id();
		return companyId == 0 ? null : companyId;
	}

	private static int indexOfCompany(String[] propertyNames) {
		return Arrays.asList(propertyNames).indexOf(COMPANY_ID);
	}
}
