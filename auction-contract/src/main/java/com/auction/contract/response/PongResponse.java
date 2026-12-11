package com.auction.contract.response;

import java.time.Instant;

/** Trả về của PING. Client so với giờ máy mình để hiệu chỉnh đồng hồ đếm ngược. */
public record PongResponse(Instant serverTime) {}
