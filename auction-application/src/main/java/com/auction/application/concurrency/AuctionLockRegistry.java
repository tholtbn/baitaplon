package com.auction.application.concurrency;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/** Cấp một khóa riêng cho mỗi phiên đấu giá; các phiên khác nhau không chặn nhau. */
public final class AuctionLockRegistry {
    private final ConcurrentHashMap<String, ReentrantLock> locks = new ConcurrentHashMap<>();

    public ReentrantLock lockFor(String auctionId) {
        if (auctionId == null || auctionId.isBlank()) throw new IllegalArgumentException("auctionId is required");
        return locks.computeIfAbsent(auctionId, ignored -> new ReentrantLock());
    }

    /**
     * Khóa theo sản phẩm: tuần tự hóa "tạo phiên", "sửa item", "xóa item" trên cùng một item để
     * không có chuyện vừa kiểm tra xong item rảnh thì phiên khác chen vào.
     */
    public ReentrantLock itemLock(String itemId) {
        if (itemId == null || itemId.isBlank()) throw new IllegalArgumentException("itemId is required");
        return locks.computeIfAbsent("item:" + itemId, ignored -> new ReentrantLock());
    }

    public ReentrantLock getLock(String auctionId) {
        return lockFor(auctionId);
    }

    public int lockCount() { return locks.size(); }
}
