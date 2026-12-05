ctionFinishedEvent
 · JAVA
package com.auction.application.event;
 
import java.math.BigDecimal;
import java.time.Instant;
 
public record AuctionFinishedEvent(
        String auctionId,
        String winnerId,
        BigDecimal finalPrice,
        Instant occurredAt) implements DomainEvent {
 
    public AuctionFinishedEvent {
        if (auctionId == null || occurredAt == null) {
            throw new IllegalArgumentException("event fields are required");
        }
    }
 
    public AuctionFinishedEvent(String auctionId, Instant occurredAt) {
        this(auctionId, null, null, occurredAt);
    }
}
 
