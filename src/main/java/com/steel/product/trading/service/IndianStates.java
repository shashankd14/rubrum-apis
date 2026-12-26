package com.steel.product.trading.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Indian states / UTs: the same state may be saved as its name ("Karnataka"), its short code ("KA") or its GST state
 * code ("29"). Two addresses are in the same state when their keys match. Same list as the screen's states.ts.
 */
public final class IndianStates {

	// { short code, GST code, names... }
	private static final String[][] STATES = {
			{ "JK", "01", "Jammu and Kashmir", "Jammu & Kashmir" },
			{ "HP", "02", "Himachal Pradesh" },
			{ "PB", "03", "Punjab" },
			{ "CH", "04", "Chandigarh" },
			{ "UK", "05", "Uttarakhand", "Uttaranchal", "UT" },
			{ "HR", "06", "Haryana" },
			{ "DL", "07", "Delhi", "New Delhi", "NCT of Delhi" },
			{ "RJ", "08", "Rajasthan" },
			{ "UP", "09", "Uttar Pradesh" },
			{ "BR", "10", "Bihar" },
			{ "SK", "11", "Sikkim" },
			{ "AR", "12", "Arunachal Pradesh" },
			{ "NL", "13", "Nagaland" },
			{ "MN", "14", "Manipur" },
			{ "MZ", "15", "Mizoram" },
			{ "TR", "16", "Tripura" },
			{ "ML", "17", "Meghalaya" },
			{ "AS", "18", "Assam" },
			{ "WB", "19", "West Bengal" },
			{ "JH", "20", "Jharkhand" },
			{ "OD", "21", "Odisha", "Orissa", "OR" },
			{ "CG", "22", "Chhattisgarh", "Chattisgarh", "CT" },
			{ "MP", "23", "Madhya Pradesh" },
			{ "GJ", "24", "Gujarat" },
			{ "DN", "26", "Dadra and Nagar Haveli and Daman and Diu", "Dadra and Nagar Haveli", "Daman and Diu", "DD" },
			{ "MH", "27", "Maharashtra" },
			{ "KA", "29", "Karnataka" },
			{ "GA", "30", "Goa" },
			{ "LD", "31", "Lakshadweep" },
			{ "KL", "32", "Kerala" },
			{ "TN", "33", "Tamil Nadu", "Tamilnadu" },
			{ "PY", "34", "Puducherry", "Pondicherry" },
			{ "AN", "35", "Andaman and Nicobar Islands", "Andaman & Nicobar Islands" },
			{ "TS", "36", "Telangana", "TG" },
			{ "AP", "37", "Andhra Pradesh" },
			{ "LA", "38", "Ladakh" },
	};

	private static final Map<String, String> LOOKUP = new HashMap<>();

	static {
		for (String[] state : STATES) {
			for (String alias : state) LOOKUP.put(squash(alias), state[0]);
			LOOKUP.put(squash(String.valueOf(Integer.parseInt(state[1]))), state[0]);
		}
	}

	private IndianStates() {
	}

	private static String squash(String text) {
		return text.toUpperCase().replace("&", "AND").replaceAll("[^A-Z0-9]", "");
	}

	/** Full state names in alphabetical order. */
	public static List<String> names() {
		List<String> names = new ArrayList<>();
		for (String[] state : STATES) names.add(state[2]);
		Collections.sort(names);
		return Collections.unmodifiableList(names);
	}

	/** The full name for any spelling, short code or GST code; null when the state is not known. */
	public static String name(String text) {
		String key = LOOKUP.get(squash(text));
		for (String[] state : STATES) {
			if (state[0].equals(key)) return state[2];
		}
		return null;
	}

	/** One key per state for any spelling; the cleaned text when the state is not known; null when blank. */
	static String key(Object state) {
		String text = state == null ? "" : squash(String.valueOf(state));
		if (text.isEmpty()) return null;
		String key = LOOKUP.get(text);
		return key == null ? text : key;
	}

	/** True when both states are given and differ. */
	static boolean differ(Object a, Object b) {
		String first = key(a);
		String second = key(b);
		return first != null && second != null && !first.equals(second);
	}
}
