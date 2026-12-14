package com.auction.infrastructure.dao;

import com.auction.infrastructure.persistence.Jdbc;
import java.sql.Connection;
import java.sql.SQLException;

/** Truy cập bảng {@code blocked_users}. */
public class BlockListDao {

    public boolean isBlocked(Connection c, String userId) throws SQLException {
        return Jdbc.exists(c, "SELECT user_id FROM blocked_users WHERE user_id = ?", userId);
    }

    public void block(Connection c, String userId) throws SQLException {
        if (!isBlocked(c, userId)) {
            Jdbc.update(c, "INSERT INTO blocked_users (user_id) VALUES (?)", userId);
        }
    }

    public void unblock(Connection c, String userId) throws SQLException {
        Jdbc.update(c, "DELETE FROM blocked_users WHERE user_id = ?", userId);
    }
}
