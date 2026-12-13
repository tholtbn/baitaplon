package com.auction.application.scheduler;

import static com.auction.application.support.TestData.money;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.event.AuctionFinishedEvent;
import com.auction.application.event.AuctionStartedEvent;
import com.auction.application.port.AuctionRepository;
import com.auction.application.support.ServiceFixture;
import com.auction.application.support.TestData;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.user.Seller;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuctionLifecycleSchedulerTest {

    private final ServiceFixture f = new ServiceFixture();
    private final Seller seller = TestData.seller("s1");
    private Instant start;
    private Instant end;
    private Auction auction;

    @BeforeEach
    void setUp() {
        f.itemService.createItem(seller, TestData.phone("i1", "s1", "100"));
        start = f.clock.instant().plus(Duration.ofMinutes(1));
        end = start.plus(Duration.ofMinutes(10));
        auction = f.auctionService.createAuction(seller, "i1", start, end, null);
    }

    private AuctionStatus status() {
        return f.auctions.findById(auction.getId()).orElseThrow().getStatus();
    }

    @Test
    void staysOpenBeforeStartTime() {
        f.scheduler.processAuctions();
        assertEquals(AuctionStatus.OPEN, status());
        assertTrue(f.events.events().isEmpty());
    }

    @Test
    void opensAtStartAndFinishesAtEndWithWinner() {
        f.clock.set(start);
        f.scheduler.processAuctions();
        assertEquals(AuctionStatus.RUNNING, status());
        assertEquals(1, f.events.eventsOf(AuctionStartedEvent.class).size());

        f.biddingService.placeBid(auction.getId(), TestData.bidder("alice"), money("150"));

        f.clock.set(end);
        f.scheduler.processAuctions();
        assertEquals(AuctionStatus.FINISHED, status());

        List<AuctionFinishedEvent> finished = f.events.eventsOf(AuctionFinishedEvent.class);
        assertEquals(1, finished.size());
        assertEquals("alice", finished.get(0).winnerId());
    }

    @Test
    void auctionWithoutBidsFinishesWithoutWinner() {
        f.clock.set(end.plusSeconds(1)); // server tắt suốt phiên: một tick mở rồi đóng luôn
        f.scheduler.processAuctions();

        assertEquals(AuctionStatus.FINISHED, status());
        assertNull(f.events.eventsOf(AuctionFinishedEvent.class).get(0).winnerId());
    }

    @Test
    void finishedAuctionIsNotProcessedAgain() {
        f.clock.set(end);
        f.scheduler.processAuctions();
        f.events.clear();

        f.scheduler.processAuctions();

        assertTrue(f.events.events().isEmpty());
    }

    @Test
    void repositoryFailureNeverEscapesTheTick() {
        AuctionRepository broken = new AuctionRepository() {
            public Optional<Auction> findById(String id) { throw new IllegalStateException("db down"); }
            public List<Auction> findAll() { throw new IllegalStateException("db down"); }
            public List<Auction> findByStatus(AuctionStatus s) { throw new IllegalStateException("db down"); }
            public List<Auction> findBySellerId(String id) { throw new IllegalStateException("db down"); }
            public void save(Auction a) { throw new IllegalStateException("db down"); }
            public void deleteById(String id) { throw new IllegalStateException("db down"); }
        };
        AuctionLifecycleScheduler scheduler =
                new AuctionLifecycleScheduler(broken, f.locks, f.events, f.clock);

        assertDoesNotThrow(scheduler::processAuctions);
    }
}
