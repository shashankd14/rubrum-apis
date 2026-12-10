package com.steel.product.trading.service;

import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Column sorting of the list screens. Only listed columns are accepted, so a request can never order by anything else. */
public final class ListSort {

	private ListSort() {
	}

	/** "column_asc" / "column_desc" for a native query's ORDER BY CASE, or the fallback when the column is not allowed. */
	public static String key(String column, String order, Set<String> allowed, String fallback) {
		if (column == null || !allowed.contains(column)) return fallback;
		return column + ("ASC".equalsIgnoreCase(order) ? "_asc" : "_desc");
	}

	/** A page ordered by the chosen column (an entity property from the map), then by the fallback order. */
	public static Pageable page(Integer pageNo, Integer pageSize, String column, String order, Map<String, String> properties, Sort fallback) {
		String property = column == null ? null : properties.get(column);
		Sort sort = property == null ? fallback
				: ("ASC".equalsIgnoreCase(order) ? Sort.by(property).ascending() : Sort.by(property).descending()).and(fallback);
		return PageRequest.of(pageNo - 1, pageSize, sort);
	}
}
