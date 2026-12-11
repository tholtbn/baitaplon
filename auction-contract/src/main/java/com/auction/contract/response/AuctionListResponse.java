package com.auction.contract.response;

import com.auction.contract.dto.AuctionDto;
import java.util.List;

/** Trả về của LIST_AUCTIONS. Bọc trong object để sau này thêm phân trang mà không đổi kiểu. */
public record AuctionListResponse(List<AuctionDto> auctions) {}
