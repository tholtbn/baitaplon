package com.auction.infrastructure.persistence;

/**
 * Lỗi truy cập cơ sở dữ liệu. Bọc {@link java.sql.SQLException} để tầng trên không phụ thuộc JDBC;
 * server ánh xạ thành {@code ErrorCode.INTERNAL} và không gửi chi tiết SQL cho client.
 */
public class PersistenceException extends RuntimeException {

    public PersistenceException(String message, Throwable cause) {
        super(message, cause);
    }
}
