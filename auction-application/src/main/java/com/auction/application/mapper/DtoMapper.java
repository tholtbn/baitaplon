package com.auction.application.mapper;

import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.BidDto;
import com.auction.contract.dto.ItemDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.contract.vocab.ItemType;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.auction.BidTransaction;
import com.auction.domain.model.item.Art;
import com.auction.domain.model.item.Electronics;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.item.Vehicle;
import com.auction.domain.model.user.User;

import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

public final class DtoMapper {

    private DtoMapper() {
    }

    public static ItemDto toItemDto(Item item) {
        Map<String, String> attributes = switch (item) {
            case Electronics electronics -> Map.of(
                    "brand", electronics.getBrand(),
                    "warrantyMonths", String.valueOf(electronics.getWarrantyMonths())
            );
            case Art art -> Map.of(
                    "artist", art.getArtist(),
                    "creationYear", String.valueOf(art.getCreationYear())
            );
            case Vehicle vehicle -> Map.of(
                    "make", vehicle.getMake(),
                    "model", vehicle.getModel(),
                    "manufactureYear", String.valueOf(vehicle.getManufactureYear())
            );
            default -> Map.of();
        };

        return new ItemDto(
                item.getId(),
                item.getSellerId(),
                item.getName(),
                item.getDescription(),
                item.getStartingPrice(),
                ItemType.valueOf(item.getType().name()),
                attributes
        );
    }

    /** @param nameOf đổi id người dùng thành tên đăng nhập để hiển thị (nhận null, trả null) */
    public static BidDto toBidDto(BidTransaction bid, UnaryOperator<String> nameOf) {
        return new BidDto(
                bid.getId(),
                bid.getAuctionId(),
                bid.getBidderId(),
                bid.getAmount(),
                bid.getPlacedAt(),
                nameOf.apply(bid.getBidderId())
        );
    }

    /** @param nameOf đổi id người dùng thành tên đăng nhập để hiển thị (nhận null, trả null) */
    public static AuctionDto toAuctionDto(Auction auction, Item item, UnaryOperator<String> nameOf) {
        String leaderId = auction.getLeaderId().orElse(null);
        return new AuctionDto(
                auction.getId(),
                toItemDto(item),
                auction.getSellerId(),
                AuctionStatus.valueOf(auction.getStatus().name()),
                auction.getCurrentPrice(),
                leaderId,
                auction.getStartTime(),
                auction.getEndTime(),
                auction.getBids().size(),
                nameOf.apply(auction.getSellerId()),
                nameOf.apply(leaderId)
        );
    }

    public static UserDto toUserDto(User user) {
        return toUserDto(user, false);
    }

    public static UserDto toUserDto(User user, boolean blocked) {
        return new UserDto(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                Role.valueOf(user.getRole().name()),
                blocked
        );
    }

    public static List<BidDto> toBidDtos(List<BidTransaction> bids, UnaryOperator<String> nameOf) {
        return bids.stream()
                .map(bid -> toBidDto(bid, nameOf))
                .toList();
    }
}