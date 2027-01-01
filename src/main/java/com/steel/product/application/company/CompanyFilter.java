package com.steel.product.application.company;

/**
 * Company condition for @Query texts. A user sees the records of their own company and the records that have no company;
 * a user without a company, and the schedulers, see everything.
 * <pre>
 * JPQL:   "... and (" + CompanyFilter.ID + " = 0 or inw.companyId is null or inw.companyId = " + CompanyFilter.ID + ")"
 * native: "... and (" + CompanyFilter.ID + " = 0 or inw.company_id is null or inw.company_id = " + CompanyFilter.ID + ")"
 * </pre>
 */
public final class CompanyFilter {

	/** Query parameter holding the logged-in user's company id, 0 when there is none. */
	public static final String ID = ":#{T(com.steel.product.application.company.CurrentCompany).id()}";

	private CompanyFilter() {
	}
}
