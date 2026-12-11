package com.auction.contract.event;

import java.time.Instant;

/** Payload chung cho event AUCTION_STARTED và AUCTION_CANCELED (chỉ cần biết phiên nào, lúc nào). */
public record AuctionLifecyclePayload(String auctionId, Instant occurredAt) {}
