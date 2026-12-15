package com.auction.domain.model.auction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.item.Art;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Dữ liệu vượt giới hạn cột database phải bị từ chối ở domain, không được làm tròn hay vỡ DB. */
class MoneyAndLengthRulesTest {

    private static final Instant T = Instant.parse("2026-12-01T10:00:00Z");

    private Auction auction;

    @BeforeEach
    void runningAuctionAtOneHundred() {
        auction = new Auction("a1", "i1", "s1", money("100"), T, T.plusSeconds(600));
        auction.start(T);
        auction.placeBid("alice", money("100"), T);
    }

    @Test
    void bidThatWouldBeRoundedDownToTheCurrentPriceIsRejected() {
        assertThatThrownBy(() -> auction.placeBid("bob", money("100.001"), T))
                .isInstanceOf(ValidationException.class);
        assertThat(auction.getLeaderId()).contains("alice");
        assertThat(auction.getBids()).hasSize(1);
    }

    @Test
    void twoDecimalPlacesAndTrailingZerosAreAccepted() {
        auction.placeBid("bob", money("100.01"), T);
        auction.placeBid("alice", money("100.0200"), T);
        assertThat(auction.getLeaderId()).contains("alice");
    }

    @Test
    void amountsTooLargeForTheDatabaseAreRejected() {
        assertThatThrownBy(() -> auction.placeBid("bob", money("1e17"), T))
                .isInstanceOf(ValidationException.class);
        auction.placeBid("bob", money("99999999999999999.99"), T);
        assertThat(auction.getLeaderId()).contains("bob");
    }

    @Test
    void autoBidFollowsTheSameMoneyFormat() {
        assertThatThrownBy(() -> new AutoBid("bob", money("200"), money("0.001"), T))
                .isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> new AutoBid("bob", money("200.001"), money("1"), T))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void itemTextLengthIsLimited() {
        assertThatThrownBy(() -> art("n".repeat(256), "d", "a")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> art("n", "d".repeat(2001), "a")).isInstanceOf(ValidationException.class);
        assertThatThrownBy(() -> art("n", "d", "a".repeat(256))).isInstanceOf(ValidationException.class);
        assertThat(art("n".repeat(255), "d".repeat(2000), "a".repeat(255)).getName()).hasSize(255);
    }

    @Test
    void rejectedUpdateLeavesTheItemUnchanged() {
        Art item = art("old", "old", "a");
        assertThatThrownBy(() -> item.updateBasicInfo("new", "d".repeat(2001), money("5")))
                .isInstanceOf(ValidationException.class);
        assertThat(item.getName()).isEqualTo("old");
    }

    private static Art art(String name, String description, String artist) {
        return new Art("i1", "s1", name, description, money("100"), artist, 2000);
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }
}
