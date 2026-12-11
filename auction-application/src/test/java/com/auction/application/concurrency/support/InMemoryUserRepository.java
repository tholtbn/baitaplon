package com.auction.application.support;

import com.auction.application.port.UserRepository;
import com.auction.domain.model.user.User;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Repository người dùng trong bộ nhớ, chỉ dùng cho test. */
public final class InMemoryUserRepository implements UserRepository {

    private final ConcurrentHashMap<String, User> data = new ConcurrentHashMap<>();

    @Override
    public Optional<User> findById(String userId) {
        return Optional.ofNullable(data.get(userId));
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return data.values().stream().filter(u -> u.getUsername().equals(username)).findFirst();
    }

    @Override
    public List<User> findAll() {
        return List.copyOf(data.values());
    }

    @Override
    public void save(User user) {
        data.put(user.getId(), user);
    }
}
