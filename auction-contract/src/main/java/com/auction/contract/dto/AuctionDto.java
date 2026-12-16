package com.auction.contract.dto;

import com.auction.contract.vocab.AuctionStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * Ảnh chụp một phiên đấu giá. {@code sellerName}, {@code leaderName} là tên đăng nhập để hiển thị;
 * mọi phép so sánh danh tính vẫn dùng id.
 */
public record AuctionDto(String id, ItemDto item, String sellerId, AuctionStatus status,
                         BigDecimal currentPrice, String leaderId, Instant startTime,
                         Instant endTime, int bidCount, String sellerName, String leaderName) {}
