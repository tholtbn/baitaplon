package com.auction.infrastructure.repository;

import com.auction.application.port.AuctionRepository;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.domain.rule.AntiSnipingPolicy;
import com.auction.infrastructure.dao.AuctionDao;
import com.auction.infrastructure.dao.AuctionDao.AuctionRow;
import com.auction.infrastructure.dao.BidDao;
import com.auction.infrastructure.dao.ItemDao;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class JdbcAuctionRepository implements AuctionRepository {
    private final AuctionDao auctionDao;
    private final BidDao bidDao;
    private final ItemDao itemDao;

    public JdbcAuctionRepository(AuctionDao auctionDao, BidDao bidDao) {
        this(auctionDao, bidDao, null);
    }

    public JdbcAuctionRepository(AuctionDao auctionDao, BidDao bidDao, ItemDao itemDao) {
        this.auctionDao = Objects.requireNonNull(auctionDao, "auctionDao");
        this.bidDao = Objects.requireNonNull(bidDao, "bidDao");
        this.itemDao = itemDao;
    }

    @Override
    public Optional<Auction> findById(String auctionId) {
        return auctionDao.findById(auctionId).map(this::mapToDomain);
    }

    @Override
    public List<Auction> findAll() {
        return auctionDao.findAll().stream()
                .map(this::mapToDomain)
                .toList();
    }

    @Override
    public List<Auction> findByStatus(AuctionStatus status) {
        if (status == null) {
            return List.of();
        }
        return auctionDao.findByStatus(status.name()).stream()
                .map(this::mapToDomain)
                .toList();
    }

    @Override
    public List<Auction> findBySellerId(String sellerId) {
        if (sellerId == null) {
            return List.of();
        }
        return auctionDao.findBySellerId(sellerId).stream()
                .map(this::mapToDomain)
                .toList();
    }

    @Override
    public void save(Auction auction) {
        AntiSnipingPolicy policy = auction.getAntiSnipingPolicy() != null
                ? auction.getAntiSnipingPolicy()
                : AntiSnipingPolicy.disabled();

        AuctionRow row = new AuctionRow(
                auction.getId(),
                auction.getItemId(),
                auction.getSellerId(),
                auction.getStartingPrice(),
                auction.getCurrentPrice(),
                auction.getLeaderId().orElse(null),
                auction.getStartTime(),
                auction.getEndTime(),
                policy.window().toSeconds(),
                policy.extension().toSeconds(),
                auction.getStatus().name()
        );
        auctionDao.upsert(row);

        for (BidTransaction bid : auction.getBids()) {
            bidDao.upsert(new BidDao.BidRow(
                    bid.getId(),
                    auction.getId(),
                    bid.getBidderId(),
                    bid.getAmount(),
                    bid.getPlacedAt()
            ));
        }
    }

    @Override
    public void deleteById(String auctionId) {
        if (auctionId == null) {
            return;
        }
        bidDao.deleteByAuctionId(auctionId);
        auctionDao.deleteById(auctionId);
    }

    public List<BidDao.BidRow> findBidsByAuctionId(String auctionId) {
        return bidDao.findByAuctionId(auctionId);
    }

    public Optional<ItemDao> getItemDao() {
        return Optional.ofNullable(itemDao);
    }

    protected Auction mapToDomain(AuctionRow r) {
        List<BidTransaction> bids = bidDao.findByAuctionId(r.id()).stream()
                .map(b -> new BidTransaction(
                        b.id(),
                        b.auctionId(),
                        b.bidderId(),
                        b.amount(),
                        b.placedAt()
                ))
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
                r.startTime(),
                r.endTime(),
                policy,
                AuctionStatus.valueOf(r.status()),
                bids
        );
    }
}
