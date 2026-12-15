package com.auction.infrastructure.repository;

import com.auction.application.port.AuctionRepository;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.domain.rule.AntiSnipingPolicy;
import com.auction.infrastructure.dao.AuctionDao;
import com.auction.infrastructure.dao.AuctionDao.AuctionRow;
import com.auction.infrastructure.dao.AutoBidDao;
import com.auction.infrastructure.dao.BidDao;
import com.auction.infrastructure.dao.BidDao.BidRow;
import com.auction.infrastructure.persistence.DataSourceProvider;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Lưu phiên đấu giá cùng lịch sử bid. {@link #save} ghi dòng phiên và các bid mới trong MỘT giao
 * dịch, nên không bao giờ có giá hiện tại mới mà thiếu bid tương ứng (hoặc ngược lại).
 *
 * <p>Đọc và ghi một phiên luôn diễn ra bên trong khóa của phiên ở tầng application
 * ({@code AuctionLockRegistry}), nên không có hai luồng cùng ghi một phiên.
 */
public class JdbcAuctionRepository implements AuctionRepository {

    private final DataSourceProvider db;
    private final AuctionDao auctionDao = new AuctionDao();
    private final BidDao bidDao = new BidDao();
    private final AutoBidDao autoBidDao = new AutoBidDao();

    public JdbcAuctionRepository(DataSourceProvider db) {
        this.db = db;
    }

    @Override
    public Optional<Auction> findById(String auctionId) {
        return db.withConnection(c -> {
            Optional<AuctionRow> row = auctionDao.findById(c, auctionId);
            return row.isEmpty() ? Optional.empty() : Optional.of(toDomain(c, row.get()));
        });
    }

    @Override
    public List<Auction> findAll() {
        return db.withConnection(c -> toDomain(c, auctionDao.findAll(c)));
    }

    @Override
    public List<Auction> findByStatus(AuctionStatus status) {
        return db.withConnection(c -> toDomain(c, auctionDao.findByStatus(c, status.name())));
    }

    @Override
    public List<Auction> findBySellerId(String sellerId) {
        return db.withConnection(c -> toDomain(c, auctionDao.findBySellerId(c, sellerId)));
    }

    @Override
    public void save(Auction auction) {
        AntiSnipingPolicy policy = auction.getAntiSnipingPolicy();
        AuctionRow row = new AuctionRow(
            auction.getId(),
            auction.getItemId(),
            auction.getSellerId(),
            auction.getStartingPrice(),
            auction.getCurrentPrice(),
            auction.getLeaderId().orElse(null),
            auction.getStartTime().toEpochMilli(),
            auction.getEndTime().toEpochMilli(),
            policy.window().toSeconds(),
            policy.extension().toSeconds(),
            auction.getStatus().name()
        );
        db.inTransaction(c -> {
            auctionDao.upsert(c, row);
            Set<String> stored = bidDao.findIdsByAuctionId(c, auction.getId());
            for (BidTransaction bid : auction.getBids()) {
                if (!stored.contains(bid.getId())) {
                    bidDao.insert(
                        c,
                        new BidRow(
                            bid.getId(),
                            bid.getAuctionId(),
                            bid.getBidderId(),
                            bid.getAmount(),
                            bid.getPlacedAt().toEpochMilli()
                        )
                    );
                }
            }
            return null;
        });
    }

    @Override
    public void deleteById(String auctionId) {
        db.inTransaction(c -> {
            autoBidDao.deleteByAuctionId(c, auctionId);
            bidDao.deleteByAuctionId(c, auctionId);
            auctionDao.deleteById(c, auctionId);
            return null;
        });
    }

    private List<Auction> toDomain(Connection c, List<AuctionRow> rows) throws SQLException {
        List<Auction> auctions = new ArrayList<>(rows.size());
        for (AuctionRow row : rows) {
            auctions.add(toDomain(c, row));
        }
        return auctions;
    }

    private Auction toDomain(Connection c, AuctionRow r) throws SQLException {
        List<BidTransaction> bids = bidDao
            .findByAuctionId(c, r.id())
            .stream()
            .map(b ->
                new BidTransaction(
                    b.id(),
                    b.auctionId(),
                    b.bidderId(),
                    b.amount(),
                    Instant.ofEpochMilli(b.placedAtMillis())
                )
            )
            .toList();
        AntiSnipingPolicy policy = new AntiSnipingPolicy(
            Duration.ofSeconds(r.snipingWindowSec()),
            Duration.ofSeconds(r.snipingExtensionSec())
        );
        return Auction.restore(
            r.id(),
            r.itemId(),
            r.sellerId(),
            r.startingPrice(),
            r.currentPrice(),
            r.leaderId(),
            Instant.ofEpochMilli(r.startTimeMillis()),
            Instant.ofEpochMilli(r.endTimeMillis()),
            policy,
            AuctionStatus.valueOf(r.status()),
            bids
        );
    }
}
