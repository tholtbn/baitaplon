package com.auction.infrastructure.persistence;

import java.sql.Connection;
import java.sql.SQLException;

/** Một đoạn công việc JDBC chạy trên một kết nối đã mở. */
@FunctionalInterface
public interface SqlWork<T> {
    T run(Connection connection) throws SQLException;
}
