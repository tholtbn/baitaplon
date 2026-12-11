package com.auction.contract.response;

import com.auction.contract.dto.ItemDto;
import java.util.List;

/** Trả về của LIST_MY_ITEMS. */
public record ItemListResponse(List<ItemDto> items) {}
