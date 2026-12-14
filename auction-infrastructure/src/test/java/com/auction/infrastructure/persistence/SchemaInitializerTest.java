package com.auction.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.infrastructure.TestDatabase;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SchemaInitializerTest {

    private final DataSourceProvider db = TestDatabase.newInMemory();

    @Test
    void createsAllCoreTables() {
        new SchemaInitializer(db).initialize();

        Set<String> tables = db.withConnection(c -> {
            Set<String> names = new HashSet<>();
            try (
                ResultSet rs = c
                    .getMetaData()
                    .getTables(null, c.getSchema(), "%", new String[] { "TABLE" })
            ) {
                while (rs.next()) {
                    names.add(rs.getString("TABLE_NAME").toLowerCase());
                }
            }
            return names;
        });

        assertTrue(
            tables.containsAll(
                Set.of("users", "items", "auctions", "bids", "auto_bids", "blocked_users")
            ),
            "bảng hiện có: " + tables
        );
    }

    @Test
    void runningTwiceIsSafe() {
        SchemaInitializer initializer = new SchemaInitializer(db);
        initializer.initialize();
        assertDoesNotThrow(initializer::initialize);
    }
}
