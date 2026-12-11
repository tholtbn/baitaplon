
package com.auction.application.scheduler;

import com.auction.application.concurrency.AuctionLockRegistry;
import com.auction.application.event.AuctionFinishedEvent;
import com.auction.application.event.AuctionStartedEvent;
import com.auction.application.event.DomainEvent;
import com.auction.application.port.AuctionRepository;
import com.auction.application.port.EventPublisher;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.model.auction.Auction;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class AuctionLifecycleScheduler implements AutoCloseable {

    private static final Logger log =
            LoggerFactory.getLogger(AuctionLifecycleScheduler.class);

    private final AuctionRepository auctionRepository;
    private final AuctionLockRegistry lockRegistry;
    private final EventPublisher eventPublisher;
    private final Clock clock;

    private final ScheduledExecutorService executor =
            Executors.newSingleThreadScheduledExecutor();
    private final AtomicBoolean started = new AtomicBoolean(false);

    public AuctionLifecycleScheduler(
            AuctionRepository auctionRepository,
            AuctionLockRegistry lockRegistry,
            EventPublisher eventPublisher,
            Clock clock) {
        this.auctionRepository = auctionRepository;
        this.lockRegistry = lockRegistry;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    public void start() {
        if (started.compareAndSet(false, true)) {
            executor.scheduleAtFixedRate(
                    this::processAuctions, 0, 1, TimeUnit.SECONDS);
        }
    }

    /** Không bao giờ ném exception ra ngoài, nếu không scheduleAtFixedRate sẽ dừng hẳn. */
    public void processAuctions() {
        try {
            Instant now = clock.instant();
            processAll(auctionRepository.findByStatus(AuctionStatus.OPEN), now);
            processAll(auctionRepository.findByStatus(AuctionStatus.RUNNING), now);
        } catch (Throwable t) {
            log.error("Auction scheduler tick failed", t);
        }
    }

    private void processAll(List<Auction> auctions, Instant now) {
        for (Auction auction : auctions) {
            try {
                processAuction(auction.getId(), now);
            } catch (Exception e) {
                log.error("Failed to process auction {}", auction.getId(), e);
            }
        }
    }

    private void processAuction(String auctionId, Instant now) {
        List<DomainEvent> events = new ArrayList<>();

        var lock = lockRegistry.getLock(auctionId);
        lock.lock();
        try {
            // Đọc lại trong khóa: trạng thái có thể đã đổi từ lúc findByStatus.
            Auction auction = auctionRepository.findById(auctionId).orElse(null);
            if (auction == null) {
                return;
            }

            if (auction.getStatus() == AuctionStatus.OPEN
                    && !now.isBefore(auction.getStartTime())) {
                auction.start(now);
                auctionRepository.save(auction);
                events.add(new AuctionStartedEvent(auction.getId(), clock.instant()));
            }

            if (auction.getStatus() == AuctionStatus.RUNNING
                    && !now.isBefore(auction.getEndTime())) {
                auction.finish(now);
                auctionRepository.save(auction);

                events.add(new AuctionFinishedEvent(
                        auction.getId(),
                        auction.getWinnerId().orElse(null),
                        auction.getCurrentPrice(),
                        clock.instant()));
            }
        } finally {
            lock.unlock();
        }

        for (DomainEvent event : events) {
            eventPublisher.publish(event);
        }
    }

    @Override
    public void close() {
        executor.shutdown();
    }
}
