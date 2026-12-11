package com.auction.infrastructure.dao;

import com.auction.infrastructure.persistence.DataSourceProvider;
import com.auction.infrastructure.persistence.PersistenceException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public abstract class BaseDao {
    protected final DataSourceProvider dataSourceProvider;

    protected BaseDao(DataSourceProvider dataSourceProvider) {
        this.dataSourceProvider = dataSourceProvider;
    }

    @FunctionalInterface
    protected interface StatementBinder {
        void bind(PreparedStatement stmt) throws SQLException;
    }

    @FunctionalInterface
    protected interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    @FunctionalInterface
    protected interface SqlConsumer {
        void accept(Connection conn) throws SQLException;
    }

    protected Connection getConnection() throws SQLException {
        return dataSourceProvider.getConnection();
    }

    protected void inTransaction(SqlConsumer action) {
        try (Connection conn = getConnection()) {
            boolean previousAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try {
                action.accept(conn);
                conn.commit();
            } catch (Exception e) {
                try {
                    conn.rollback();
                } catch (SQLException rollbackEx) {
                    e.addSuppressed(rollbackEx);
                }
                if (e instanceof SQLException sqlEx) {
                    throw new PersistenceException("Lỗi giao dịch SQL, đã rollback", sqlEx);
                }
                if (e instanceof RuntimeException runtimeEx) {
                    throw runtimeEx;
                }
                throw new PersistenceException("Lỗi trong giao dịch SQL, đã rollback", e);
            } finally {
                try {
                    conn.setAutoCommit(previousAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException e) {
            throw new PersistenceException("Không thể mở kết nối giao dịch SQL", e);
        }
    }
    protected int executeUpdate(String sql, StatementBinder binder) {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            if (binder != null) {
                binder.bind(stmt);
            }
            return stmt.executeUpdate();
        } catch (SQLException e) {
            throw new PersistenceException("Lỗi thực thi SQL cập nhật: " + sql, e);
        }
    }

    protected <T> Optional<T> queryOne(String sql, StatementBinder binder, RowMapper<T> mapper) {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            if (binder != null) {
                binder.bind(stmt);
            }
            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return Optional.ofNullable(mapper.map(rs));
                }
                return Optional.empty();
            }
        } catch (SQLException e) {
            throw new PersistenceException("Lỗi truy vấn một dòng SQL: " + sql, e);
        }
    }

    protected <T> List<T> queryList(String sql, StatementBinder binder, RowMapper<T> mapper) {
        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            if (binder != null) {
                binder.bind(stmt);
            }
            try (ResultSet rs = stmt.executeQuery()) {
                List<T> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapper.map(rs));
                }
                return list;
            }
        } catch (SQLException e) {
            throw new PersistenceException("Lỗi truy vấn danh sách SQL: " + sql, e);
        }
    }
}
