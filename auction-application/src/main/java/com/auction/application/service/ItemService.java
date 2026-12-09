package com.auction.application.service;

import com.auction.application.exception.ConflictException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.application.port.AuctionRepository;
import com.auction.application.port.ItemRepository;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.user.User;

import java.math.BigDecimal;
import java.util.List;

public class ItemService {

    private final ItemRepository itemRepository;
    private final AuctionRepository auctionRepository;

    public ItemService(ItemRepository itemRepository, AuctionRepository auctionRepository) {
        this.itemRepository = itemRepository;
        this.auctionRepository = auctionRepository;
    }

    public void createItem(User seller, Item item) {
        Permissions.requireSeller(seller);

        if (!seller.getId().equals(item.getSellerId())) {
            throw new ForbiddenException("Cannot create item for another seller");
        }
        itemRepository.save(item);
    }

    public void updateItem(
            User seller,
            String itemId,
            String name,
            String description,
            BigDecimal startingPrice) {

        Permissions.requireSeller(seller);

        Item item = findItem(itemId);
        checkOwnership(seller, item);

        item.updateBasicInfo(name, description, startingPrice);
        itemRepository.save(item);
    }

    public void deleteItem(User seller, String itemId) {
        Permissions.requireSeller(seller);

        Item item = findItem(itemId);
        checkOwnership(seller, item);

        if (isInActiveAuction(itemId)) {
            throw new ConflictException("Cannot delete an item in an active auction");
        }
        itemRepository.deleteById(itemId);
    }

    public List<Item> listMyItems(User seller) {
        Permissions.requireSeller(seller);
        return itemRepository.findBySellerId(seller.getId());
    }

    private boolean isInActiveAuction(String itemId) {
        return hasAuctionFor(itemId, AuctionStatus.OPEN) || hasAuctionFor(itemId, AuctionStatus.RUNNING);
    }

    private boolean hasAuctionFor(String itemId, AuctionStatus status) {
        return auctionRepository.findByStatus(status).stream()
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
