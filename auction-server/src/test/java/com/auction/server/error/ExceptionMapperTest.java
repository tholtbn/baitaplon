package com.auction.server.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import com.auction.application.exception.AuthenticationException;
import com.auction.application.exception.ConflictException;
import com.auction.application.exception.DuplicateUserException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.contract.protocol.ProtocolException;
import com.auction.contract.protocol.Response;
import com.auction.contract.vocab.ErrorCode;
import com.auction.domain.exception.AuctionClosedException;
import com.auction.domain.exception.IllegalStateTransitionException;
import com.auction.domain.exception.InvalidBidException;
import com.auction.domain.exception.ValidationException;
import org.junit.jupiter.api.Test;

class ExceptionMapperTest {

    @Test
    void everyKnownExceptionHasItsProtocolCode() {
        assertEquals(ErrorCode.VALIDATION, ExceptionMapper.codeOf(new ValidationException("x")));
        assertEquals(ErrorCode.INVALID_BID, ExceptionMapper.codeOf(new InvalidBidException("x")));
        assertEquals(
            ErrorCode.AUCTION_CLOSED,
            ExceptionMapper.codeOf(new AuctionClosedException("x"))
        );
        assertEquals(
            ErrorCode.INVALID_STATE,
            ExceptionMapper.codeOf(new IllegalStateTransitionException("x"))
        );
        assertEquals(
            ErrorCode.UNAUTHENTICATED,
            ExceptionMapper.codeOf(new AuthenticationException("x"))
        );
        assertEquals(ErrorCode.FORBIDDEN, ExceptionMapper.codeOf(new ForbiddenException("x")));
        assertEquals(ErrorCode.NOT_FOUND, ExceptionMapper.codeOf(new NotFoundException("x")));
        assertEquals(ErrorCode.CONFLICT, ExceptionMapper.codeOf(new ConflictException("x")));
        assertEquals(ErrorCode.CONFLICT, ExceptionMapper.codeOf(new DuplicateUserException("bob")));
        assertEquals(
            ErrorCode.BAD_REQUEST,
            ExceptionMapper.codeOf(new IllegalArgumentException("x"))
        );
    }

    @Test
    void protocolExceptionKeepsItsOwnCode() {
        Response r = ExceptionMapper.toResponse(
            "r1",
            new ProtocolException("r1", ErrorCode.BAD_REQUEST, "auctionId is required")
        );
        assertEquals(ErrorCode.BAD_REQUEST, r.error());
        assertEquals("auctionId is required", r.message());
    }

    @Test
    void unexpectedErrorsDoNotLeakDetails() {
        Response r = ExceptionMapper.toResponse(
            "r1",
            new IllegalStateException("SQL syntax error near users")
        );
        assertFalse(r.success());
        assertEquals(ErrorCode.INTERNAL, r.error());
        assertEquals(ExceptionMapper.INTERNAL_MESSAGE, r.message());
    }
}
