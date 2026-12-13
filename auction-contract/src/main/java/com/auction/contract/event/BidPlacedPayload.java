package com.auction.contract.event;

import com.auction.contract.dto.BidDto;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Event BID_PLACED. Mỗi bid (kể cả bid do auto-bid sinh ra) phát một event riêng, theo đúng thứ tự
 * đặt giá. {@code endTime} là thời điểm kết thúc sau bid này (đã tính anti-sniping).
 */
public record BidPlacedPayload(String auctionId, BidDto bid, BigDecimal currentPrice,
                               String leaderId, Instant endTime,
                               Instant occurredAt) {}