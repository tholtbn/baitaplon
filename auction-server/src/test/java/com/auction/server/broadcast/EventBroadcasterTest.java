package com.auction.server.broadcast;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.event.AuctionExtendedEvent;
import com.auction.application.event.AuctionFinishedEvent;
import com.auction.application.event.BidPlacedEvent;
import com.auction.contract.event.AuctionFinishedPayload;
import com.auction.contract.event.BidPlacedPayload;
import com.auction.contract.protocol.EventType;
import com.auction.contract.protocol.MessageCodec;
import com.auction.contract.protocol.ServerEvent;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.server.network.SessionRegistry;
import com.auction.server.support.RecordingSession;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class EventBroadcasterTest {

    private static final Instant T = Instant.parse("2026-12-08T12:55:00Z");

    private final SessionRegistry registry = new SessionRegistry();
    private final EventBroadcaster broadcaster = new EventBroadcaster(
        registry,
        id -> id == null ? null : "name-" + id
    );
    private final RecordingSession watcher = new RecordingSession(registry);
    private final RecordingSession other = new RecordingSession(registry);

    @Test
    void bidPlacedGoesOnlyToSubscribersInProtocolFormat() {
        registry.subscribe("a1", watcher);
        registry.subscribe("a2", other);
        BidTransaction bid = new BidTransaction("b1", "a1", "u9", new BigDecimal("250.50"), T);

        broadcaster.on(
            new BidPlacedEvent("a1", bid, new BigDecimal("250.50"), "u9", T.plusSeconds(300), T)
        );

        assertEquals(1, watcher.sentLines.size());
        assertTrue(other.sentLines.isEmpty());
        ServerEvent event = (ServerEvent) MessageCodec.decodeServerMessage(
            watcher.sentLines.get(0)
        );
        assertEquals(EventType.BID_PLACED, event.eventType());
        BidPlacedPayload payload = event.payloadAs(BidPlacedPayload.class);
        assertEquals("b1", payload.bid().id());
        assertEquals(0, new BigDecimal("250.50").compareTo(payload.currentPrice()));
        assertEquals("u9", payload.leaderId());
        assertEquals("name-u9", payload.bid().bidderName());
        assertEquals(T.plusSeconds(300), payload.endTime());
    }

    @Test
    void lifecycleAndExtensionEventsAreMapped() {
        registry.subscribe("a1", watcher);

        broadcaster.on(new AuctionExtendedEvent("a1", T, T.plusSeconds(60), T));
        broadcaster.on(new AuctionFinishedEvent("a1", "u9", new BigDecimal("300"), T));

        assertEquals(2, watcher.sentLines.size());
        assertEquals(
            EventType.AUCTION_EXTENDED,
            ((ServerEvent) MessageCodec.decodeServerMessage(watcher.sentLines.get(0))).eventType()
        );
        AuctionFinishedPayload finished = (
            (ServerEvent) MessageCodec.decodeServerMessage(watcher.sentLines.get(1))
        ).payloadAs(AuctionFinishedPayload.class);
        assertEquals("u9", finished.winnerId());
        assertEquals("name-u9", finished.winnerName());
    }

    @Test
    void noSubscribersMeansNothingIsSent() {
        broadcaster.on(new AuctionFinishedEvent("a1", null, new BigDecimal("100"), T));
        assertTrue(watcher.sentLines.isEmpty());
    }
}
