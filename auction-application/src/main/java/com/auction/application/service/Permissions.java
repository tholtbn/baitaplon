package com.auction.application.service;

import com.auction.application.exception.AuthenticationException;
import com.auction.application.exception.ForbiddenException;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.user.User;

/** Gom kiểm tra vai trò vào một chỗ, so sánh enum bằng ==. */
public final class Permissions {

    private Permissions() {}

    public static void requireBidder(User user) {
        require(user, Role.BIDDER, "Bidder permission required");
    }

    public static void requireSeller(User user) {
        require(user, Role.SELLER, "Seller permission required");
    }

    public static void requireAdmin(User user) {
        require(user, Role.ADMIN, "Admin permission required");
    }

    public static boolean isAdmin(User user) {
        return user != null && user.getRole() == Role.ADMIN;
    }

    private static void require(User user, Role role, String message) {
        if (user == null) {
            throw new AuthenticationException("Authentication required");
        }
        if (user.getRole() != role) {
            throw new ForbiddenException(message);
        }
    }
}
