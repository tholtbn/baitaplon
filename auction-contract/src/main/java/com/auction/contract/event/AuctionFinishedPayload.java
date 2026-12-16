package com.auction.contract.event;

import java.math.BigDecimal;
import java.time.Instant;

/** Event AUCTION_FINISHED. {@code winnerId} null nếu phiên kết thúc mà không có bid nào. */
public record AuctionFinishedPayload(String auctionId, String winnerId,
                                     BigDecimal finalPrice, Instant occurredAt, String winnerName) {}
