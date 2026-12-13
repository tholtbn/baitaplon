package com.auction.client.model;

import com.auction.contract.dto.UserDto;
import java.time.Duration;
import java.time.Instant;

public final class SessionContext {
    private static volatile String token;
    private static volatile UserDto currentUser;
    private static volatile Duration serverClockOffset = Duration.ZERO;

    private SessionContext() {}

    public static void setSession(String newToken, UserDto user) {
        token = newToken;
        currentUser = user;
    }

    public static void clear() {
        token = null;
        currentUser = null;
    }

    public static String token() {
        return token;
    }

    public static UserDto currentUser() {
        return currentUser;
    }

    public static boolean isLoggedIn() {
        return token != null && currentUser != null;
    }

    public static void updateServerTime(Instant serverTime) {
        if (serverTime != null) {
            serverClockOffset = Duration.between(Instant.now(), serverTime);
        }
    }

    public static Instant estimatedServerNow() {
        return Instant.now().plus(serverClockOffset);
    }
}