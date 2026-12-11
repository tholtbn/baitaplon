package com.auction.server.network;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public class SessionRegistry {
    private final ConcurrentHashMap<String, Set<ClientSession>> auctionSubscriptions = new ConcurrentHashMap<>();

    public void subscribe(String auctionId, ClientSession session) {
        if (auctionId == null || auctionId.isBlank() || session == null) {
            return;
        }
        auctionSubscriptions.computeIfAbsent(auctionId, k -> ConcurrentHashMap.newKeySet()).add(session);
        session.addSubscribedAuction(auctionId);
    }

    public void unsubscribe(String auctionId, ClientSession session) {
        if (auctionId == null || session == null) {
            return;
        }
        Set<ClientSession> sessions = auctionSubscriptions.get(auctionId);
        if (sessions != null) {
            sessions.remove(session);
            if (sessions.isEmpty()) {
                auctionSubscriptions.remove(auctionId, sessions);
            }
        }
        session.removeSubscribedAuction(auctionId);
    }

    public void removeSessionCompletely(ClientSession session) {
        if (session == null) {
            return;
        }
        for (String auctionId : session.getSubscribedAuctions()) {
            unsubscribe(auctionId, session);
        }
    }

    public Set<ClientSession> getSubscribers(String auctionId) {
        if (auctionId == null) {
            return Set.of();
        }
        Set<ClientSession> sessions = auctionSubscriptions.get(auctionId);
        return sessions == null || sessions.isEmpty() ? Set.of() : Set.copyOf(sessions);
    }
}
