package com.auction.infrastructure.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.port.AuctionRepository;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.domain.rule.AntiSnipingPolicy;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class JdbcAuctionRepositoryTest extends RepositoryTestSupport {

    private static final Instant START = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant END = START.plus(Duration.ofMinutes(10));
    private static final AntiSnipingPolicy POLICY = new AntiSnipingPolicy(
        Duration.ofSeconds(30),
        Duration.ofSeconds(60)
    );

    private final AuctionRepository auctions = config.auctions();

    @BeforeEach
    void setUp() {
        saveSellerAndItem();
    }

    @Test
    void auctionWithBidsRoundTripsCompletely() {
        Auction auction = new Auction(
            "a1",
            "i1",
            "s1",
            new BigDecimal("100.00"),
            START,
            END,
            POLICY
        );
        auction.start(START);
        auction.placeBid("alice", new BigDecimal("110.00"), START.plusSeconds(10));
        auction.placeBid("bob", new BigDecimal("130.00"), END.minusSeconds(5)); // kích hoạt gia hạn
        auctions.save(auction);

        Auction restored = auctions.findById("a1").orElseThrow();
        assertEquals(AuctionStatus.RUNNING, restored.getStatus());
        assertEquals("bob", restored.getLeaderId().orElseThrow());
        assertEquals(0, new BigDecimal("130").compareTo(restored.getCurrentPrice()));
        assertEquals(END.plusSeconds(60), restored.getEndTime());
        assertEquals(POLICY, restored.getAntiSnipingPolicy());

        List<BidTransaction> bids = restored.getBids();
        assertEquals(2, bids.size());
        assertEquals("alice", bids.get(0).getBidderId());
        assertEquals("bob", bids.get(1).getBidderId());
    }

    @Test
    void savingAgainOnlyAddsNewBids() {
        Auction auction = new Auction(
            "a1",
            "i1",
            "s1",
            new BigDecimal("100.00"),
            START,
            END,
            POLICY
        );
        auction.start(START);
        auction.placeBid("alice", new BigDecimal("110.00"), START.plusSeconds(10));
        auctions.save(auction);

        Auction reloaded = auctions.findById("a1").orElseThrow();
        reloaded.placeBid("bob", new BigDecimal("120.00"), START.plusSeconds(20));
        auctions.save(reloaded);
        auctions.save(reloaded); // lưu lặp lại không được tạo bid trùng

        assertEquals(2, auctions.findById("a1").orElseThrow().getBids().size());
    }

    @Test
    void queriesByStatusAndSeller() {
        Auction running = new Auction(
            "a1",
            "i1",
            "s1",
            new BigDecimal("100.00"),
            START,
            END,
            POLICY
        );
        running.start(START);
        auctions.save(running);

        assertEquals(1, auctions.findByStatus(AuctionStatus.RUNNING).size());
        assertTrue(auctions.findByStatus(AuctionStatus.OPEN).isEmpty());
        assertEquals(1, auctions.findBySellerId("s1").size());
        assertTrue(auctions.findBySellerId("other").isEmpty());
        assertEquals(1, auctions.findAll().size());
    }

    @Test
    void deleteRemovesAuctionAndBids() {
        Auction auction = new Auction("a1", "i1", "s1", new BigDecimal("100.00"), START, END);
        auction.start(START);
        auction.placeBid("alice", new BigDecimal("110.00"), START.plusSeconds(10));
        auctions.save(auction);

        auctions.deleteById("a1");

        assertFalse(auctions.findById("a1").isPresent());
    }
}
