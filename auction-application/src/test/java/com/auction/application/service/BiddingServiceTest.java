package com.auction.application.service;

import static com.auction.application.support.TestData.money;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.event.AuctionExtendedEvent;
import com.auction.application.event.BidPlacedEvent;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.application.support.ServiceFixture;
import com.auction.application.support.TestData;
import com.auction.domain.exception.AuctionClosedException;
import com.auction.domain.exception.InvalidBidException;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import com.auction.domain.rule.AntiSnipingPolicy;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BiddingServiceTest {

    private final ServiceFixture f = new ServiceFixture();
    private final BiddingService bidding = f.biddingService;
    private final Seller seller = TestData.seller("s1");
    private final Bidder alice = TestData.bidder("alice");
    private final Bidder bob = TestData.bidder("bob");

    private Instant end;
    private Auction auction;

    @BeforeEach
    void setUp() {
        f.itemService.createItem(seller, TestData.phone("i1", "s1", "100"));
        end = f.clock.instant().plus(Duration.ofMinutes(10));
        // Bid trong 10 giây cuối thì gia hạn thêm 60 giây.
        AntiSnipingPolicy policy = new AntiSnipingPolicy(Duration.ofSeconds(10), Duration.ofSeconds(60));
        auction = f.auctionService.createAuction(seller, "i1", f.clock.instant(), end, policy);
        f.scheduler.processAuctions();
        f.events.clear();
    }

    @Test
    void validBidUpdatesLeaderAndPublishesEvent() {
        bidding.placeBid(auction.getId(), alice, money("100"));
        bidding.placeBid(auction.getId(), bob, money("130"));

        Auction stored = f.auctions.findById(auction.getId()).orElseThrow();
        assertEquals("bob", stored.getLeaderId().orElseThrow());
        assertEquals(0, money("130").compareTo(stored.getCurrentPrice()));

        List<BidPlacedEvent> events = f.events.eventsOf(BidPlacedEvent.class);
        assertEquals(2, events.size());
        assertEquals("bob", events.get(1).leaderId());
    }

    @Test
    void lowOrEqualBidIsRejectedAndPriceUnchanged() {
        bidding.placeBid(auction.getId(), alice, money("120"));

        assertThrows(InvalidBidException.class, () -> bidding.placeBid(auction.getId(), bob, money("120")));
        assertThrows(InvalidBidException.class, () -> bidding.placeBid(auction.getId(), bob, money("110")));
        assertEquals(0, money("120").compareTo(f.auctions.findById(auction.getId()).orElseThrow().getCurrentPrice()));
    }

    @Test
    void onlyBiddersCanBidAndAuctionMustExist() {
        assertThrows(ForbiddenException.class, () -> bidding.placeBid(auction.getId(), seller, money("150")));
        assertThrows(NotFoundException.class, () -> bidding.placeBid("missing", alice, money("150")));
    }

    @Test
    void bidAfterEndIsRejected() {
        f.clock.set(end);
        assertThrows(AuctionClosedException.class, () -> bidding.placeBid(auction.getId(), alice, money("150")));
    }

    @Test
    void lastSecondBidExtendsAuctionAndPublishesExtendedEvent() {
        f.clock.set(end.minusSeconds(5));

        bidding.placeBid(auction.getId(), alice, money("150"));

        Auction stored = f.auctions.findById(auction.getId()).orElseThrow();
        assertEquals(end.plusSeconds(60), stored.getEndTime());

        List<AuctionExtendedEvent> extended = f.events.eventsOf(AuctionExtendedEvent.class);
        assertEquals(1, extended.size());
        assertEquals(end, extended.get(0).previousEndTime());
        assertEquals(end.plusSeconds(60), extended.get(0).newEndTime());
        // protocol.md mục 5: BID_PLACED trước, AUCTION_EXTENDED sau.
        assertTrue(f.events.events().get(0) instanceof BidPlacedEvent);
    }

    @Test
    void earlyBidDoesNotExtend() {
        bidding.placeBid(auction.getId(), alice, money("150"));
        assertTrue(f.events.eventsOf(AuctionExtendedEvent.class).isEmpty());
    }
}
