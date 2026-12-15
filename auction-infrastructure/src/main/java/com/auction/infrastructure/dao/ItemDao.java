package com.auction.infrastructure.dao;

import com.auction.infrastructure.persistence.Jdbc;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Truy cập bảng {@code items}. Thuộc tính riêng theo loại lưu ở cột {@code attributes} (JSON). */
public class ItemDao {

    /** Một dòng của bảng items. */
    public record ItemRow(
        String id,
        String sellerId,
        String name,
        String description,
        BigDecimal startingPrice,
        String itemType,
        String attributesJson
    ) {}

    private static final String COLUMNS =
        "id, seller_id, name, description, starting_price, item_type, attributes";

    public Optional<ItemRow> findById(Connection c, String id) throws SQLException {
        return Jdbc.queryOne(c, "SELECT " + COLUMNS + " FROM items WHERE id = ?", ItemDao::map, id);
    }

    public List<ItemRow> findBySellerId(Connection c, String sellerId) throws SQLException {
        return Jdbc.query(
            c,
            "SELECT " + COLUMNS + " FROM items WHERE seller_id = ? ORDER BY name",
            ItemDao::map,
            sellerId
        );
    }

    public void upsert(Connection c, ItemRow row) throws SQLException {
        int updated = Jdbc.update(
            c,
            "UPDATE items SET seller_id = ?, name = ?, description = ?, starting_price = ?, " +
                "item_type = ?, attributes = ? WHERE id = ?",
            row.sellerId(),
            row.name(),
            row.description(),
            row.startingPrice(),
            row.itemType(),
            row.attributesJson(),
            row.id()
        );
        if (updated == 0) {
            Jdbc.update(
                c,
                "INSERT INTO items (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?)",
                row.id(),
                row.sellerId(),
                row.name(),
                row.description(),
                row.startingPrice(),
                row.itemType(),
                row.attributesJson()
            );
        }
    }

    public void deleteById(Connection c, String id) throws SQLException {
        Jdbc.update(c, "DELETE FROM items WHERE id = ?", id);
    }

    private static ItemRow map(ResultSet rs) throws SQLException {
        return new ItemRow(
            rs.getString("id"),
            rs.getString("seller_id"),
            rs.getString("name"),
            rs.getString("description"),
            rs.getBigDecimal("starting_price"),
            rs.getString("item_type"),
            rs.getString("attributes")
        );
    }
}
