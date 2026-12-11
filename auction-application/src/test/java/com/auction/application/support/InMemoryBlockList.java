package com.auction.application.support;

import com.auction.application.port.BlockListRepository;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Danh sách tài khoản bị khóa trong bộ nhớ, chỉ dùng cho test. */
public final class InMemoryBlockList implements BlockListRepository {

    private final Set<String> blocked = ConcurrentHashMap.newKeySet();

    @Override
    public void block(String userId) {
        blocked.add(userId);
    }

    @Override
    public void unblock(String userId) {
        blocked.remove(userId);
    }

    @Override
    public boolean isBlocked(String userId) {
        return blocked.contains(userId);
    }
}
