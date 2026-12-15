package com.auction.application.service;

import com.auction.application.concurrency.AuctionLockRegistry;
import com.auction.application.event.AuctionExtendedEvent;
import com.auction.application.event.BidPlacedEvent;
import com.auction.application.event.DomainEvent;
import com.auction.application.exception.NotFoundException;
import com.auction.application.port.AuctionRepository;
import com.auction.application.port.AutoBidRepository;
import com.auction.application.port.EventPublisher;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.exception.AuctionClosedException;
import com.auction.domain.exception.InvalidBidException;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.AutoBid;
import com.auction.domain.model.auction.AutoBidResolver;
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

public class AutoBidService {

    private static final Logger log = LoggerFactory.getLogger(AutoBidService.class);

    private final AutoBidRepository autoBidRepository;
    private final AuctionRepository auctionRepository;
    private final AuctionLockRegistry lockRegistry;
    private final EventPublisher eventPublisher;
    private final Clock clock;

    public AutoBidService(
            AutoBidRepository autoBidRepository,
            AuctionRepository auctionRepository,
            AuctionLockRegistry lockRegistry,
            EventPublisher eventPublisher,
            Clock clock) {
        this.autoBidRepository = autoBidRepository;
        this.auctionRepository = auctionRepository;
        this.lockRegistry = lockRegistry;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /** Đăng ký auto-bid và chạy resolve ngay, nên có thể đặt giá luôn nếu đang không dẫn đầu. */
    public AutoBid setAutoBid(User bidder, String auctionId, BigDecimal maxBid, BigDecimal increment) {
        Permissions.requireBidder(bidder);

        List<DomainEvent> events;
        AutoBid autoBid;
        ReentrantLock lock = lockRegistry.getLock(auctionId);
        lock.lock();
        try {
            Auction auction = findAuction(auctionId);

            // AutoBid tự kiểm tra maxBid/increment dương và increment <= maxBid (ValidationException).
            autoBid = new AutoBid(bidder.getId(), maxBid, increment, clock.instant());

            if (auction.getStatus() != AuctionStatus.RUNNING) {
                throw new AuctionClosedException(
                        "Auction is not running, current status: " + auction.getStatus());
            }
            if (bidder.getId().equals(auction.getSellerId())) {
                throw new InvalidBidException("Seller cannot bid on their own auction");
            }
            boolean noBidsYet = auction.getBids().isEmpty();
            int comparison = maxBid.compareTo(auction.getCurrentPrice());
            if (noBidsYet ? comparison < 0 : comparison <= 0) {
                throw new InvalidBidException(
                        "maxBid must be higher than the current price " + auction.getCurrentPrice().toPlainString());
            }

            autoBidRepository.save(auctionId, autoBid);
            events = resolveAfterBid(auctionId);
        } finally {
            lock.unlock();
        }

        publishAll(events);
        return autoBid;
    }

    public void removeAutoBid(User bidder, String auctionId) {
        Permissions.requireBidder(bidder);

        ReentrantLock lock = lockRegistry.getLock(auctionId);
        lock.lock();
        try {
            autoBidRepository.delete(auctionId, bidder.getId());
        } finally {
            lock.unlock();
        }
    }

    /**
     * Tắt mọi auto-bid của một người, dùng khi tài khoản chuyển sang chế độ bán: ở chế độ đó không
     * được đặt giá nên hệ thống cũng không được đặt giá thay. Các bid đã đặt vẫn giữ nguyên.
     */
    public void removeAllAutoBids(String bidderId) {
        autoBidRepository.deleteByBidderId(bidderId);
    }

    public List<AutoBid> getAutoBids(String auctionId) {
        return autoBidRepository.findByAuctionId(auctionId);
    }

    /**
     * Chạy các auto-bid của phiên, lưu phiên và trả về các event cần phát. Hàm KHÔNG tự publish:
     * người gọi publish sau khi nhả khóa. Khóa phiên là ReentrantLock nên gọi trong lúc đang giữ
     * khóa (từ placeBid, setAutoBid) vẫn an toàn.
     */
    public List<DomainEvent> resolveAfterBid(String auctionId) {
        ReentrantLock lock = lockRegistry.getLock(auctionId);
        lock.lock();
        try {
            Auction auction = findAuction(auctionId);
            Instant now = clock.instant();

            // Không chạy khi phiên đã đóng, vì placeBid của domain sẽ ném exception giữa chừng.
            if (auction.getStatus() != AuctionStatus.RUNNING || !now.isBefore(auction.getEndTime())) {
                return List.of();
            }

            List<AutoBid> autoBids = autoBidRepository.findByAuctionId(auctionId);
            if (autoBids.isEmpty()) {
                return List.of();
            }

            Instant previousEndTime = auction.getEndTime();
            List<BidTransaction> placed = AutoBidResolver.resolve(auction, autoBids, now);
            if (placed.isEmpty()) {
                return List.of();
            }
            auctionRepository.save(auction);

            Instant endTime = auction.getEndTime();
            List<DomainEvent> events = new ArrayList<>();
            for (BidTransaction bid : placed) {
                // endTime là giá trị cuối cùng sau toàn bộ chuỗi auto-bid.
                events.add(new BidPlacedEvent(
                        auctionId, bid, bid.getAmount(), bid.getBidderId(), endTime, now));
            }
            if (!previousEndTime.equals(endTime)) {
                events.add(new AuctionExtendedEvent(auctionId, previousEndTime, endTime, now));
            }
            return events;
        } finally {
            lock.unlock();
        }
    }

    private Auction findAuction(String auctionId) {
        return auctionRepository.findById(auctionId)
                .orElseThrow(() -> new NotFoundException("Auction", auctionId));
    }

    private void publishAll(List<DomainEvent> events) {
        for (DomainEvent event : events) {
            try {
                eventPublisher.publish(event);
            } catch (RuntimeException e) {
                log.error("Failed to publish {}", event.getClass().getSimpleName(), e);
            }
        }
    }
}
