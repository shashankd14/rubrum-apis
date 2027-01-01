package com.steel.product.application.company;

import java.util.Optional;

import javax.persistence.EntityManager;
import javax.persistence.TypedQuery;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.data.jpa.repository.support.SimpleJpaRepository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Base of all repositories: the inherited methods (findById, findAll, save, deleteById, ...) treat another company's record
 * as not found. Methods with their own @Query need the condition from {@link CompanyFilter}.
 */
@Transactional(readOnly = true)
public class CompanyRepository<T, ID> extends SimpleJpaRepository<T, ID> {

	private final JpaEntityInformation<T, ?> entityInformation;
	private final EntityManager entityManager;

	public CompanyRepository(JpaEntityInformation<T, ?> entityInformation, EntityManager entityManager) {
		super(entityInformation, entityManager);
		this.entityInformation = entityInformation;
		this.entityManager = entityManager;
	}

	@Override
	public Optional<T> findById(ID id) {
		return super.findById(id).filter(CurrentCompany::canSee);
	}

	@Override
	public boolean existsById(ID id) {
		return findById(id).isPresent();
	}

	@Override
	public long count() {
		return count((Specification<T>) null);
	}

	/** Services often update by saving a new object that has only the id, so the saved record's company is checked here. */
	@Override
	@Transactional
	public <S extends T> S save(S entity) {
		if (entity instanceof CompanyOwned && !entityInformation.isNew(entity) && !entityManager.contains(entity)
				&& CurrentCompany.id() != 0) {
			Object id = entityInformation.getId(entity);
			if (!CurrentCompany.canSee(entityManager.find(getDomainClass(), id))) {
				throw new RuntimeException("Did not find " + getDomainClass().getSimpleName() + " id - " + id);
			}
		}
		return super.save(entity);
	}

	@Override
	protected <S extends T> TypedQuery<S> getQuery(Specification<S> spec, Class<S> domainClass, Sort sort) {
		return super.getQuery(withCompany(spec, domainClass), domainClass, sort);
	}

	@Override
	protected <S extends T> TypedQuery<Long> getCountQuery(Specification<S> spec, Class<S> domainClass) {
		return super.getCountQuery(withCompany(spec, domainClass), domainClass);
	}

	private static <S> Specification<S> withCompany(Specification<S> spec, Class<S> domainClass) {
		int companyId = CompanyOwned.class.isAssignableFrom(domainClass) ? CurrentCompany.id() : 0;
		if (companyId == 0) {
			return spec;
		}
		Specification<S> company = (root, query, cb) -> cb.or(cb.isNull(root.get("companyId")),
				cb.equal(root.get("companyId"), companyId));
		return spec == null ? company : company.and(spec);
	}
}
