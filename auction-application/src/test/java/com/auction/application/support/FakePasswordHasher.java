package com.auction.application.support;

import com.auction.application.port.PasswordHasher;

/** Băm giả: đủ để test logic, không dùng thật. */
public final class FakePasswordHasher implements PasswordHasher {

    @Override
    public String hash(String rawPassword) {
        return "hashed:" + rawPassword;
    }

    @Override
    public boolean matches(String rawPassword, String passwordHash) {
        return hash(rawPassword).equals(passwordHash);
    }
}
