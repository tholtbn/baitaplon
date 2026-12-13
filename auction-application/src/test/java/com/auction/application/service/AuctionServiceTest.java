package com.auction.application.service;

import static com.auction.application.support.TestData.money;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.event.AuctionCanceledEvent;
import com.auction.application.exception.AuthenticationException;
import com.auction.application.exception.ConflictException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.application.support.ServiceFixture;
import com.auction.application.support.TestData;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.exception.IllegalStateTransitionException;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.domain.model.user.Admin;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import com.auction.domain.rule.AntiSnipingPolicy;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AuctionServiceTest {

    private final ServiceFixture f = new ServiceFixture();
    private final AuctionService auctions = f.auctionService;
    private final Seller seller = TestData.seller("s1");
    private final Seller otherSeller = TestData.seller("s2");
    private final Bidder alice = TestData.bidder("alice");
    private final Bidder bob = TestData.bidder("bob");
    private final Admin admin = TestData.admin("admin");

    private Instant now;
    private Instant inOneHour;

    @BeforeEach
    void setUp() {
        f.itemService.createItem(seller, TestData.phone("i1", "s1", "100"));
        now = f.clock.instant();
        inOneHour = now.plus(Duration.ofHours(1));
    }

    private Auction runningAuction() {
        Auction auction = auctions.createAuction(seller, "i1", now, inOneHour, null);
        f.scheduler.processAuctions(); // OPEN -> RUNNING
        return auction;
    }

    @Test
    void createTakesStartingPriceFromItemAndKeepsPolicy() {
        AntiSnipingPolicy policy = new AntiSnipingPolicy(Duration.ofSeconds(10), Duration.ofSeconds(60));

        Auction auction = auctions.createAuction(seller, "i1", now, inOneHour, policy);

        assertEquals(AuctionStatus.OPEN, auction.getStatus());
        assertEquals(0, money("100").compareTo(auction.getStartingPrice()));
        assertEquals(policy, auction.getAntiSnipingPolicy());
        assertEquals(auction, auctions.getAuction(auction.getId()));
    }

    @Test
    void nullPolicyMeansAntiSnipingDisabled() {
        Auction auction = auctions.createAuction(seller, "i1", now, inOneHour, null);
        assertEquals(AntiSnipingPolicy.disabled(), auction.getAntiSnipingPolicy());
    }

    @Test
    void createRulesAreEnforced() {
        assertThrows(ForbiddenException.class,
                () -> auctions.createAuction(alice, "i1", now, inOneHour, null));
        assertThrows(ForbiddenException.class,
                () -> auctions.createAuction(otherSeller, "i1", now, inOneHour, null));
        assertThrows(NotFoundException.class,
                () -> auctions.createAuction(seller, "missing", now, inOneHour, null));
        assertThrows(ValidationException.class,
                () -> auctions.createAuction(seller, "i1", now.minusSeconds(60), now.minusSeconds(1), null));
        assertThrows(ValidationException.class,
                () -> auctions.createAuction(seller, "i1", inOneHour, inOneHour, null));
    }

    @Test
    void itemCannotHaveTwoActiveAuctionsButCanBeRelistedAfterCancel() {
        Auction first = auctions.createAuction(seller, "i1", now, inOneHour, null);
        assertThrows(ConflictException.class,
                () -> auctions.createAuction(seller, "i1", now, inOneHour, null));

        auctions.cancelAuction(seller, first.getId());

        Auction second = auctions.createAuction(seller, "i1", now, inOneHour, null);
        assertEquals(AuctionStatus.OPEN, second.getStatus());
    }

    @Test
    void ownerCancelsAuctionWithoutBidsAndEventIsPublished() {
        Auction auction = auctions.createAuction(seller, "i1", now, inOneHour, null);

        Auction canceled = auctions.cancelAuction(seller, auction.getId());

        assertEquals(AuctionStatus.CANCELED, canceled.getStatus());
        List<AuctionCanceledEvent> events = f.events.eventsOf(AuctionCanceledEvent.class);
        assertEquals(1, events.size());
        assertEquals(auction.getId(), events.get(0).auctionId());
    }

    @Test
    void ownerCannotCancelAfterBidsButAdminCan() {
        Auction auction = runningAuction();
        f.biddingService.placeBid(auction.getId(), alice, money("120"));

        assertThrows(IllegalStateTransitionException.class,
                () -> auctions.cancelAuction(seller, auction.getId()));
        assertThrows(ForbiddenException.class,
                () -> auctions.cancelAuction(otherSeller, auction.getId()));
        assertThrows(AuthenticationException.class, () -> auctions.cancelAuction(null, auction.getId()));

        assertEquals(AuctionStatus.CANCELED, auctions.cancelAuction(admin, auction.getId()).getStatus());
    }

    @Test
    void onlyWinnerOrAdminMarksPaid() {
        Auction auction = runningAuction();
        f.biddingService.placeBid(auction.getId(), alice, money("120"));
        f.clock.set(inOneHour);
        f.scheduler.processAuctions(); // RUNNING -> FINISHED

        assertThrows(ForbiddenException.class, () -> auctions.markPaid(bob, auction.getId()));
        assertThrows(ForbiddenException.class, () -> auctions.markPaid(seller, auction.getId()));

        assertEquals(AuctionStatus.PAID, auctions.markPaid(alice, auction.getId()).getStatus());
    }

    @Test
    void cannotMarkPaidBeforeFinished() {
        Auction auction = runningAuction();
        assertThrows(IllegalStateTransitionException.class, () -> auctions.markPaid(admin, auction.getId()));
    }

    @Test
    void listBySellerAndStatus() {
        Auction auction = auctions.createAuction(seller, "i1", now, inOneHour, null);

        assertEquals(List.of(auction), auctions.listAuctionsBySeller("s1"));
        assertTrue(auctions.listAuctionsBySeller("s2").isEmpty());
        assertEquals(List.of(auction), auctions.listAuctionsByStatus(AuctionStatus.OPEN));
        assertTrue(auctions.listAuctionsByStatus(AuctionStatus.RUNNING).isEmpty());
        assertThrows(ValidationException.class, () -> auctions.listAuctionsBySeller(" "));
    }

    @Test
    void bidHistoryIsOrderedByTime() {
        Auction auction = runningAuction();
        f.biddingService.placeBid(auction.getId(), alice, money("110"));
        f.clock.advance(Duration.ofSeconds(5));
        f.biddingService.placeBid(auction.getId(), bob, money("120"));

        List<BidTransaction> history = auctions.getBidHistory(auction.getId());

        assertEquals(2, history.size());
        assertEquals("alice", history.get(0).getBidderId());
        assertEquals("bob", history.get(1).getBidderId());
        assertTrue(history.get(0).getPlacedAt().isBefore(history.get(1).getPlacedAt()));
    }
}
