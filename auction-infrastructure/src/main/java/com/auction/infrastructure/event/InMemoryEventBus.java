package com.auction.infrastructure.event;

import com.auction.application.event.DomainEvent;
import com.auction.application.event.EventListener;
import com.auction.application.port.EventPublisher;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

public class InMemoryEventBus implements EventPublisher {

    private record Entry(Class<? extends DomainEvent> eventType, EventListener<DomainEvent> listener) {}

    private final List<Entry> entries = new CopyOnWriteArrayList<>();

    @Override
    public void publish(DomainEvent event) {
        if (event == null) {
            return;
        }
        for (Entry entry : entries) {
            if (entry.eventType().isInstance(event)) {
                try {
                    entry.listener().on(event);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    public <E extends DomainEvent> void register(Class<E> eventType, EventListener<E> listener) {
        Objects.requireNonNull(eventType, "eventType");
        if (listener != null) {
            entries.add(new Entry(eventType, (EventListener<DomainEvent>) listener));
        }
    }

    @SuppressWarnings("unchecked")
    public <E extends DomainEvent> void register(EventListener<E> listener) {
        if (listener != null) {
            entries.add(new Entry(DomainEvent.class, (EventListener<DomainEvent>) listener));
        }
    }
}
