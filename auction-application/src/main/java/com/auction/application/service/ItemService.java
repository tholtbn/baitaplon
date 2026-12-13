package com.auction.application.service;

import com.auction.application.concurrency.AuctionLockRegistry;
import com.auction.application.exception.ConflictException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.application.port.AuctionRepository;
import com.auction.application.port.ItemRepository;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.user.User;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.locks.ReentrantLock;

public class ItemService {

    private final ItemRepository itemRepository;
    private final AuctionRepository auctionRepository;
    private final AuctionLockRegistry lockRegistry;

    /** lockRegistry phải là CÙNG instance với AuctionService để khóa theo item có tác dụng. */
    public ItemService(
            ItemRepository itemRepository,
            AuctionRepository auctionRepository,
            AuctionLockRegistry lockRegistry) {
        this.itemRepository = itemRepository;
        this.auctionRepository = auctionRepository;
        this.lockRegistry = lockRegistry;
    }

    /** Lưu sản phẩm mới của seller và trả lại chính sản phẩm đó (server map sang ItemDto). */
    public Item createItem(User seller, Item item) {
        Permissions.requireSeller(seller);
        if (item == null) {
            throw new ValidationException("item is required");
        }

        if (!seller.getId().equals(item.getSellerId())) {
            throw new ForbiddenException("Cannot create item for another seller");
        }
        itemRepository.save(item);
        return item;
    }

    /** Xem một sản phẩm (ai đã đăng nhập cũng xem được, vì sản phẩm hiện công khai trong phiên). */
    public Item getItem(String itemId) {
        return findItem(itemId);
    }

    /** Không được sửa khi sản phẩm đang trong phiên OPEN/RUNNING: thông tin phải nhất quán suốt phiên. */
    public Item updateItem(
            User seller,
            String itemId,
            String name,
            String description,
            BigDecimal startingPrice) {

        Permissions.requireSeller(seller);

        ReentrantLock lock = lockRegistry.itemLock(itemId);
        lock.lock();
        try {
            Item item = findItem(itemId);
            checkOwnership(seller, item);

            if (isInActiveAuction(itemId)) {
                throw new ConflictException("Cannot edit an item in an active auction");
            }

            item.updateBasicInfo(name, description, startingPrice);
            itemRepository.save(item);
            return item;
        } finally {
            lock.unlock();
        }
    }

    /** Không được xóa khi sản phẩm đã gắn với bất kỳ phiên nào, để không có phiên trỏ tới sản phẩm không còn. */
    public void deleteItem(User seller, String itemId) {
        Permissions.requireSeller(seller);

        ReentrantLock lock = lockRegistry.itemLock(itemId);
        lock.lock();
        try {
            Item item = findItem(itemId);
            checkOwnership(seller, item);

            if (hasAnyAuction(itemId)) {
                throw new ConflictException("Cannot delete an item that has been used in an auction");
            }
            itemRepository.deleteById(itemId);
        } finally {
            lock.unlock();
        }
    }

    public List<Item> listMyItems(User seller) {
        Permissions.requireSeller(seller);
        return itemRepository.findBySellerId(seller.getId());
    }

    private boolean isInActiveAuction(String itemId) {
        return auctionRepository.findAll().stream()
                .filter(auction -> auction.getItemId().equals(itemId))
                .anyMatch(auction -> auction.getStatus() == AuctionStatus.OPEN
                        || auction.getStatus() == AuctionStatus.RUNNING);
    }

    private boolean hasAnyAuction(String itemId) {
        return auctionRepository.findAll().stream()
                .anyMatch(auction -> auction.getItemId().equals(itemId));
    }

    private Item findItem(String itemId) {
        return itemRepository.findById(itemId)
                .orElseThrow(() -> new NotFoundException("Item", itemId));
    }

    private void checkOwnership(User seller, Item item) {
        if (!seller.getId().equals(item.getSellerId())) {
            throw new ForbiddenException("You do not own this item");
        }
    }
}
