package com.auction.application.exception;

/** Chưa đăng nhập, token sai/hết hạn, sai tài khoản/mật khẩu, tài khoản bị chặn. Ánh xạ: UNAUTHENTICATED. */
public class AuthenticationException extends RuntimeException {
    public AuthenticationException(String message) {
        super(message);
    }
}
