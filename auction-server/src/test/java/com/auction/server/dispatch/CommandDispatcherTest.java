package com.auction.server.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.protocol.Response;
import com.auction.contract.response.PongResponse;
import com.auction.contract.vocab.ErrorCode;
import com.auction.domain.exception.InvalidBidException;
import com.auction.server.network.SessionRegistry;
import com.auction.server.support.RecordingSession;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CommandDispatcherTest {

    private final CommandDispatcher dispatcher = new CommandDispatcher();
    private final RecordingSession session = new RecordingSession(new SessionRegistry());

    @Test
    void successfulHandlerProducesOkResponseWithSameRequestId() {
        Instant now = Instant.parse("2026-12-01T10:00:00Z");
        dispatcher.register(MessageType.PING, (request, s) -> new PongResponse(now));
        Request request = Request.of(MessageType.PING, null, null);

        Response response = dispatcher.dispatch(request, session);

        assertTrue(response.success());
        assertEquals(request.requestId(), response.requestId());
        assertEquals(now, response.payloadAs(PongResponse.class).serverTime());
    }

    @Test
    void unknownTypeIsBadRequest() {
        Response response = dispatcher.dispatch(Request.of(MessageType.LOGIN, null, null), session);
        assertFalse(response.success());
        assertEquals(ErrorCode.BAD_REQUEST, response.error());
    }

    @Test
    void exceptionsBecomeErrorResponses() {
        dispatcher.register(MessageType.PLACE_BID, (request, s) -> {
            throw new InvalidBidException("Bid must be higher than current price");
        });
        Response response = dispatcher.dispatch(
            Request.of(MessageType.PLACE_BID, "t", null),
            session
        );
        assertEquals(ErrorCode.INVALID_BID, response.error());
        assertEquals("Bid must be higher than current price", response.message());
    }

    @Test
    void registeringTwiceIsAProgrammingError() {
        dispatcher.register(MessageType.PING, (request, s) -> null);
        assertThrows(IllegalStateException.class, () ->
            dispatcher.register(MessageType.PING, (request, s) -> null)
        );
    }
}
