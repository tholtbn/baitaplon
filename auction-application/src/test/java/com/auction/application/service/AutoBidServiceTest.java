package com.auction.application.service;

import static com.auction.application.support.TestData.money;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.exception.ForbiddenException;
import com.auction.application.support.ServiceFixture;
import com.auction.application.support.TestData;
import com.auction.domain.exception.AuctionClosedException;
import com.auction.domain.exception.InvalidBidException;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.AutoBid;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AutoBidServiceTest {

    private final ServiceFixture f = new ServiceFixture();
    private final AutoBidService autoBids = f.autoBidService;
    private final Seller seller = TestData.seller("s1");
    private final Bidder alice = TestData.bidder("alice");
    private final Bidder bob = TestData.bidder("bob");
    private final Bidder carol = TestData.bidder("carol");

    private Auction auction;

    @BeforeEach
    void setUp() {
        f.itemService.createItem(seller, TestData.phone("i1", "s1", "100"));
        auction = f.auctionService.createAuction(seller, "i1", f.clock.instant(),
                f.clock.instant().plus(Duration.ofHours(1)), null);
    }

    private Auction stored() {
        return f.auctions.findById(auction.getId()).orElseThrow();
    }

    @Test
    void cannotRegisterOnAuctionThatIsNotRunning() {
        assertThrows(AuctionClosedException.class,
                () -> autoBids.setAutoBid(alice, auction.getId(), money("500"), money("10")));
    }

    @Test
    void invalidParametersAreRejected() {
        f.scheduler.processAuctions();

        assertThrows(ForbiddenException.class,
                () -> autoBids.setAutoBid(seller, auction.getId(), money("500"), money("10")));
        assertThrows(ValidationException.class,
                () -> autoBids.setAutoBid(alice, auction.getId(), money("500"), money("0")));
        assertThrows(InvalidBidException.class,
                () -> autoBids.setAutoBid(alice, auction.getId(), money("90"), money("10")));
    }

    @Test
    void autoBidRespondsToManualBidWithoutExceedingMax() {
        f.scheduler.processAuctions();
        AutoBid registered = autoBids.setAutoBid(alice, auction.getId(), money("150"), money("10"));
        assertEquals("alice", registered.bidderId());
        assertEquals("alice", stored().getLeaderId().orElseThrow()); // đặt ngay ở giá khởi điểm

        f.biddingService.placeBid(auction.getId(), bob, money("120"));
        assertEquals("alice", stored().getLeaderId().orElseThrow());
        assertEquals(0, money("130").compareTo(stored().getCurrentPrice()));

        f.biddingService.placeBid(auction.getId(), bob, money("145"));
        assertEquals("bob", stored().getLeaderId().orElseThrow(), "155 vượt maxBid 150 nên alice dừng");
        assertEquals(0, money("145").compareTo(stored().getCurrentPrice()));
    }

    @Test
    void earlierRegistrationWinsWhenMaxBidsAreEqual() {
        f.scheduler.processAuctions();
        autoBids.setAutoBid(alice, auction.getId(), money("200"), money("10"));
        f.clock.advance(Duration.ofSeconds(1));
        autoBids.setAutoBid(carol, auction.getId(), money("200"), money("10"));

        Auction result = stored();
        assertEquals("alice", result.getLeaderId().orElseThrow());
        assertTrue(result.getCurrentPrice().compareTo(money("200")) <= 0, "không bao giờ vượt maxBid");
    }

    @Test
    void removedAutoBidNoLongerResponds() {
        f.scheduler.processAuctions();
        autoBids.setAutoBid(alice, auction.getId(), money("500"), money("10"));
        autoBids.removeAutoBid(alice, auction.getId());

        f.biddingService.placeBid(auction.getId(), bob, money("120"));

        assertEquals("bob", stored().getLeaderId().orElseThrow());
        assertTrue(autoBids.getAutoBids(auction.getId()).isEmpty());
    }
}
