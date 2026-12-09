package com.auction.application.event;

import java.time.Instant;

public record AuctionCanceledEvent(String auctionId, Instant occurredAt) implements DomainEvent {}
