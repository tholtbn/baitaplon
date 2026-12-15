package com.auction.infrastructure.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.application.port.AutoBidRepository;
import com.auction.application.port.BlockListRepository;
import com.auction.domain.model.auction.AutoBid;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class JdbcAutoBidAndBlockListRepositoryTest extends RepositoryTestSupport {

    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00Z");

    private final AutoBidRepository autoBids = config.autoBids();
    private final BlockListRepository blockList = config.blockList();

    @Test
    void autoBidsAreReturnedInRegistrationOrderAndOnePerBidder() {
        autoBids.save(
            "a1",
            new AutoBid("late", new BigDecimal("300"), new BigDecimal("10"), T0.plusSeconds(5))
        );
        autoBids.save("a1", new AutoBid("early", new BigDecimal("200"), new BigDecimal("10"), T0));
        autoBids.save(
            "a1",
            new AutoBid("early", new BigDecimal("250"), new BigDecimal("5"), T0)
        ); // cập nhật

        List<AutoBid> list = autoBids.findByAuctionId("a1");
        assertEquals(2, list.size());
        assertEquals("early", list.get(0).bidderId());
        assertEquals(0, new BigDecimal("250").compareTo(list.get(0).maxBid()));
        assertEquals(T0, list.get(0).registeredAt());

        autoBids.delete("a1", "early");
        assertEquals(
            List.of("late"),
            autoBids.findByAuctionId("a1").stream().map(AutoBid::bidderId).toList()
        );
        assertTrue(autoBids.findByAuctionId("other").isEmpty());
    }

    @Test
    void blockAndUnblockSurviveAcrossCalls() {
        blockList.block("u1");
        blockList.block("u1"); // khóa lần hai không lỗi
        assertTrue(blockList.isBlocked("u1"));

        blockList.unblock("u1");
        assertFalse(blockList.isBlocked("u1"));
    }
}
