package com.auction.application.exception;

/** Đã đăng nhập nhưng sai vai trò hoặc không sở hữu tài nguyên. Ánh xạ: FORBIDDEN. */
public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
