package com.steel.product.application.company;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

import javax.sql.DataSource;

/** Fake database: records every statement with its parameters; no real connection is made. */
class RecordingDataSource {

	static class Sql {
		final String text;
		final TreeMap<Integer, Object> params = new TreeMap<>();

		Sql(String text) {
			this.text = text;
		}

		@Override
		public String toString() {
			return text + " " + params;
		}
	}

	final List<Sql> executed = new ArrayList<>();
	/** company_id of the logged-in user, answered to "select company_id from admin_user". */
	Integer userCompany;
	/** When true, entity selects return one row whose company_id is savedCompany. */
	boolean rowExists;
	Integer savedCompany;

	DataSource dataSource() {
		return proxy(DataSource.class, (p, m, a) -> m.getName().equals("getConnection") ? connection() : def(p, m, a));
	}

	private Connection connection() {
		return proxy(Connection.class, (p, m, a) -> {
			if (m.getName().equals("prepareStatement")) {
				return statement(new Sql((String) a[0]));
			}
			if (m.getName().equals("getMetaData")) {
				return proxy(DatabaseMetaData.class, RecordingDataSource::def);
			}
			return m.getName().equals("getAutoCommit") ? true : def(p, m, a);
		});
	}

	private PreparedStatement statement(Sql sql) {
		return proxy(PreparedStatement.class, (p, m, a) -> {
			String n = m.getName();
			if (n.startsWith("set") && a != null && a.length >= 2 && a[0] instanceof Integer) {
				sql.params.put((Integer) a[0], n.equals("setNull") ? null : a[1]);
			} else if (n.equals("executeQuery")) {
				if (sql.text.toLowerCase().contains("last_insert_id")) {
					return rows(true, 55);
				}
				executed.add(sql);
				boolean user = sql.text.startsWith("select company_id from admin_user");
				return rows(user || (rowExists && !sql.text.contains("count(")), user ? userCompany : savedCompany);
			} else if (n.equals("executeUpdate")) {
				executed.add(sql);
				return 1;
			} else if (n.equals("getGeneratedKeys")) {
				return rows(true, 55);
			}
			return def(p, m, a);
		});
	}

	private static ResultSet rows(boolean one, Integer company) {
		int[] row = { 0 };
		boolean[] wasNull = { false };
		return proxy(ResultSet.class, (p, m, a) -> {
			String n = m.getName();
			if (n.equals("next")) {
				return row[0]++ == 0 && one;
			}
			if (n.equals("wasNull")) {
				return wasNull[0];
			}
			if (n.equals("getMetaData")) {
				return proxy(ResultSetMetaData.class, (x, mm, aa) -> mm.getName().equals("getColumnCount") ? 1
						: mm.getName().equals("getColumnType") ? java.sql.Types.INTEGER : def(x, mm, aa));
			}
			if (n.startsWith("get") && a != null && a.length >= 1) {
				boolean c = a[0] instanceof Integer || a[0].toString().startsWith("company_");
				wasNull[0] = !c || company == null;
				return wasNull[0] ? def(p, m, a) : n.equals("getLong") ? (Object) company.longValue() : company;
			}
			return def(p, m, a);
		});
	}

	@SuppressWarnings("unchecked")
	private static <T> T proxy(Class<T> type, InvocationHandler h) {
		return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, h);
	}

	private static Object def(Object p, Method m, Object[] a) {
		if (m.getName().equals("equals")) {
			return p == a[0];
		}
		if (m.getName().equals("hashCode")) {
			return System.identityHashCode(p);
		}
		Class<?> r = m.getReturnType();
		return r == boolean.class ? (Object) false : r == int.class ? (Object) 0 : r == long.class ? (Object) 0L
				: r == float.class ? (Object) 0f : r == double.class ? (Object) 0d : r == short.class ? (Object) (short) 0
				: r == byte.class ? (Object) (byte) 0 : r == String.class ? "" : null;
	}
}
