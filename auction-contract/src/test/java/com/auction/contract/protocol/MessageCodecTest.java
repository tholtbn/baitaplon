package com.auction.contract.protocol;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.auction.contract.dto.BidDto;
import com.auction.contract.event.BidPlacedPayload;
import com.auction.contract.request.PlaceBidRequest;
import com.auction.contract.vocab.ErrorCode;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class MessageCodecTest {

    @Test
    void requestRoundTripKeepsMoneyExactAndFitsOneLine() {
        Request original = Request.of(MessageType.PLACE_BID, "tok",
                new PlaceBidRequest("a1", new BigDecimal("1234.50")));

        String line = MessageCodec.encode(original);
        Request parsed = MessageCodec.decodeRequest(line);

        assertThat(line).doesNotContain("\n");
        assertThat(parsed.requestId()).isEqualTo(original.requestId());
        assertThat(parsed.type()).isEqualTo(MessageType.PLACE_BID);
        assertThat(parsed.token()).isEqualTo("tok");
        assertThat(parsed.payloadAs(PlaceBidRequest.class).amount()).isEqualByComparingTo("1234.50");
    }

    @Test
    void unknownTypeStillReportsRequestIdSoServerCanAnswer() {
        assertThatThrownBy(() -> MessageCodec.decodeRequest("{\"requestId\":\"r9\",\"type\":\"NOPE\"}"))
                .isInstanceOfSatisfying(ProtocolException.class, e -> {
                    assertThat(e.requestId()).isEqualTo("r9");
                    assertThat(e.code()).isEqualTo(ErrorCode.BAD_REQUEST);
                    assertThat(e.toResponse().success()).isFalse();
                });
    }

    @Test
    void malformedOrIncompleteRequestsAreRejected() {
        assertThatThrownBy(() -> MessageCodec.decodeRequest("not json"))
                .isInstanceOf(ProtocolException.class);
        assertThatThrownBy(() -> MessageCodec.decodeRequest("[1,2]"))
                .isInstanceOf(ProtocolException.class);
        assertThatThrownBy(() -> MessageCodec.decodeRequest("{\"type\":\"PING\"}"))
                .isInstanceOf(ProtocolException.class)
                .hasMessageContaining("requestId");
        assertThatThrownBy(() -> MessageCodec.decodeRequest("x".repeat(Protocol.MAX_LINE_CHARS + 1)))
                .isInstanceOf(ProtocolException.class);
    }

    @Test
    void requestWithoutPayloadOrTokenIsValid() {
        Request ping = MessageCodec.decodeRequest("{\"requestId\":\"p\",\"type\":\"PING\",\"payload\":null}");

        assertThat(ping.payload()).isNull();
        assertThat(ping.token()).isNull();
    }

    @Test
    void clientTellsResponseFromEventByRequestIdOrEventType() {
        String ok = MessageCodec.encode(Response.ok("r1", null));
        String error = MessageCodec.encode(Response.error("r2", ErrorCode.INVALID_BID, "too low"));
        BidDto bid = new BidDto("b1", "a1", "u2", new BigDecimal("150.00"),
                Instant.parse("2026-01-01T19:59:50Z"), "lan");
        String event = MessageCodec.encode(ServerEvent.of(EventType.BID_PLACED,
                new BidPlacedPayload("a1", bid, bid.amount(), "u2",
                        Instant.parse("2026-01-01T20:01:00Z"), Instant.parse("2026-01-01T19:59:50Z"))));

        assertThat(MessageCodec.decodeServerMessage(ok)).isInstanceOf(Response.class);
        assertThat(((Response) MessageCodec.decodeServerMessage(error)).error())
                .isEqualTo(ErrorCode.INVALID_BID);
        ServerMessage parsedEvent = MessageCodec.decodeServerMessage(event);
        assertThat(parsedEvent).isInstanceOf(ServerEvent.class);
        assertThat(((ServerEvent) parsedEvent).payloadAs(BidPlacedPayload.class).endTime())
                .isEqualTo(Instant.parse("2026-01-01T20:01:00Z"));
    }

    @Test
    void newlinesInsideTextNeverBreakTheFraming() {
        String line = MessageCodec.encode(Response.error("r3", ErrorCode.VALIDATION, "a\nb"));

        assertThat(line).doesNotContain("\n");
        assertThat(((Response) MessageCodec.decodeServerMessage(line)).message()).isEqualTo("a\nb");
    }
}
