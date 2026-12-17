package com.auction.application.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.exception.AuthenticationException;
import com.auction.application.exception.DuplicateUserException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.support.ServiceFixture;
import com.auction.contract.vocab.Role;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import com.auction.domain.model.user.User;
import org.junit.jupiter.api.Test;

class AuthServiceTest {

    private final ServiceFixture f = new ServiceFixture();
    private final AuthService auth = f.authService;

    @Test
    void registerCreatesConcreteSubclassForRole() {
        User bidder = auth.register("alice", "secret", "a@x.com", Role.BIDDER);
        User seller = auth.register("bob", "secret", "b@x.com", Role.SELLER);

        assertInstanceOf(Bidder.class, bidder);
        assertInstanceOf(Seller.class, seller);
        assertNotEquals("secret", bidder.getPasswordHash(), "mật khẩu phải được băm");
    }

    @Test
    void registerWithoutRoleDefaultsToBidder() {
        assertEquals(Role.BIDDER, auth.register("carol", "secret", "c@x.com", null).getRole());
    }

    @Test
    void registerAsAdminIsForbidden() {
        assertThrows(ForbiddenException.class,
                () -> auth.register("eve", "secret", "e@x.com", Role.ADMIN));
    }

    @Test
    void duplicateUsernameIsRejected() {
        auth.register("alice", "secret", "a@x.com", Role.BIDDER);
        assertThrows(DuplicateUserException.class,
                () -> auth.register("alice", "other1", "a2@x.com", Role.SELLER));
    }

    @Test
    void blankFieldsAreRejected() {
        assertThrows(ValidationException.class, () -> auth.register(" ", "secret", "a@x.com", null));
        assertThrows(ValidationException.class, () -> auth.register("alice", "", "a@x.com", null));
        assertThrows(ValidationException.class, () -> auth.register("alice", "secret", null, null));
    }

    @Test
    void loginReturnsTokenThatAuthenticatesTheSameUser() {
        User created = auth.register("alice", "secret", "a@x.com", Role.BIDDER);

        AuthService.LoginResult result = auth.login("alice", "secret");

        assertEquals(created, result.user());
        assertEquals(created, auth.authenticate(result.token()));
    }

    @Test
    void wrongPasswordOrUnknownUserIsUnauthenticated() {
        auth.register("alice", "secret", "a@x.com", Role.BIDDER);

        assertThrows(AuthenticationException.class, () -> auth.login("alice", "wrong"));
        assertThrows(AuthenticationException.class, () -> auth.login("nobody", "secret"));
        assertThrows(AuthenticationException.class, () -> auth.login(null, null));
    }

    @Test
    void blockedAccountCannotLoginAndLosesExistingToken() {
        User alice = auth.register("alice", "secret", "a@x.com", Role.BIDDER);
        String token = auth.login("alice", "secret").token();

        f.blockList.block(alice.getId());

        assertThrows(ForbiddenException.class, () -> auth.login("alice", "secret"));
        assertThrows(AuthenticationException.class, () -> auth.authenticate(token));
        assertTrue(f.tokens.userIdOf(token).isEmpty(), "token của tài khoản bị khóa phải bị hủy");
    }

    @Test
    void logoutInvalidatesToken() {
        auth.register("alice", "secret", "a@x.com", Role.BIDDER);
        String token = auth.login("alice", "secret").token();

        auth.logout(token);

        assertThrows(AuthenticationException.class, () -> auth.authenticate(token));
    }

    @Test
    void missingOrUnknownTokenIsUnauthenticated() {
        assertThrows(AuthenticationException.class, () -> auth.authenticate(null));
        assertThrows(AuthenticationException.class, () -> auth.authenticate("no-such-token"));
    }

    @Test
    void registrationValidatesFormatAndNormalizesEmail() {
        User user = auth.register("dave", "secret1", "  Dave@Company.COM.vn ", null);
        assertEquals("dave@company.com.vn", user.getEmail());

        assertThrows(ValidationException.class, () -> auth.register("erin", "secret1", "erin-at-gmail", null));
        assertThrows(ValidationException.class, () -> auth.register("erin", "mậtkhẩu1", "erin@gmail.com", null));
        assertThrows(ValidationException.class, () -> auth.register("admin", "secret1", "x@gmail.com", null));
    }
}
