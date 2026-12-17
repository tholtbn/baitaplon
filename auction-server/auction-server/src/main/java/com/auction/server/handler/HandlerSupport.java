package com.auction.server.handler;

import com.auction.application.service.AuthService;
import com.auction.contract.protocol.ProtocolException;
import com.auction.contract.protocol.Request;
import com.auction.contract.vocab.ErrorCode;
import com.auction.domain.model.user.User;
import com.auction.server.network.ClientSession;

/** Phần chung của các handler: xác thực token và đọc payload bắt buộc. */
abstract class HandlerSupport {

    protected final AuthService authService;

    protected HandlerSupport(AuthService authService) {
        this.authService = authService;
    }

    /**
     * Người gửi request, xác thực bằng token trong Request (mỗi request đều kiểm tra lại, nên tài
     * khoản vừa bị khóa mất quyền ngay ở request kế tiếp). Không bao giờ tin id người dùng trong
     * payload.
     */
    protected User currentUser(Request request, ClientSession session) {
        User user = authService.authenticate(request.token());
        session.setUserId(user.getId());
        return user;
    }

    protected static <T> T payload(Request request, Class<T> type) {
        if (request.payload() == null) {
            throw new ProtocolException(
                request.requestId(),
                ErrorCode.BAD_REQUEST,
                "payload is required"
            );
        }
        return request.payloadAs(type);
    }

    protected static String required(Request request, String value, String field) {
        if (value == null || value.isBlank()) {
            throw new ProtocolException(
                request.requestId(),
                ErrorCode.BAD_REQUEST,
                field + " is required"
            );
        }
        return value;
    }

    protected static <T> T required(Request request, T value, String field) {
        if (value == null) {
            throw new ProtocolException(
                request.requestId(),
                ErrorCode.BAD_REQUEST,
                field + " is required"
            );
        }
        return value;
    }
}
