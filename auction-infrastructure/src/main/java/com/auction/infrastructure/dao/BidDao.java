package com.auction.infrastructure.dao;

import com.auction.infrastructure.persistence.DataSourceProvider;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

public class BidDao extends BaseDao {

    public record BidRow(
            String id,
            String auctionId,
            String bidderId,
            BigDecimal amount,
            Instant placedAt
    ) {}

    public BidDao(DataSourceProvider dataSourceProvider) {
        super(dataSourceProvider);
    }

    public int upsert(BidRow row) {
        String sql = """
                MERGE INTO bids KEY(id) VALUES (?, ?, ?, ?, ?)
                """;
        return executeUpdate(sql, stmt -> {
            stmt.setString(1, row.id());
            stmt.setString(2, row.auctionId());
            stmt.setString(3, row.bidderId());
            stmt.setBigDecimal(4, row.amount());
            stmt.setObject(5, row.placedAt() != null ? OffsetDateTime.ofInstant(row.placedAt(), ZoneOffset.UTC) : null);
        });
    }

    public List<BidRow> findByAuctionId(String auctionId) {
        String sql = """
                SELECT id, auction_id, bidder_id, amount, placed_at
                FROM bids WHERE auction_id = ? ORDER BY placed_at ASC
                """;
        return queryList(sql, stmt -> stmt.setString(1, auctionId), this::mapRow);
    }

    public int deleteByAuctionId(String auctionId) {
        return executeUpdate("DELETE FROM bids WHERE auction_id = ?", stmt -> stmt.setString(1, auctionId));
    }

    private BidRow mapRow(ResultSet rs) throws SQLException {
        OffsetDateTime odt = rs.getObject("placed_at", OffsetDateTime.class);
        return new BidRow(
                rs.getString("id"),
                rs.getString("auction_id"),
                rs.getString("bidder_id"),
                rs.getBigDecimal("amount"),
                odt != null ? odt.toInstant() : null
        );
    }
}