package com.auction.contract.request;

import com.auction.contract.vocab.AuctionStatus;

/**
 * LIST_AUCTIONS. Payload có thể bỏ trống (lấy tất cả).
 *
 * @param status null = mọi trạng thái
 * @param mine true = chỉ phiên của chính người gọi (Seller xem phiên của mình)
 */
public record ListAuctionsRequest(AuctionStatus status, Boolean mine) {}
