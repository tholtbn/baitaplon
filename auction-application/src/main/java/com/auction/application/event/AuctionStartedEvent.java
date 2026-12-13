package com.auction.application.event;

import java.time.Instant;

public record AuctionStartedEvent(String auctionId, Instant occurredAt) implements DomainEvent {}
