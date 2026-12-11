package com.auction.server.network;

import org.junit.jupiter.api.Test;

import java.net.Socket;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SessionRegistryTest {

    @Test
    void subscribeAndUnsubscribeShouldManageAuctionSubscribers() {
        SessionRegistry registry = new SessionRegistry();
        ClientSession s1 = new ClientSession(new Socket(), registry);
        ClientSession s2 = new ClientSession(new Socket(), registry);

        registry.subscribe("auction-1", s1);
        registry.subscribe("auction-1", s2);

        Set<ClientSession> subscribers = registry.getSubscribers("auction-1");
        assertNotNull(subscribers);
        assertEquals(2, subscribers.size());
        assertTrue(subscribers.contains(s1));
        assertTrue(subscribers.contains(s2));
        assertTrue(s1.getSubscribedAuctions().contains("auction-1"));

        registry.unsubscribe("auction-1", s1);
        subscribers = registry.getSubscribers("auction-1");
        assertEquals(1, subscribers.size());
        assertFalse(subscribers.contains(s1));
        assertTrue(subscribers.contains(s2));
        assertFalse(s1.getSubscribedAuctions().contains("auction-1"));

        registry.removeSessionCompletely(s2);
        subscribers = registry.getSubscribers("auction-1");
        assertTrue(subscribers == null || subscribers.isEmpty());
        assertTrue(s2.getSubscribedAuctions().isEmpty());
    }

    @Test
    void removeSessionCompletelyShouldDetachFromAllSubscribedAuctions() {
        SessionRegistry registry = new SessionRegistry();
        ClientSession session = new ClientSession(new Socket(), registry);

        registry.subscribe("auction-a", session);
        registry.subscribe("auction-b", session);

        registry.removeSessionCompletely(session);

        assertTrue(registry.getSubscribers("auction-a").isEmpty());
        assertTrue(registry.getSubscribers("auction-b").isEmpty());
        assertTrue(session.getSubscribedAuctions().isEmpty());
    }

    @Test
    void shouldHandleUnknownAuctionAndUnsubscribeGracefully() {
        SessionRegistry registry = new SessionRegistry();
        ClientSession session = new ClientSession(new Socket(), registry);

        assertTrue(registry.getSubscribers("non-existent").isEmpty());
        assertDoesNotThrow(() -> registry.unsubscribe("non-existent", session));
        assertDoesNotThrow(() -> registry.removeSessionCompletely(null));
    }
}