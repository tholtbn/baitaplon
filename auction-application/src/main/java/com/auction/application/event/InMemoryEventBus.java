package com.auction.application.event;

import com.auction.application.port.EventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Event bus trong bộ nhớ, thread-safe. Hai cách đăng ký:
 * {@link #subscribe} theo từng loại event, {@link #register} nhận mọi event (dùng cho broadcaster).
 * Một listener ném exception không làm hỏng listener khác hay luồng gọi publish.
 */
public class InMemoryEventBus implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(InMemoryEventBus.class);

    private final ConcurrentHashMap<Class<?>, CopyOnWriteArrayList<EventListener<?>>> listeners =
            new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<EventListener<DomainEvent>> globalListeners =
            new CopyOnWriteArrayList<>();

    public <E extends DomainEvent> void subscribe(Class<E> eventType, EventListener<E> listener) {
        listeners.computeIfAbsent(eventType, key -> new CopyOnWriteArrayList<>()).add(listener);
    }

    public <E extends DomainEvent> void unsubscribe(Class<E> eventType, EventListener<E> listener) {
        List<EventListener<?>> eventListeners = listeners.get(eventType);
        if (eventListeners != null) {
            eventListeners.remove(listener);
        }
    }

    /** Đăng ký listener nhận mọi loại event. */
    public void register(EventListener<DomainEvent> listener) {
        if (listener != null) {
            globalListeners.add(listener);
        }
    }

    public void unregister(EventListener<DomainEvent> listener) {
        globalListeners.remove(listener);
    }

    @Override
    public void publish(DomainEvent event) {
        List<EventListener<?>> typed = listeners.get(event.getClass());
        if (typed != null) {
            for (EventListener<?> listener : typed) {
                notifyListener(listener, event);
            }
        }
        for (EventListener<DomainEvent> listener : globalListeners) {
            notifyListener(listener, event);
        }
    }

    @SuppressWarnings("unchecked")
    private <E extends DomainEvent> void notifyListener(EventListener<?> listener, DomainEvent event) {
        try {
            ((EventListener<E>) listener).on((E) event);
        } catch (Exception e) {
            log.error("Listener failed for {}", event.getClass().getSimpleName(), e);
        }
    }
}
