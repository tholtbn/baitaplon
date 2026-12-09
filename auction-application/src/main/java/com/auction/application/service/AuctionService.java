package com.auction.application.service;

import com.auction.application.concurrency.AuctionLockRegistry;
import com.auction.application.event.AuctionCanceledEvent;
import com.auction.application.exception.AuthenticationException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.application.port.AuctionRepository;
import com.auction.application.port.EventPublisher;
import com.auction.application.port.IdGenerator;
import com.auction.application.port.ItemRepository;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.exception.IllegalStateTransitionException;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.user.User;
import com.auction.domain.rule.AntiSnipingPolicy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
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

    public Auction createAuction(
            User seller,
            String itemId,
            BigDecimal startingPrice,
            Instant startTime,
            Instant endTime,
            AntiSnipingPolicy antiSnipingPolicy) {

        Permissions.requireSeller(seller);

        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new NotFoundException("Item", itemId));

        if (!seller.getId().equals(item.getSellerId())) {
            throw new ForbiddenException("You do not own this item");
        }

        Auction auction = new Auction(
                idGenerator.newId(),
                itemId,
                seller.getId(),
                startingPrice,
                startTime,
                endTime,
                antiSnipingPolicy == null ? AntiSnipingPolicy.disabled() : antiSnipingPolicy
        );

        auctionRepository.save(auction);
        return auction;
    }

    /** Chỉ seller sở hữu phiên được hủy, và chỉ khi phiên chưa có bid nào. */
    public void cancelAuction(User seller, String auctionId) {
        Permissions.requireSeller(seller);

        ReentrantLock lock = lockRegistry.getLock(auctionId);
        lock.lock();
        try {
            Auction auction = findAuction(auctionId);

            if (!seller.getId().equals(auction.getSellerId())) {
                throw new ForbiddenException("You do not own this auction");
            }
            if (!auction.getBids().isEmpty()) {
                throw new IllegalStateTransitionException("Cannot cancel an auction that already has bids");
            }

            auction.cancel();
            auctionRepository.save(auction);
        } finally {
            lock.unlock();
        }

        publishQuietly(new AuctionCanceledEvent(auctionId, clock.instant()));
    }

    /** Chỉ người thắng phiên hoặc admin được đánh dấu đã thanh toán. */
    public void markPaid(User caller, String auctionId) {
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

    private Auction findAuction(String auctionId) {
        return auctionRepository.findById(auctionId)
                .orElseThrow(() -> new NotFoundException("Auction", auctionId));
    }

    private void publishQuietly(com.auction.application.event.DomainEvent event) {
        try {
            eventPublisher.publish(event);
        } catch (RuntimeException e) {
            log.error("Failed to publish {}", event.getClass().getSimpleName(), e);
        }
    }
}
