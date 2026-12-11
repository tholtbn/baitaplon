package com.auction.application.support;

import com.auction.application.concurrency.AuctionLockRegistry;
import com.auction.application.scheduler.AuctionLifecycleScheduler;
import com.auction.application.service.AuctionService;
import com.auction.application.service.AuthService;
import com.auction.application.service.AutoBidService;
import com.auction.application.service.BiddingService;
import com.auction.application.service.ItemService;
import com.auction.application.service.UserService;
import java.time.Instant;

/**
 * Nối toàn bộ service với fake, giống cách ServerMain nối với bản thật: MỘT lock registry,
 * MỘT event publisher, MỘT clock dùng chung.
 */
public final class ServiceFixture {

    public static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    public final MutableClock clock = new MutableClock(T0);
    public final AuctionLockRegistry locks = new AuctionLockRegistry();
    public final RecordingEventPublisher events = new RecordingEventPublisher();
    public final InMemoryUserRepository users = new InMemoryUserRepository();
    public final InMemoryItemRepository items = new InMemoryItemRepository();
    public final InMemoryAuctionRepository auctions = new InMemoryAuctionRepository();
    public final InMemoryAutoBidRepository autoBids = new InMemoryAutoBidRepository();
    public final InMemoryBlockList blockList = new InMemoryBlockList();
    public final FakeTokenService tokens = new FakeTokenService();
    public final SequentialIdGenerator ids = new SequentialIdGenerator();

    public final AuthService authService =
            new AuthService(users, new FakePasswordHasher(), tokens, blockList, ids);
    public final UserService userService = new UserService(users, blockList);
    public final ItemService itemService = new ItemService(items, auctions, locks);
    public final AuctionService auctionService =
            new AuctionService(auctions, items, locks, events, ids, clock);
    public final AutoBidService autoBidService =
            new AutoBidService(autoBids, auctions, locks, events, clock);
    public final BiddingService biddingService =
            new BiddingService(auctions, autoBidService, locks, events, clock);
    public final AuctionLifecycleScheduler scheduler =
            new AuctionLifecycleScheduler(auctions, locks, events, clock);
}
