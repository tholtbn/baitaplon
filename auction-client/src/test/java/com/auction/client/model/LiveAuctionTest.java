package com.auction.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.BidDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.event.AuctionExtendedPayload;
import com.auction.contract.event.AuctionFinishedPayload;
import com.auction.contract.event.BidPlacedPayload;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.contract.vocab.Role;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class LiveAuctionTest {

    private static final Instant T = Instant.parse("2026-12-01T10:00:00Z");
    private static final Instant END = T.plusSeconds(600);

    private final LiveAuction live = new LiveAuction();

    @Test
    void lateEventNeverPullsThePriceDown() {
        live.applySnapshot(snapshot(AuctionStatus.RUNNING, "100", null));
        live.applyBidPlaced(placed("b2", "120", "bob", END));
        live.applyBidPlaced(placed("b1", "110", "alice", END));

        assertPrice("120", "bob");
        assertEquals(List.of("b1", "b2"), live.bidsAscending().stream().map(BidDto::id).toList());
    }

    @Test
    void bidSeenInBothHistoryAndEventIsCountedOnce() {
        live.applySnapshot(snapshot(AuctionStatus.RUNNING, "110", "alice"));
        live.applyBidPlaced(placed("b1", "110", "alice", END));
        live.applyHistory(List.of(bid("b1", "110", "alice")));

        assertEquals(1, live.bidsAscending().size());
    }

    @Test
    void historyArrivingAfterNewerEventKeepsTheNewerBid() {
        live.applyBidPlaced(placed("b2", "120", "bob", END));
        live.applySnapshot(snapshot(AuctionStatus.RUNNING, "110", "alice"));
        live.applyHistory(List.of(bid("b1", "110", "alice")));

        assertPrice("120", "bob");
        assertEquals(2, live.bidsAscending().size());
    }

    @Test
    void firstBidAtTheStartingPriceSetsTheLeader() {
        live.applySnapshot(snapshot(AuctionStatus.RUNNING, "100", null));
        live.applyBidPlaced(placed("b1", "100.00", "alice", END));
        assertPrice("100", "alice");
    }

    @Test
    void endTimeOnlyMovesForward() {
        live.applySnapshot(snapshot(AuctionStatus.RUNNING, "100", null));
        live.applyExtended(new AuctionExtendedPayload("a1", END, END.plusSeconds(60), T));
        live.applyBidPlaced(placed("b1", "110", "alice", END));
        assertEquals(END.plusSeconds(60), live.endTime());
    }

    @Test
    void startedEventOpensTheAuctionForBidding() {
        live.applySnapshot(snapshot(AuctionStatus.OPEN, "100", null));
        assertFalse(live.isRunning());
        live.applyStarted();
        assertTrue(live.isRunning());
    }

    @Test
    void statusNeverGoesBack() {
        live.applyCanceled();
        live.applySnapshot(snapshot(AuctionStatus.RUNNING, "100", null));
        live.applyStarted();
        assertEquals(AuctionStatus.CANCELED, live.status());
    }

    @Test
    void onlyTheWinnerOrAdminCanPayAndOnlyOnce() {
        UserDto alice = user("alice", Role.BIDDER);
        UserDto bob = user("bob", Role.BIDDER);
        live.applySnapshot(snapshot(AuctionStatus.RUNNING, "110", "alice"));
        assertFalse(live.canBePaidBy(alice), "phiên chưa kết thúc");

        live.applyFinished(new AuctionFinishedPayload("a1", "alice", money("110"), END, "alice"));
        assertTrue(live.canBePaidBy(alice));
        assertTrue(live.canBePaidBy(user("root", Role.ADMIN)));
        assertFalse(live.canBePaidBy(bob));

        live.applySnapshot(snapshot(AuctionStatus.PAID, "110", "alice"));
        assertFalse(live.canBePaidBy(alice));
    }

    @Test
    void auctionWithoutBidsHasNothingToPay() {
        live.applySnapshot(snapshot(AuctionStatus.RUNNING, "100", null));
        live.applyFinished(new AuctionFinishedPayload("a1", null, money("100"), END, null));
        assertFalse(live.canBePaidBy(user("root", Role.ADMIN)));
        assertTrue(live.leaderName().isEmpty());
    }

    private void assertPrice(String price, String leader) {
        assertEquals(0, money(price).compareTo(live.price()));
        assertEquals(leader, live.leaderName().orElseThrow());
    }

    private static AuctionDto snapshot(AuctionStatus status, String price, String leader) {
        return new AuctionDto("a1", null, "s1", status, money(price), leader, T, END, 0, "seller", leader);
    }

    private static BidPlacedPayload placed(String id, String amount, String bidder, Instant endTime) {
        return new BidPlacedPayload("a1", bid(id, amount, bidder), money(amount), bidder, endTime, T);
    }

    private static BidDto bid(String id, String amount, String bidder) {
        return new BidDto(id, "a1", bidder, money(amount), T, bidder);
    }

    private static UserDto user(String id, Role role) {
        return new UserDto(id, id, id + "@x.com", role, false);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
