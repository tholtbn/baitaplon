package com.auction.infrastructure.dao;

import com.auction.infrastructure.persistence.Jdbc;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Truy cập bảng {@code users}. */
public class UserDao {

    /** Một dòng của bảng users. */
    public record UserRow(
        String id,
        String username,
        String passwordHash,
        String email,
        String role
    ) {}

    private static final String COLUMNS = "id, username, password_hash, email, role";

    public Optional<UserRow> findById(Connection c, String id) throws SQLException {
        return Jdbc.queryOne(c, "SELECT " + COLUMNS + " FROM users WHERE id = ?", UserDao::map, id);
    }

    public Optional<UserRow> findByUsername(Connection c, String username) throws SQLException {
        return Jdbc.queryOne(
            c,
            "SELECT " + COLUMNS + " FROM users WHERE username = ?",
            UserDao::map,
            username
        );
    }

    public List<UserRow> findAll(Connection c) throws SQLException {
        return Jdbc.query(c, "SELECT " + COLUMNS + " FROM users ORDER BY username", UserDao::map);
    }

    public long count(Connection c) throws SQLException {
        return Jdbc.queryOne(c, "SELECT COUNT(*) FROM users", rs -> rs.getLong(1)).orElse(0L);
    }

    /** Cập nhật nếu đã có, ngược lại thêm mới. */
    public void upsert(Connection c, UserRow row) throws SQLException {
        int updated = Jdbc.update(
            c,
            "UPDATE users SET username = ?, password_hash = ?, email = ?, role = ? WHERE id = ?",
            row.username(),
            row.passwordHash(),
            row.email(),
            row.role(),
            row.id()
        );
        if (updated == 0) {
            Jdbc.update(
                c,
                "INSERT INTO users (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?)",
                row.id(),
                row.username(),
                row.passwordHash(),
                row.email(),
                row.role()
            );
        }
    }

    private static UserRow map(ResultSet rs) throws SQLException {
        return new UserRow(
            rs.getString("id"),
            rs.getString("username"),
            rs.getString("password_hash"),
            rs.getString("email"),
            rs.getString("role")
        );
    }
}
