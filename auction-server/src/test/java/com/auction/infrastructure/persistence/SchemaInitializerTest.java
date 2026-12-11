package com.auction.infrastructure.persistence;

import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SchemaInitializerTest {

    @Test
    void schemaInitializerShouldCreateCoreTables() throws Exception {
        String jdbcUrl = "jdbc:h2:mem:auction_schema_test;DB_CLOSE_DELAY=-1";
        try (Connection conn = DriverManager.getConnection(jdbcUrl, "sa", "")) {
            // TODO: Gọi SchemaInitializer thực tế của dự án, ví dụ:
            // new SchemaInitializer(conn).initialize();

            DatabaseMetaData meta = conn.getMetaData();
            Set<String> tables = new HashSet<>();
            try (ResultSet rs = meta.getTables(null, null, "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    tables.add(rs.getString("TABLE_NAME").toLowerCase());
                }
            }

            assertFalse(tables.isEmpty(), "Expected at least one table to be initialized");
            // TODO: Bổ sung các bảng cốt lõi theo schema thực tế, ví dụ:
            // assertTrue(tables.containsAll(Set.of("users", "items", "auctions", "bids")));
        }
    }
}
