package com.auction.application.exception;

/** Thao tác xung đột với trạng thái hiện tại (ví dụ xóa item đang trong phiên). Ánh xạ: CONFLICT. */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
