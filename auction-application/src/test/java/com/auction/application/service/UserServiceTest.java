package com.auction.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.application.support.ServiceFixture;
import com.auction.application.support.TestData;
import com.auction.contract.vocab.Role;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.user.Admin;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import com.auction.domain.model.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UserServiceTest {

    private final ServiceFixture f = new ServiceFixture();
    private final UserService users = f.userService;
    private final Admin admin = TestData.admin("admin");
    private final Bidder bidder = TestData.bidder("b1");

    @BeforeEach
    void setUp() {
        f.users.save(admin);
        f.users.save(bidder);
    }

    @Test
    void adminListsAllUsers() {
        assertEquals(2, users.listUsers(admin).size());
    }

    @Test
    void nonAdminCannotListOrBlock() {
        assertThrows(ForbiddenException.class, () -> users.listUsers(bidder));
        assertThrows(ForbiddenException.class, () -> users.blockUser(bidder, admin.getId()));
    }

    @Test
    void blockAndUnblock() {
        users.blockUser(admin, bidder.getId());
        assertTrue(users.isBlocked(bidder.getId()));

        users.unblockUser(admin, bidder.getId());
        assertFalse(users.isBlocked(bidder.getId()));
    }

    @Test
    void blockingUnknownUserIsNotFound() {
        assertThrows(NotFoundException.class, () -> users.blockUser(admin, "ghost"));
    }

    @Test
    void adminCannotBlockThemselves() {
        assertThrows(ValidationException.class, () -> users.blockUser(admin, admin.getId()));
        assertFalse(users.isBlocked(admin.getId()));
    }

    @Test
    void bidderSwitchesToSellerAndBackKeepingTheSameAccount() {
        User seller = users.switchRole(bidder, Role.SELLER);
        assertInstanceOf(Seller.class, seller);
        assertEquals(bidder.getId(), seller.getId());
        assertEquals(bidder.getPasswordHash(), seller.getPasswordHash());
        assertInstanceOf(Seller.class, f.users.findById(bidder.getId()).orElseThrow(), "phải được lưu lại");

        User back = users.switchRole(seller, Role.BIDDER);
        assertInstanceOf(Bidder.class, back);
        assertSame(back, users.switchRole(back, Role.BIDDER), "đã ở chế độ đó thì giữ nguyên");
    }

    @Test
    void switchRoleRules() {
        assertThrows(ForbiddenException.class, () -> users.switchRole(admin, Role.SELLER));
        assertThrows(ValidationException.class, () -> users.switchRole(bidder, Role.ADMIN));
        assertThrows(ValidationException.class, () -> users.switchRole(bidder, null));
    }
}
