package com.auction.contract.event;

import java.time.Instant;

/** Event AUCTION_EXTENDED: anti-sniping vừa kéo dài phiên. */
public record AuctionExtendedPayload(String auctionId, Instant previousEndTime,
                                     Instant newEndTime, Instant occurredAt) {}
