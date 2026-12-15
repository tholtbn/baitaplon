package com.auction.application.concurrency;

import static org.assertj.core.api.Assertions.assertThat;

import com.auction.application.event.BidPlacedEvent;
import com.auction.application.event.InMemoryEventBus;
import com.auction.application.port.AuctionRepository;
import com.auction.application.port.AutoBidRepository;
import com.auction.application.service.AutoBidService;
import com.auction.application.service.BiddingService;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.AutoBid;
import com.auction.domain.model.user.User;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BiddingServiceConcurrencyTest {

    private static final Instant NOW = Instant.parse("2026-11-15T10:00:00Z");

    private final AuctionLockRegistry locks = new AuctionLockRegistry();
    private final InMemoryEventBus bus = new InMemoryEventBus();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);

    private InMemoryAuctions repository;
    private AutoBidService autoBidService;
    private BiddingService service;

    @BeforeEach
    void setUp() {
        Auction auction = new Auction(
                "a1", "i1", "seller", new BigDecimal("100"),
                NOW.minusSeconds(60), NOW.plusSeconds(3600));
        auction.start(NOW);

        repository = new InMemoryAuctions(auction);
        autoBidService = new AutoBidService(new InMemoryAutoBids(), repository, locks, bus, clock);
        service = new BiddingService(repository, autoBidService, locks, bus, clock);
    }

    @Test
    void concurrentBidsAreSerializedPerAuction() throws Exception {
        int workers = 32;

        ExecutorService pool = Executors.newFixedThreadPool(workers);
        CountDownLatch ready = new CountDownLatch(workers);
        CountDownLatch go = new CountDownLatch(1);

        AtomicInteger accepted = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < workers; i++) {
                final int index = i;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        service.placeBid("a1", bidder("bidder-" + index), new BigDecimal("200"));
                        accepted.incrementAndGet();
                    } catch (RuntimeException rejected) {
                        // Expected: the other bids have the same amount.
                    }
                    return null;
                }));
            }

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            go.countDown();

            for (Future<?> future : futures) {
                future.get(5, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        Auction result = repository.findById("a1").orElseThrow();

        assertThat(accepted.get()).isEqualTo(1);
        assertThat(result.getBids()).hasSize(1);
        assertThat(result.getCurrentPrice()).isEqualByComparingTo("200");
        assertThat(result.getLeaderId()).isPresent();
    }

    @Test
    void autoBidOutbidsManualBidAndPublishesEvents() {
        List<BidPlacedEvent> events = new CopyOnWriteArrayList<>();
        bus.subscribe(BidPlacedEvent.class, events::add);

        // Chưa có bid nào: auto-bid đặt ngay ở giá khởi điểm.
        autoBidService.setAutoBid(
                bidder("auto1"), "a1", new BigDecimal("500"), new BigDecimal("10"));
        assertThat(repository.findById("a1").orElseThrow().getLeaderId()).contains("auto1");
        assertThat(events).hasSize(1);

        // Bid thủ công 200 dẫn đầu, auto-bid đáp lại 210.
        service.placeBid("a1", bidder("manual"), new BigDecimal("200"));

        Auction result = repository.findById("a1").orElseThrow();
        assertThat(result.getLeaderId()).contains("auto1");
        assertThat(result.getCurrentPrice()).isEqualByComparingTo("210");
        assertThat(result.getBids()).hasSize(3);

        assertThat(events).hasSize(3);
        BidPlacedEvent last = events.get(2);
        assertThat(last.leaderId()).isEqualTo("auto1");
        assertThat(last.currentPrice()).isEqualByComparingTo("210");
    }

    private static User bidder(String id) {
        return new User(id, "username-" + id, "password-hash", id + "@test.com") {
            @Override
            public Role getRole() {
                return Role.BIDDER;
            }
        };
    }

    private static final class InMemoryAutoBids implements AutoBidRepository {

        private final ConcurrentHashMap<String, ConcurrentHashMap<String, AutoBid>> data =
                new ConcurrentHashMap<>();

        @Override
        public List<AutoBid> findByAuctionId(String auctionId) {
            ConcurrentHashMap<String, AutoBid> bids = data.get(auctionId);
            return bids == null ? List.of() : List.copyOf(bids.values());
        }

        @Override
        public void save(String auctionId, AutoBid autoBid) {
            data.computeIfAbsent(auctionId, k -> new ConcurrentHashMap<>())
                    .put(autoBid.bidderId(), autoBid);
        }

        @Override
        public void delete(String auctionId, String bidderId) {
            ConcurrentHashMap<String, AutoBid> bids = data.get(auctionId);
            if (bids != null) {
                bids.remove(bidderId);
            }
        }

        @Override
        public void deleteByBidderId(String bidderId) {
            data.values().forEach(bids -> bids.remove(bidderId));
        }
    }

    private static final class InMemoryAuctions implements AuctionRepository {

        private final ConcurrentHashMap<String, Auction> data = new ConcurrentHashMap<>();

        private InMemoryAuctions(Auction initial) {
            data.put(initial.getId(), initial);
        }

        @Override
        public Optional<Auction> findById(String id) {
            return Optional.ofNullable(data.get(id));
        }

        @Override
        public List<Auction> findAll() {
            return List.copyOf(data.values());
        }

        @Override
        public List<Auction> findByStatus(AuctionStatus status) {
            return data.values().stream().filter(a -> a.getStatus() == status).toList();
        }

        @Override
        public List<Auction> findBySellerId(String sellerId) {
            return data.values().stream().filter(a -> a.getSellerId().equals(sellerId)).toList();
        }

        @Override
        public void save(Auction auction) {
            data.put(auction.getId(), auction);
        }

        @Override
        public void deleteById(String id) {
            data.remove(id);
        }
    }
}
