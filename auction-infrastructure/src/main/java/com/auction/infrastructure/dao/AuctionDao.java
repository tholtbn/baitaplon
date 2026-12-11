package com.auction.infrastructure.dao;

import com.auction.infrastructure.persistence.DataSourceProvider;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

public class AuctionDao extends BaseDao {

    public record AuctionRow(
            String id,
            String itemId,
            String sellerId,
            BigDecimal startingPrice,
            BigDecimal currentPrice,
            String leaderId,
            Instant startTime,
            Instant endTime,
            long snipingWindowSec,
            long snipingExtensionSec,
            String status
    ) {}

    public AuctionDao(DataSourceProvider dataSourceProvider) {
        super(dataSourceProvider);
    }

    public int upsert(AuctionRow row) {
        String sql = """
                MERGE INTO auctions KEY(id) VALUES (
                    ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?
                )
                """;
        return executeUpdate(sql, stmt -> {
            stmt.setString(1, row.id());
            stmt.setString(2, row.itemId());
            stmt.setString(3, row.sellerId());
            stmt.setBigDecimal(4, row.startingPrice());
            stmt.setBigDecimal(5, row.currentPrice());
            stmt.setString(6, row.leaderId());
            stmt.setObject(7, row.startTime() != null ? OffsetDateTime.ofInstant(row.startTime(), java.time.ZoneOffset.UTC) : null);
            stmt.setObject(8, row.endTime() != null ? OffsetDateTime.ofInstant(row.endTime(), java.time.ZoneOffset.UTC) : null);
            stmt.setLong(9, row.snipingWindowSec());
            stmt.setLong(10, row.snipingExtensionSec());
            stmt.setString(11, row.status());
        });
    }

    public Optional<AuctionRow> findById(String id) {
        String sql = """
                SELECT id, item_id, seller_id, starting_price, current_price,
                       leader_id, start_time, end_time, sniping_window_sec,
                       sniping_extension_sec, status
                FROM auctions WHERE id = ?
                """;
        return queryOne(sql, stmt -> stmt.setString(1, id), this::mapRow);
    }

    public List<AuctionRow> findAll() {
        String sql = """
                SELECT id, item_id, seller_id, starting_price, current_price,
                       leader_id, start_time, end_time, sniping_window_sec,
                       sniping_extension_sec, status
                FROM auctions
                """;
        return queryList(sql, null, this::mapRow);
    }

    public List<AuctionRow> findByStatus(String status) {
        String sql = """
                SELECT id, item_id, seller_id, starting_price, current_price,
                       leader_id, start_time, end_time, sniping_window_sec,
                       sniping_extension_sec, status
                FROM auctions WHERE status = ?
                """;
        return queryList(sql, stmt -> stmt.setString(1, status), this::mapRow);
    }

    public List<AuctionRow> findBySellerId(String sellerId) {
        String sql = """
                SELECT id, item_id, seller_id, starting_price, current_price,
                       leader_id, start_time, end_time, sniping_window_sec,
                       sniping_extension_sec, status
                FROM auctions WHERE seller_id = ?
                """;
        return queryList(sql, stmt -> stmt.setString(1, sellerId), this::mapRow);
    }

    public int deleteById(String id) {
        return executeUpdate("DELETE FROM auctions WHERE id = ?", stmt -> stmt.setString(1, id));
    }

    private AuctionRow mapRow(ResultSet rs) throws SQLException {
        OffsetDateTime startOdt = rs.getObject("start_time", OffsetDateTime.class);
        OffsetDateTime endOdt = rs.getObject("end_time", OffsetDateTime.class);
        return new AuctionRow(
                rs.getString("id"),
                rs.getString("item_id"),
                rs.getString("seller_id"),
                rs.getBigDecimal("starting_price"),
                rs.getBigDecimal("current_price"),
                rs.getString("leader_id"),
                startOdt != null ? startOdt.toInstant() : null,
                endOdt != null ? endOdt.toInstant() : null,
                rs.getLong("sniping_window_sec"),
                rs.getLong("sniping_extension_sec"),
                rs.getString("status")
        );
    }
}