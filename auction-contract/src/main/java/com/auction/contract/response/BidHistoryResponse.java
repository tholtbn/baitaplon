package com.auction.contract.response;

import com.auction.contract.dto.BidDto;
import java.util.List;

/** Trả về của GET_BID_HISTORY: sắp xếp theo thời gian tăng dần (dùng thẳng cho line chart). */
public record BidHistoryResponse(String auctionId, List<BidDto> bids) {}
