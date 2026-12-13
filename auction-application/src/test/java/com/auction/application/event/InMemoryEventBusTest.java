package com.auction.application.event;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class InMemoryEventBusTest {

    private final InMemoryEventBus bus = new InMemoryEventBus();
    private final AuctionStartedEvent started = new AuctionStartedEvent("a1", Instant.EPOCH);
    private final AuctionCanceledEvent canceled = new AuctionCanceledEvent("a1", Instant.EPOCH);

    @Test
    void typedListenerOnlyReceivesItsType() {
        List<AuctionStartedEvent> received = new ArrayList<>();
        bus.subscribe(AuctionStartedEvent.class, received::add);

        bus.publish(started);
        bus.publish(canceled);

        assertEquals(List.of(started), received);
    }

    @Test
    void globalListenerReceivesEverything() {
        List<DomainEvent> received = new ArrayList<>();
        bus.register(received::add);

        bus.publish(started);
        bus.publish(canceled);

        assertEquals(List.of(started, canceled), received);
    }

    @Test
    void failingListenerDoesNotStopOthers() {
        List<DomainEvent> received = new ArrayList<>();
        bus.register(e -> { throw new IllegalStateException("boom"); });
        bus.register(received::add);

        assertDoesNotThrow(() -> bus.publish(started));
        assertEquals(1, received.size());
    }

    @Test
    void unsubscribedListenerStopsReceiving() {
        List<AuctionStartedEvent> received = new ArrayList<>();
        EventListener<AuctionStartedEvent> listener = received::add;
        bus.subscribe(AuctionStartedEvent.class, listener);
        bus.unsubscribe(AuctionStartedEvent.class, listener);

        bus.publish(started);

        assertTrue(received.isEmpty());
    }
}
