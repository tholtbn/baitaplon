package com.auction.application.service;

import com.auction.application.concurrency.AuctionLockRegistry;
import com.auction.application.event.AuctionCanceledEvent;
import com.auction.application.event.DomainEvent;
import com.auction.application.exception.AuthenticationException;
import com.auction.application.exception.ConflictException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.application.port.AuctionRepository;
import com.auction.application.port.EventPublisher;
import com.auction.application.port.IdGenerator;
import com.auction.application.port.ItemRepository;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.contract.vocab.Role;
import com.auction.domain.exception.IllegalStateTransitionException;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.user.User;
import com.auction.domain.rule.AntiSnipingPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

public class AuctionService {

    private static final Logger log = LoggerFactory.getLogger(AuctionService.class);

    private final AuctionRepository auctionRepository;
    private final ItemRepository itemRepository;
    private final AuctionLockRegistry lockRegistry;
    private final EventPublisher eventPublisher;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public AuctionService(
            AuctionRepository auctionRepository,
            ItemRepository itemRepository,
            AuctionLockRegistry lockRegistry,
            EventPublisher eventPublisher,
            IdGenerator idGenerator,
            Clock clock) {
        this.auctionRepository = auctionRepository;
        this.itemRepository = itemRepository;
        this.lockRegistry = lockRegistry;
        this.eventPublisher = eventPublisher;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    /**
     * Tạo phiên đấu giá cho một sản phẩm của seller. Giá khởi điểm LUÔN lấy từ sản phẩm, không nhận
     * từ người gọi, để giá hiển thị và giá đấu không thể lệch nhau.
     *
     * @throws ValidationException nếu {@code endTime} đã qua hoặc không sau {@code startTime}
     * @throws ConflictException nếu sản phẩm đang có phiên khác (OPEN, RUNNING hoặc đã có người thắng)
     */
    public Auction createAuction(
            User seller,
            String itemId,
            Instant startTime,
            Instant endTime,
            AntiSnipingPolicy antiSnipingPolicy) {

        Permissions.requireSeller(seller);

        // Khóa theo item: kiểm tra "item còn rảnh" và lưu phiên mới phải là một bước nguyên tử.
        ReentrantLock lock = lockRegistry.itemLock(itemId);
        lock.lock();
        try {
            Item item = itemRepository.findById(itemId)
                    .orElseThrow(() -> new NotFoundException("Item", itemId));

            if (!seller.getId().equals(item.getSellerId())) {
                throw new ForbiddenException("You do not own this item");
            }
            if (endTime != null && !endTime.isAfter(clock.instant())) {
                throw new ValidationException("endTime must be in the future");
            }
            if (hasBlockingAuction(itemId)) {
                throw new ConflictException("Item already has an active or completed auction");
            }

            Auction auction = new Auction(
                    idGenerator.newId(),
                    itemId,
                    seller.getId(),
                    item.getStartingPrice(),
                    startTime,
                    endTime,
                    antiSnipingPolicy == null ? AntiSnipingPolicy.disabled() : antiSnipingPolicy);

            auctionRepository.save(auction);
            return auction;
        } finally {
            lock.unlock();
        }
    }

    /**
     * Seller sở hữu phiên được hủy khi phiên chưa có bid nào. Admin được hủy mọi phiên (xử lý vi
     * phạm), kể cả phiên đã có bid.
     */
    public Auction cancelAuction(User caller, String auctionId) {
        if (caller == null) {
            throw new AuthenticationException("Authentication required");
        }

        Auction auction;
        ReentrantLock lock = lockRegistry.getLock(auctionId);
        lock.lock();
        try {
            auction = findAuction(auctionId);

            boolean isAdmin = Permissions.isAdmin(caller);
            boolean isOwner = caller.getRole() == Role.SELLER
                    && caller.getId().equals(auction.getSellerId());
            if (!isOwner && !isAdmin) {
                throw new ForbiddenException("Only the owning seller or an admin can cancel this auction");
            }
            if (!isAdmin && !auction.getBids().isEmpty()) {
                throw new IllegalStateTransitionException("Cannot cancel an auction that already has bids");
            }

            auction.cancel();
            auctionRepository.save(auction);
        } finally {
            lock.unlock();
        }

        publishQuietly(new AuctionCanceledEvent(auctionId, clock.instant()));
        return auction;
    }

    /** Chỉ người thắng phiên hoặc admin được đánh dấu đã thanh toán. */
    public Auction markPaid(User caller, String auctionId) {
        if (caller == null) {
            throw new AuthenticationException("Authentication required");
        }

        ReentrantLock lock = lockRegistry.getLock(auctionId);
        lock.lock();
        try {
            Auction auction = findAuction(auctionId);

            boolean isWinner = auction.getWinnerId().map(caller.getId()::equals).orElse(false);
            if (!isWinner && !Permissions.isAdmin(caller)) {
                throw new ForbiddenException("Only the winner or an admin can mark this auction as paid");
            }

            auction.markPaid();
            auctionRepository.save(auction);
            return auction;
        } finally {
            lock.unlock();
        }
    }

    public Auction getAuction(String auctionId) {
        return findAuction(auctionId);
    }

    public List<Auction> listAuctions() {
        return auctionRepository.findAll();
    }

    public List<Auction> listAuctionsByStatus(AuctionStatus status) {
        return auctionRepository.findByStatus(status);
    }

    /** Các phiên của một seller (dùng cho LIST_AUCTIONS với {@code mine = true}). */
    public List<Auction> listAuctionsBySeller(String sellerId) {
        if (sellerId == null || sellerId.isBlank()) {
            throw new ValidationException("sellerId is required");
        }
        return auctionRepository.findBySellerId(sellerId);
    }

    /** Lịch sử bid tăng dần theo thời gian (GET_BID_HISTORY, vẽ line chart). */
    public List<BidTransaction> getBidHistory(String auctionId) {
        return findAuction(auctionId).getBids().stream()
                .sorted(Comparator.comparing(BidTransaction::getPlacedAt))
                .toList();
    }

    /**
     * Phiên nào chặn việc mở phiên mới cho cùng item: đang OPEN/RUNNING, hoặc đã kết thúc có người
     * thắng. Phiên bị hủy, hoặc kết thúc mà không ai bid, thì item được đăng lại.
     */
    private boolean hasBlockingAuction(String itemId) {
        return auctionRepository.findAll().stream()
                .filter(auction -> auction.getItemId().equals(itemId))
                .anyMatch(auction -> switch (auction.getStatus()) {
                    case OPEN, RUNNING -> true;
                    case FINISHED, PAID -> auction.getLeaderId().isPresent();
                    case CANCELED -> false;
                });
    }

    private Auction findAuction(String auctionId) {
        return auctionRepository.findById(auctionId)
                .orElseThrow(() -> new NotFoundException("Auction", auctionId));
    }

    private void publishQuietly(DomainEvent event) {
        try {
            eventPublisher.publish(event);
        } catch (RuntimeException e) {
            log.error("Failed to publish {}", event.getClass().getSimpleName(), e);
        }
    }
}
