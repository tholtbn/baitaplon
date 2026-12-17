package com.auction.server.network;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Danh sách kết nối đang mở và ai đang theo dõi phiên nào. Thread-safe: nhiều luồng client và
 * luồng phát event dùng chung.
 */
public class SessionRegistry {

    private final Set<ClientSession> sessions = ConcurrentHashMap.newKeySet();
    private final Map<String, Set<ClientSession>> subscribersByAuction = new ConcurrentHashMap<>();

    public void register(ClientSession session) {
        if (session != null) {
            sessions.add(session);
        }
    }

    /** Gỡ kết nối và mọi đăng ký theo dõi của nó (gọi khi client ngắt kết nối). */
    public void unregister(ClientSession session) {
        if (session == null) {
            return;
        }
        sessions.remove(session);
        unsubscribeAll(session);
    }

    public void subscribe(String auctionId, ClientSession session) {
        subscribersByAuction
            .computeIfAbsent(auctionId, k -> ConcurrentHashMap.newKeySet())
            .add(session);
        session.markSubscribed(auctionId);
    }

    /** Idempotent: hủy theo dõi phiên chưa từng theo dõi cũng không lỗi. */
    public void unsubscribe(String auctionId, ClientSession session) {
        Set<ClientSession> subscribers = subscribersByAuction.get(auctionId);
        if (subscribers != null) {
            subscribers.remove(session);
            if (subscribers.isEmpty()) {
                subscribersByAuction.remove(auctionId, subscribers);
            }
        }
        session.markUnsubscribed(auctionId);
    }

    public void unsubscribeAll(ClientSession session) {
        for (String auctionId : session.subscribedAuctions()) {
            unsubscribe(auctionId, session);
        }
    }

    /** Bản sao danh sách người đang theo dõi phiên (rỗng nếu không có ai). */
    public Set<ClientSession> subscribersOf(String auctionId) {
        Set<ClientSession> subscribers = subscribersByAuction.get(auctionId);
        return subscribers == null ? Set.of() : Set.copyOf(subscribers);
    }

    public Set<ClientSession> allSessions() {
        return Set.copyOf(sessions);
    }
}
