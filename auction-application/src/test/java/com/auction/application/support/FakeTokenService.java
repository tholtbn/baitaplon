package com.auction.application.support;

import com.auction.application.port.TokenService;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Token dạng "token-1", "token-2"... để test dễ đọc. */
public final class FakeTokenService implements TokenService {

    private final Map<String, String> tokens = new ConcurrentHashMap<>();
    private final AtomicInteger counter = new AtomicInteger();

    @Override
    public String issue(String userId) {
        String token = "token-" + counter.incrementAndGet();
        tokens.put(token, userId);
        return token;
    }

    @Override
    public Optional<String> userIdOf(String token) {
        return token == null ? Optional.empty() : Optional.ofNullable(tokens.get(token));
    }

    @Override
    public void revoke(String token) {
        if (token != null) {
            tokens.remove(token);
        }
    }
}
