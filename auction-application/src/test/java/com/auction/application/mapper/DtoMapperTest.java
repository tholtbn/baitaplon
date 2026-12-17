package com.auction.application.mapper;

import static com.auction.application.support.TestData.money;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.auction.application.support.TestData;
import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.ItemDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.contract.vocab.ItemType;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.item.Vehicle;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class DtoMapperTest {

    @Test
    void itemDtoCarriesTypeSpecificAttributes() {
        Vehicle car = TestData.car("i1", "s1", "5000");

        ItemDto dto = DtoMapper.toItemDto(car);

        assertEquals(ItemType.VEHICLE, dto.type());
        assertEquals(Map.of("make", "Toyota", "model", "Vios", "manufactureYear", "2020"), dto.attributes());
        assertEquals("s1", dto.sellerId());
    }

    @Test
    void auctionDtoReflectsCurrentState() {
        Instant start = Instant.parse("2026-12-01T10:00:00Z");
        Auction auction = new Auction("a1", "i1", "s1", money("100"), start, start.plusSeconds(600));
        auction.start(start);
        auction.placeBid("alice", money("120"), start.plusSeconds(5));

        AuctionDto dto = DtoMapper.toAuctionDto(auction, TestData.phone("i1", "s1", "100"),
                id -> "name-" + id);

        assertEquals(AuctionStatus.RUNNING, dto.status());
        assertEquals("alice", dto.leaderId());
        assertEquals(1, dto.bidCount());
        assertEquals(0, money("120").compareTo(dto.currentPrice()));
        assertEquals("i1", dto.item().id());
        assertEquals("name-s1", dto.sellerName());
        assertEquals("name-alice", dto.leaderName());
    }

    @Test
    void userDtoNeverContainsPasswordHash() {
        UserDto dto = DtoMapper.toUserDto(TestData.seller("s1"));
        assertEquals(new UserDto("s1", "user-s1", "s1@test.com", Role.SELLER, false), dto);
    }
}
