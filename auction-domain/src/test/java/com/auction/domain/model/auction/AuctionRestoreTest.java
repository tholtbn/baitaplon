package com.auction.domain.model.auction;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.exception.InvalidBidException;
import com.auction.domain.rule.AntiSnipingPolicy;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AuctionRestoreTest {

    private static final Instant START = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant END = START.plus(Duration.ofHours(1));
    private static final AntiSnipingPolicy POLICY =
            new AntiSnipingPolicy(Duration.ofSeconds(10), Duration.ofSeconds(60));

    @Test
    void exposesAntiSnipingPolicy() {
        Auction auction = new Auction("a1", "i1", "s1", new BigDecimal("100"), START, END, POLICY);
        assertEquals(POLICY, auction.getAntiSnipingPolicy());
        assertEquals(AntiSnipingPolicy.disabled(),
                new Auction("a2", "i1", "s1", new BigDecimal("100"), START, END).getAntiSnipingPolicy());
    }

    @Test
    void restoreKeepsStateAndSortsBidsByTime() {
        BidTransaction late = new BidTransaction("b2", "a1", "bob", new BigDecimal("130"), START.plusSeconds(20));
        BidTransaction early = new BidTransaction("b1", "a1", "alice", new BigDecimal("110"), START.plusSeconds(10));

        Auction restored = Auction.restore("a1", "i1", "s1", new BigDecimal("100"), new BigDecimal("130"),
                "bob", START, END, POLICY, AuctionStatus.RUNNING, List.of(late, early));

        assertEquals(AuctionStatus.RUNNING, restored.getStatus());
        assertEquals("bob", restored.getLeaderId().orElseThrow());
        assertEquals(POLICY, restored.getAntiSnipingPolicy());
        assertEquals(List.of(early, late), restored.getBids());
    }

    @Test
    void restoredAuctionKeepsEnforcingBidRules() {
        BidTransaction bid = new BidTransaction("b1", "a1", "alice", new BigDecimal("130"), START.plusSeconds(10));
        Auction restored = Auction.restore("a1", "i1", "s1", new BigDecimal("100"), new BigDecimal("130"),
                "alice", START, END, POLICY, AuctionStatus.RUNNING, List.of(bid));

        assertThrows(InvalidBidException.class,
                () -> restored.placeBid("bob", new BigDecimal("130"), START.plusSeconds(30)));
        restored.placeBid("bob", new BigDecimal("140"), START.plusSeconds(30));
        assertEquals(2, restored.getBids().size());
    }
}
