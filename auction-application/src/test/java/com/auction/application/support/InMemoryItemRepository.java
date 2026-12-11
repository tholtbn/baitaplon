package com.auction.application.support;

import com.auction.application.port.ItemRepository;
import com.auction.domain.model.item.Item;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Repository sản phẩm trong bộ nhớ, chỉ dùng cho test. */
public final class InMemoryItemRepository implements ItemRepository {

    private final ConcurrentHashMap<String, Item> data = new ConcurrentHashMap<>();

    @Override
    public Optional<Item> findById(String itemId) {
        return Optional.ofNullable(data.get(itemId));
    }

    @Override
    public List<Item> findBySellerId(String sellerId) {
        return data.values().stream().filter(i -> i.getSellerId().equals(sellerId)).toList();
    }

    @Override
    public void save(Item item) {
        data.put(item.getId(), item);
    }

    @Override
    public void deleteById(String itemId) {
        data.remove(itemId);
    }
}
