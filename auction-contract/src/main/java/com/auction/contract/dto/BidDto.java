package com.auction.contract.dto;

import java.math.BigDecimal;
import java.time.Instant;

/** Một lượt đặt giá. {@code bidderName} là tên đăng nhập, chỉ để hiển thị. */
public record BidDto(String id, String auctionId, String bidderId,
                     BigDecimal amount, Instant placedAt, String bidderName) {}
