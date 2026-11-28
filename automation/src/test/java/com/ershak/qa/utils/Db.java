package com.ershak.qa.utils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.LinkedHashMap;
import java.util.Map;

/** Read-only queries on the local ershak.db (never point this at the live site). */
public final class Db {
    private Db() {}

    private static Connection open() throws Exception {
        return DriverManager.getConnection("jdbc:sqlite:file:" + Config.dbPath() + "?mode=ro", null, null);
    }

    /** First row of a query as column -> value, or an empty map. */
    public static Map<String, Object> row(String sql, Object... params) {
        try (Connection c = open(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                Map<String, Object> out = new LinkedHashMap<>();
                if (rs.next()) {
                    for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) out.put(rs.getMetaData().getColumnLabel(i), rs.getObject(i));
                }
                return out;
            }
        } catch (Exception e) {
            throw new IllegalStateException("DB query failed: " + sql, e);
        }
    }

    public static Object value(String sql, Object... params) {
        Map<String, Object> r = row(sql, params);
        return r.isEmpty() ? null : r.values().iterator().next();
    }
}
