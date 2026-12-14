package com.auction.infrastructure.dao;

import com.auction.infrastructure.persistence.Jdbc;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/** Truy cập bảng {@code auctions}. Thời điểm là mili-giây epoch (UTC). */
public class AuctionDao {

    /** Một dòng của bảng auctions. */
    public record AuctionRow(
        String id,
        String itemId,
        String sellerId,
        BigDecimal startingPrice,
        BigDecimal currentPrice,
        String leaderId,
        long startTimeMillis,
        long endTimeMillis,
        long snipingWindowSec,
        long snipingExtensionSec,
        String status
    ) {}

    private static final String COLUMNS =
        "id, item_id, seller_id, starting_price, current_price, " +
        "leader_id, start_time, end_time, sniping_window_sec, sniping_extension_sec, status";

    public Optional<AuctionRow> findById(Connection c, String id) throws SQLException {
        return Jdbc.queryOne(
            c,
            "SELECT " + COLUMNS + " FROM auctions WHERE id = ?",
            AuctionDao::map,
            id
        );
    }

    public List<AuctionRow> findAll(Connection c) throws SQLException {
        return Jdbc.query(
            c,
            "SELECT " + COLUMNS + " FROM auctions ORDER BY start_time",
            AuctionDao::map
        );
    }

    public List<AuctionRow> findByStatus(Connection c, String status) throws SQLException {
        return Jdbc.query(
            c,
            "SELECT " + COLUMNS + " FROM auctions WHERE status = ? ORDER BY start_time",
            AuctionDao::map,
            status
        );
    }

    public List<AuctionRow> findBySellerId(Connection c, String sellerId) throws SQLException {
        return Jdbc.query(
            c,
            "SELECT " + COLUMNS + " FROM auctions WHERE seller_id = ? ORDER BY start_time",
            AuctionDao::map,
            sellerId
        );
    }

    public void upsert(Connection c, AuctionRow row) throws SQLException {
        int updated = Jdbc.update(
            c,
            "UPDATE auctions SET item_id = ?, seller_id = ?, starting_price = ?, " +
                "current_price = ?, leader_id = ?, start_time = ?, end_time = ?, " +
                "sniping_window_sec = ?, sniping_extension_sec = ?, status = ? WHERE id = ?",
            row.itemId(),
            row.sellerId(),
            row.startingPrice(),
            row.currentPrice(),
            row.leaderId(),
            row.startTimeMillis(),
            row.endTimeMillis(),
            row.snipingWindowSec(),
            row.snipingExtensionSec(),
            row.status(),
            row.id()
        );
        if (updated == 0) {
            Jdbc.update(
                c,
                "INSERT INTO auctions (" + COLUMNS + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                row.id(),
                row.itemId(),
                row.sellerId(),
                row.startingPrice(),
                row.currentPrice(),
                row.leaderId(),
                row.startTimeMillis(),
                row.endTimeMillis(),
                row.snipingWindowSec(),
                row.snipingExtensionSec(),
                row.status()
            );
        }
    }

    public void deleteById(Connection c, String id) throws SQLException {
        Jdbc.update(c, "DELETE FROM auctions WHERE id = ?", id);
    }

    private static AuctionRow map(ResultSet rs) throws SQLException {
        return new AuctionRow(
            rs.getString("id"),
            rs.getString("item_id"),
            rs.getString("seller_id"),
            rs.getBigDecimal("starting_price"),
            rs.getBigDecimal("current_price"),
            rs.getString("leader_id"),
            rs.getLong("start_time"),
            rs.getLong("end_time"),
            rs.getLong("sniping_window_sec"),
            rs.getLong("sniping_extension_sec"),
            rs.getString("status")
        );
    }
}
