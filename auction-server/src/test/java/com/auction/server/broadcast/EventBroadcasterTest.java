package com.auction.server.broadcast;

import com.auction.application.event.BidPlacedEvent;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.server.network.ClientSession;
import com.auction.server.network.SessionRegistry;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.Socket;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EventBroadcasterTest {

    static class RecordingSession extends ClientSession {
        final List<String> receivedMessages = Collections.synchronizedList(new ArrayList<>());

        RecordingSession(SessionRegistry registry) {
            super(new Socket(), registry);
        }

        @Override
        public synchronized void sendResponse(String jsonResponse) {
            receivedMessages.add(jsonResponse);
        }
    }

    @Test
    void shouldBroadcastBidPlacedEventOnlyToSubscribedSessions() {
        SessionRegistry registry = new SessionRegistry();
        EventBroadcaster broadcaster = new EventBroadcaster(registry);

        RecordingSession subSession = new RecordingSession(registry);
        RecordingSession otherSession = new RecordingSession(registry);

        registry.subscribe("auction-100", subSession);
        registry.subscribe("auction-200", otherSession);

        Instant occurredAt = Instant.parse("2026-12-08T12:55:00Z");
        Instant endTime = Instant.parse("2026-12-08T13:00:00Z");
        BidTransaction bid = createSampleBid(occurredAt);

        BidPlacedEvent event = new BidPlacedEvent(
                "auction-100",
                bid,
                new BigDecimal("250.50"),
                "user-9",
                endTime,
                occurredAt
        );

        broadcaster.on(event);

        assertEquals(1, subSession.receivedMessages.size());
        String payload = subSession.receivedMessages.get(0);
        assertTrue(payload.contains("\"type\":\"BID_PLACED\""));
        assertTrue(payload.contains("\"auctionId\":\"auction-100\""));
        assertTrue(payload.contains("\"currentPrice\":250.50"));
        assertTrue(payload.contains("\"leaderId\":\"user-9\""));
        assertTrue(payload.contains("\"endTime\":\"2026-12-08T13:00:00Z\""));
        assertTrue(payload.contains("\"occurredAt\":\"2026-12-08T12:55:00Z\""));

        assertTrue(otherSession.receivedMessages.isEmpty());
    }

    private static BidTransaction createSampleBid(Instant occurredAt) {
        // Nếu BidTransaction có constructor khác hoặc static factory, bấm Alt + Enter để khớp đúng chữ ký
        return new BidTransaction(
                "bid-1",
                "auction-100",
                "user-9",
                new BigDecimal("250.50"),
                occurredAt
        );
    }
}
