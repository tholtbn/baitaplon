package com.auction.infrastructure.dao;

import com.auction.infrastructure.persistence.Jdbc;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

/**
 * Truy cập bảng {@code auto_bids}. Khóa chính (auction_id, bidder_id): mỗi người một auto-bid
 * cho mỗi phiên.
 */
public class AutoBidDao {

    /** Một dòng của bảng auto_bids. */
    public record AutoBidRow(
        String auctionId,
        String bidderId,
        BigDecimal maxBid,
        BigDecimal increment,
        long registeredAtMillis
    ) {}

    public List<AutoBidRow> findByAuctionId(Connection c, String auctionId) throws SQLException {
        return Jdbc.query(
            c,
            "SELECT auction_id, bidder_id, max_bid, bid_increment, registered_at FROM auto_bids " +
                "WHERE auction_id = ? ORDER BY registered_at, bidder_id",
            AutoBidDao::map,
            auctionId
        );
    }

    public void upsert(Connection c, AutoBidRow row) throws SQLException {
        int updated = Jdbc.update(
            c,
            "UPDATE auto_bids SET max_bid = ?, bid_increment = ?, registered_at = ? " +
                "WHERE auction_id = ? AND bidder_id = ?",
            row.maxBid(),
            row.increment(),
            row.registeredAtMillis(),
            row.auctionId(),
            row.bidderId()
        );
        if (updated == 0) {
            Jdbc.update(
                c,
                "INSERT INTO auto_bids " +
                    "(auction_id, bidder_id, max_bid, bid_increment, registered_at) " +
                    "VALUES (?, ?, ?, ?, ?)",
                row.auctionId(),
                row.bidderId(),
                row.maxBid(),
                row.increment(),
                row.registeredAtMillis()
            );
        }
    }

    public void delete(Connection c, String auctionId, String bidderId) throws SQLException {
        Jdbc.update(
            c,
            "DELETE FROM auto_bids WHERE auction_id = ? AND bidder_id = ?",
            auctionId,
            bidderId
        );
    }

    public void deleteByAuctionId(Connection c, String auctionId) throws SQLException {
        Jdbc.update(c, "DELETE FROM auto_bids WHERE auction_id = ?", auctionId);
    }

    public void deleteByBidderId(Connection c, String bidderId) throws SQLException {
        Jdbc.update(c, "DELETE FROM auto_bids WHERE bidder_id = ?", bidderId);
    }

    private static AutoBidRow map(ResultSet rs) throws SQLException {
        return new AutoBidRow(
            rs.getString("auction_id"),
            rs.getString("bidder_id"),
            rs.getBigDecimal("max_bid"),
            rs.getBigDecimal("bid_increment"),
            rs.getLong("registered_at")
        );
    }
}
