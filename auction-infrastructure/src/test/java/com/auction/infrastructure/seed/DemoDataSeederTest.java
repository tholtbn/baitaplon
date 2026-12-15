package com.auction.infrastructure.seed;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.contract.vocab.Role;
import com.auction.domain.model.user.Bidder;
import com.auction.infrastructure.TestDatabase;
import com.auction.infrastructure.config.AppConfig;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DemoDataSeederTest {

    private final AppConfig config = new AppConfig(TestDatabase.newInMemory());
    private final DemoDataSeeder seeder = new DemoDataSeeder(
        config.users(),
        config.items(),
        config.auctions(),
        config.passwordHasher(),
        config.ids(),
        Clock.fixed(Instant.parse("2026-12-01T10:00:00Z"), ZoneOffset.UTC)
    );

    @Test
    void seedsDemoAccountsItemsAndAuctionsOnlyOnce() {
        assertTrue(seeder.seedIfEmpty());
        assertFalse(seeder.seedIfEmpty());

        assertEquals(4, config.users().findAll().size());
        assertEquals(Role.ADMIN, config.users().findByUsername("admin").orElseThrow().getRole());
        String sellerId = config.users().findByUsername("seller1").orElseThrow().getId();
        assertEquals(3, config.items().findBySellerId(sellerId).size());
        assertEquals(3, config.auctions().findAll().size());
        assertTrue(
            config
                .passwordHasher()
                .matches(
                    DemoDataSeeder.DEMO_PASSWORD,
                    config.users().findByUsername("bidder1").orElseThrow().getPasswordHash()
                )
        );
    }

    @Test
    void ensureAdminCreatesExactlyOneAdminOnAnExistingDatabase() {
        config.users().save(new Bidder("u1", "early", "hash", "e@x.com"));

        assertFalse(seeder.seedIfEmpty(), "đã có người dùng nên không nạp demo");
        assertTrue(seeder.ensureAdmin());
        assertFalse(seeder.ensureAdmin(), "không tạo trùng");
        assertEquals(Role.ADMIN, config.users().findByUsername("admin").orElseThrow().getRole());
    }
}
