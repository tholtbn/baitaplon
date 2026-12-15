package com.auction.infrastructure.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.port.UserRepository;
import com.auction.domain.model.user.Admin;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import com.auction.domain.model.user.User;
import org.junit.jupiter.api.Test;

class JdbcUserRepositoryTest extends RepositoryTestSupport {

    private final UserRepository users = config.users();

    @Test
    void savedUsersComeBackAsTheirConcreteRole() {
        users.save(new Bidder("b1", "alice", "h1", "alice@test.com"));
        users.save(new Seller("s2", "bob", "h2", "bob@test.com"));
        users.save(new Admin("a1", "root", "h3", "root@test.com"));

        User alice = users.findById("b1").orElseThrow();
        assertInstanceOf(Bidder.class, alice);
        assertEquals("alice@test.com", alice.getEmail());
        assertEquals("h1", alice.getPasswordHash());
        assertInstanceOf(Seller.class, users.findByUsername("bob").orElseThrow());
        assertInstanceOf(Admin.class, users.findById("a1").orElseThrow());
        assertEquals(3, users.findAll().size());
    }

    @Test
    void savingTwiceUpdatesInsteadOfDuplicating() {
        users.save(new Bidder("b1", "alice", "old-hash", "alice@test.com"));
        users.save(new Bidder("b1", "alice", "new-hash", "alice@new.com"));

        User alice = users.findById("b1").orElseThrow();
        assertEquals("new-hash", alice.getPasswordHash());
        assertEquals("alice@new.com", alice.getEmail());
        assertEquals(1, users.findAll().size());
    }

    @Test
    void unknownUserIsEmpty() {
        assertFalse(users.findById("nope").isPresent());
        assertFalse(users.findByUsername("nope").isPresent());
        assertTrue(config.isEmpty());
    }
}
