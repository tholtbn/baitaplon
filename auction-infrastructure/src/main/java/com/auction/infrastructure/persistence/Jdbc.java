package com.auction.infrastructure.persistence;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Hàm tiện ích JDBC dùng chung cho các DAO: gắn tham số, đọc nhiều dòng, đọc một dòng, cập nhật.
 * Chỉ dùng SQL chuẩn để chạy được trên H2 (sản phẩm) lẫn các database JDBC khác khi test.
 */
public final class Jdbc {

    private Jdbc() {}

    /** Đọc một dòng của {@link ResultSet} thành đối tượng. */
    @FunctionalInterface
    public interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    public static int update(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        }
    }

    public static <T> List<T> query(
        Connection c,
        String sql,
        RowMapper<T> mapper,
        Object... params
    ) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> rows = new ArrayList<>();
                while (rs.next()) {
                    rows.add(mapper.map(rs));
                }
                return rows;
            }
        }
    }

    public static <T> Optional<T> queryOne(
        Connection c,
        String sql,
        RowMapper<T> mapper,
        Object... params
    ) throws SQLException {
        List<T> rows = query(c, sql, mapper, params);
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    public static boolean exists(Connection c, String sql, Object... params) throws SQLException {
        return queryOne(c, sql, rs -> Boolean.TRUE, params).isPresent();
    }

    private static void bind(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) {
            Object value = params[i];
            int index = i + 1;
            if (value == null) {
                ps.setNull(index, Types.VARCHAR); // các cột cho phép null đều là VARCHAR
            } else if (value instanceof String s) {
                ps.setString(index, s);
            } else if (value instanceof BigDecimal d) {
                ps.setBigDecimal(index, d);
            } else if (value instanceof Long l) {
                ps.setLong(index, l);
            } else if (value instanceof Integer n) {
                ps.setInt(index, n);
            } else {
                throw new IllegalArgumentException(
                    "Unsupported JDBC parameter: " + value.getClass()
                );
            }
        }
    }
}
