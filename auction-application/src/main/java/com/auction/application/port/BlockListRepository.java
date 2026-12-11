package com.auction.application.port;

public interface BlockListRepository {
    void block(String userId);
    void unblock(String userId);
    boolean isBlocked(String userId);
}
