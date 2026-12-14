package com.auction.infrastructure.dao;

import com.auction.infrastructure.persistence.Jdbc;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Truy cập bảng {@code bids}. Bid chỉ được thêm, không bao giờ sửa. */
public class BidDao {

    /** Một dòng của bảng bids. */
    public record BidRow(
        String id,
        String auctionId,
        String bidderId,
        BigDecimal amount,
        long placedAtMillis
    ) {}

    public List<BidRow> findByAuctionId(Connection c, String auctionId) throws SQLException {
        return Jdbc.query(
            c,
            "SELECT id, auction_id, bidder_id, amount, placed_at FROM bids " +
                // Cùng một phiên, mỗi bid được nhận đều cao hơn bid trước, nên sắp thêm theo
                // amount giữ đúng thứ tự cả khi hai bid trùng mili-giây.
                "WHERE auction_id = ? ORDER BY placed_at, amount",
            BidDao::map,
            auctionId
        );
    }

    public Set<String> findIdsByAuctionId(Connection c, String auctionId) throws SQLException {
        return new HashSet<>(
            Jdbc.query(
                c,
                "SELECT id FROM bids WHERE auction_id = ?",
                rs -> rs.getString(1),
                auctionId
            )
        );
    }

    public void insert(Connection c, BidRow row) throws SQLException {
        Jdbc.update(
            c,
            "INSERT INTO bids (id, auction_id, bidder_id, amount, placed_at) " +
                "VALUES (?, ?, ?, ?, ?)",
            row.id(),
            row.auctionId(),
            row.bidderId(),
            row.amount(),
            row.placedAtMillis()
        );
    }

    public void deleteByAuctionId(Connection c, String auctionId) throws SQLException {
        Jdbc.update(c, "DELETE FROM bids WHERE auction_id = ?", auctionId);
    }

    private static BidRow map(ResultSet rs) throws SQLException {
        return new BidRow(
            rs.getString("id"),
            rs.getString("auction_id"),
            rs.getString("bidder_id"),
            rs.getBigDecimal("amount"),
            rs.getLong("placed_at")
        );
    }
}
