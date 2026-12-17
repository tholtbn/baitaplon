package com.auction.server.network;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.server.support.RecordingSession;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SessionRegistryTest {

    private final SessionRegistry registry = new SessionRegistry();
    private final RecordingSession s1 = new RecordingSession(registry);
    private final RecordingSession s2 = new RecordingSession(registry);

    @Test
    void subscribeAndUnsubscribe() {
        registry.subscribe("a1", s1);
        registry.subscribe("a1", s2);
        assertEquals(Set.of(s1, s2), registry.subscribersOf("a1"));
        assertEquals(Set.of("a1"), s1.subscribedAuctions());

        registry.unsubscribe("a1", s1);
        assertEquals(Set.of(s2), registry.subscribersOf("a1"));
        assertTrue(s1.subscribedAuctions().isEmpty());
    }

    @Test
    void unregisterRemovesEverySubscription() {
        registry.register(s1);
        registry.subscribe("a1", s1);
        registry.subscribe("a2", s1);

        registry.unregister(s1);

        assertTrue(registry.subscribersOf("a1").isEmpty());
        assertTrue(registry.subscribersOf("a2").isEmpty());
        assertTrue(registry.allSessions().isEmpty());
    }

    @Test
    void unknownAuctionAndRepeatedUnsubscribeAreHarmless() {
        assertTrue(registry.subscribersOf("nope").isEmpty());
        assertDoesNotThrow(() -> registry.unsubscribe("nope", s1));
        assertDoesNotThrow(() -> registry.unregister(null));
    }
}
