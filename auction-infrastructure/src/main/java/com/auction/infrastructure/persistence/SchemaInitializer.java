package com.auction.infrastructure.persistence;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

/**
 * Tạo bảng từ {@code schema.sql} khi database còn trống. Gọi nhiều lần vẫn an toàn: nếu bảng
 * {@code USERS} đã có thì bỏ qua.
 */
public class SchemaInitializer {

    static final String SCHEMA_RESOURCE = "schema.sql";

    private final DataSourceProvider dataSource;

    public SchemaInitializer(DataSourceProvider dataSource) {
        this.dataSource = dataSource;
    }

    public void initialize() {
        dataSource.withConnection(connection -> {
            if (tableExists(connection, "USERS")) {
                return null;
            }
            try (Statement statement = connection.createStatement()) {
                for (String sql : statements()) {
                    statement.execute(sql);
                }
            }
            return null;
        });
    }

    private static boolean tableExists(Connection connection, String table) throws SQLException {
        DatabaseMetaData meta = connection.getMetaData();
        try (
            ResultSet rs = meta.getTables(null, connection.getSchema(), table, new String[] {
                "TABLE",
            })
        ) {
            return rs.next();
        }
    }

    /** Tách file schema thành từng câu lệnh (bỏ dòng chú thích {@code --}). */
    static List<String> statements() {
        String script = readSchema();
        StringBuilder withoutComments = new StringBuilder();
        for (String line : script.split("\n")) {
            if (!line.trim().startsWith("--")) {
                withoutComments.append(line).append('\n');
            }
        }
        return Arrays.stream(withoutComments.toString().split(";"))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
    }

    private static String readSchema() {
        try (
            InputStream in = SchemaInitializer.class
                .getClassLoader()
                .getResourceAsStream(SCHEMA_RESOURCE)
        ) {
            if (in == null) {
                throw new IllegalStateException(SCHEMA_RESOURCE + " not found on classpath");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r", "");
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read " + SCHEMA_RESOURCE, e);
        }
    }
}
