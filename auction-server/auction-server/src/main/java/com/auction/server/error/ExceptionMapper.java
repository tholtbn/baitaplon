package com.auction.server.error;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Chuyển exception thành Response lỗi theo bảng ở docs/protocol.md mục 6. Lỗi không lường trước
 * (DB, bug) trả {@code INTERNAL} với câu chung; chi tiết chỉ ghi log ở server.
 */
public final class ExceptionMapper {

    private static final Logger log = LoggerFactory.getLogger(ExceptionMapper.class);
    static final String INTERNAL_MESSAGE = "Internal server error";

    private ExceptionMapper() {}

    public static Response toResponse(String requestId, Throwable e) {
        if (e instanceof ProtocolException pe) {
            return Response.error(requestId, pe.code(), pe.getMessage());
        }
        ErrorCode code = codeOf(e);
        if (code == ErrorCode.INTERNAL) {
            log.error("Unexpected error while handling request {}", requestId, e);
            return Response.error(requestId, code, INTERNAL_MESSAGE);
        }
        return Response.error(requestId, code, e.getMessage());
    }

    static ErrorCode codeOf(Throwable e) {
        if (e instanceof ValidationException) {
            return ErrorCode.VALIDATION;
        } else if (e instanceof InvalidBidException) {
            return ErrorCode.INVALID_BID;
        } else if (e instanceof AuctionClosedException) {
            return ErrorCode.AUCTION_CLOSED;
        } else if (e instanceof IllegalStateTransitionException) {
            return ErrorCode.INVALID_STATE;
        } else if (e instanceof AuthenticationException) {
            return ErrorCode.UNAUTHENTICATED;
        } else if (e instanceof ForbiddenException) {
            return ErrorCode.FORBIDDEN;
        } else if (e instanceof NotFoundException) {
            return ErrorCode.NOT_FOUND;
        } else if (e instanceof ConflictException || e instanceof DuplicateUserException) {
            return ErrorCode.CONFLICT;
        } else if (e instanceof IllegalArgumentException) {
            // payload thiếu hoặc sai kiểu (Jackson convertValue ném IllegalArgumentException)
            return ErrorCode.BAD_REQUEST;
        }
        return ErrorCode.INTERNAL;
    }
}
