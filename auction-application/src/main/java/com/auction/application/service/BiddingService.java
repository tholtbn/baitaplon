package com.auction.application.service;

import com.auction.application.concurrency.AuctionLockRegistry;
import com.auction.application.event.AuctionExtendedEvent;
import com.auction.application.event.BidPlacedEvent;
import com.auction.application.event.DomainEvent;
import com.auction.application.exception.NotFoundException;
import com.auction.application.port.AuctionRepository;
import com.auction.application.port.EventPublisher;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.domain.model.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

public class BiddingService {

    private static final Logger log = LoggerFactory.getLogger(BiddingService.class);

    private final AuctionRepository auctionRepository;
    private final AutoBidService autoBidService;
    private final AuctionLockRegistry lockRegistry;
    private final EventPublisher eventPublisher;
    private final Clock clock;

    /** lockRegistry phải là CÙNG một instance với lockRegistry của AutoBidService và AuctionService. */
    public BiddingService(
            AuctionRepository auctionRepository,
            AutoBidService autoBidService,
            AuctionLockRegistry lockRegistry,
            EventPublisher eventPublisher,
            Clock clock) {
        this.auctionRepository = auctionRepository;
        this.autoBidService = autoBidService;
        this.lockRegistry = lockRegistry;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    public BidTransaction placeBid(String auctionId, User bidder, BigDecimal amount) {
        Permissions.requireBidder(bidder);

        List<DomainEvent> events = new ArrayList<>();
        BidTransaction result;

        ReentrantLock lock = lockRegistry.getLock(auctionId);
        lock.lock();
        try {
            Auction auction = auctionRepository.findById(auctionId)
                    .orElseThrow(() -> new NotFoundException("Auction", auctionId));

            Instant now = clock.instant();
            Instant previousEndTime = auction.getEndTime();

            result = auction.placeBid(bidder.getId(), amount, now);
            auctionRepository.save(auction);

            events.add(new BidPlacedEvent(
                    auctionId,
                    result,
                    auction.getCurrentPrice(),
                    auction.getLeaderId().orElse(null),
                    auction.getEndTime(),
                    now));

            if (!previousEndTime.equals(auction.getEndTime())) {
                events.add(new AuctionExtendedEvent(
                        auctionId, previousEndTime, auction.getEndTime(), now));
            }

            // Bid thủ công đã lưu xong: lỗi ở auto-bid không được làm hỏng kết quả của bid này.
            try {
                events.addAll(autoBidService.resolveAfterBid(auctionId));
            } catch (RuntimeException e) {
                log.error("Auto-bid resolution failed for auction {}", auctionId, e);
            }
        } finally {
            lock.unlock();
        }

        // Publish sau khi nhả khóa để subscriber chậm không giữ khóa phiên.
        for (DomainEvent event : events) {
            try {
                eventPublisher.publish(event);
            } catch (RuntimeException e) {
                log.error("Failed to publish {}", event.getClass().getSimpleName(), e);
            }
        }
        return result;
    }
}
