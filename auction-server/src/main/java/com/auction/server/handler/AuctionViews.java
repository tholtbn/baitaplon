package com.auction.server.handler;

import com.auction.application.mapper.DtoMapper;
import com.auction.application.service.ItemService;
import com.auction.application.service.UserService;
import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.BidDto;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.domain.model.item.Item;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Ghép phiên đấu giá với sản phẩm của nó thành {@link AuctionDto} để gửi cho client. */
public class AuctionViews {

    private final ItemService itemService;
    private final UserService userService;

    public AuctionViews(ItemService itemService, UserService userService) {
        this.itemService = itemService;
        this.userService = userService;
    }

    public AuctionDto toDto(Auction auction) {
        return DtoMapper.toAuctionDto(
            auction,
            itemService.getItem(auction.getItemId()),
            userService::displayName
        );
    }

    public List<BidDto> toBidDtos(List<BidTransaction> bids) {
        return DtoMapper.toBidDtos(bids, userService::displayName);
    }

    public List<AuctionDto> toDtos(List<Auction> auctions) {
        Map<String, Item> itemsById = new HashMap<>();
        return auctions
            .stream()
            .map(a ->
                DtoMapper.toAuctionDto(
                    a,
                    itemsById.computeIfAbsent(a.getItemId(), itemService::getItem),
                    userService::displayName
                )
            )
            .toList();
    }
}
