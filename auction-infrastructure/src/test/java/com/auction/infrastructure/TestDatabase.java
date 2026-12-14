package com.auction.infrastructure;

import com.auction.infrastructure.persistence.DataSourceProvider;
import java.util.UUID;

/**
 * Tạo một database trong bộ nhớ, riêng cho mỗi test. Mặc định là H2 (đúng như khi chạy thật).
 * Có thể chạy bằng database JDBC khác qua system property {@code auction.test.jdbcUrlPattern},
 * trong đó {@code %s} là tên database, ví dụ {@code jdbc:derby:memory:%s;create=true}.
 */
public final class TestDatabase {

    private TestDatabase() {}

    public static DataSourceProvider newInMemory() {
        String pattern = System.getProperty(
            "auction.test.jdbcUrlPattern",
            "jdbc:h2:mem:%s;DB_CLOSE_DELAY=-1"
        );
        String name = "test" + UUID.randomUUID().toString().replace("-", "");
        return new DataSourceProvider(String.format(pattern, name), "sa", "");
    }
}
