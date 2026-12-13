package com.auction.application.service;

import static com.auction.application.support.TestData.money;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.exception.ConflictException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.application.support.ServiceFixture;
import com.auction.application.support.TestData;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class ItemServiceTest {

    private final ServiceFixture f = new ServiceFixture();
    private final ItemService items = f.itemService;
    private final Seller seller = TestData.seller("s1");
    private final Seller otherSeller = TestData.seller("s2");
    private final Bidder bidder = TestData.bidder("b1");

    @Test
    void sellerCreatesAndReadsItem() {
        Item phone = items.createItem(seller, TestData.phone("i1", "s1", "100"));

        assertSame(phone, items.getItem("i1"));
        assertEquals(1, items.listMyItems(seller).size());
        assertTrue(items.listMyItems(otherSeller).isEmpty());
    }

    @Test
    void onlySellerCanCreateAndOnlyForThemselves() {
        assertThrows(ForbiddenException.class,
                () -> items.createItem(bidder, TestData.phone("i1", "b1", "100")));
        assertThrows(ForbiddenException.class,
                () -> items.createItem(seller, TestData.phone("i1", "s2", "100")));
        assertThrows(ValidationException.class, () -> items.createItem(seller, null));
    }

    @Test
    void ownerUpdatesItem() {
        items.createItem(seller, TestData.phone("i1", "s1", "100"));

        Item updated = items.updateItem(seller, "i1", "New name", "desc", money("150"));

        assertEquals("New name", updated.getName());
        assertEquals(0, money("150").compareTo(items.getItem("i1").getStartingPrice()));
    }

    @Test
    void nonOwnerCannotUpdateOrDelete() {
        items.createItem(seller, TestData.phone("i1", "s1", "100"));

        assertThrows(ForbiddenException.class,
                () -> items.updateItem(otherSeller, "i1", "x", "y", money("1")));
        assertThrows(ForbiddenException.class, () -> items.deleteItem(otherSeller, "i1"));
    }

    @Test
    void invalidUpdateIsRejectedAndItemUnchanged() {
        items.createItem(seller, TestData.phone("i1", "s1", "100"));

        assertThrows(ValidationException.class,
                () -> items.updateItem(seller, "i1", "", "y", money("1")));
        assertThrows(ValidationException.class,
                () -> items.updateItem(seller, "i1", "ok", "y", money("-5")));
        assertEquals("Phone i1", items.getItem("i1").getName());
    }

    @Test
    void cannotUpdateItemInActiveAuction() {
        items.createItem(seller, TestData.phone("i1", "s1", "100"));
        f.auctionService.createAuction(seller, "i1", f.clock.instant(),
                f.clock.instant().plus(Duration.ofHours(1)), null);

        assertThrows(ConflictException.class,
                () -> items.updateItem(seller, "i1", "x", "y", money("1")));
    }

    @Test
    void cannotDeleteItemThatWasUsedInAnyAuction() {
        items.createItem(seller, TestData.phone("i1", "s1", "100"));
        Auction auction = f.auctionService.createAuction(seller, "i1", f.clock.instant(),
                f.clock.instant().plus(Duration.ofHours(1)), null);
        f.auctionService.cancelAuction(seller, auction.getId());

        assertThrows(ConflictException.class, () -> items.deleteItem(seller, "i1"));
    }

    @Test
    void ownerDeletesUnusedItem() {
        items.createItem(seller, TestData.phone("i1", "s1", "100"));

        items.deleteItem(seller, "i1");

        assertThrows(NotFoundException.class, () -> items.getItem("i1"));
    }
}
