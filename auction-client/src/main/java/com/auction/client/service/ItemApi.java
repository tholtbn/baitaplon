package com.auction.client.service;

import com.auction.client.network.ServerConnection;
import com.auction.contract.dto.ItemDto;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.request.ItemIdRequest;
import com.auction.contract.request.ItemRequest;
import com.auction.contract.response.ItemListResponse;
import com.auction.contract.vocab.ItemType;
import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

public class ItemApi {
    private final ServerConnection conn = ServerConnection.getInstance();

    public CompletableFuture<ItemListResponse> listMyItems() {
        return conn.call(MessageType.LIST_MY_ITEMS, null, ItemListResponse.class);
    }

    public CompletableFuture<ItemDto> createItem(ItemType type, String name, String description,
                                                 BigDecimal startingPrice, Map<String, String> attributes) {
        return conn.call(MessageType.CREATE_ITEM,
                new ItemRequest(null, type, name, description, startingPrice, attributes),
                ItemDto.class);
    }

    public CompletableFuture<ItemDto> updateItem(String itemId, ItemType type, String name, String description,
                                                 BigDecimal startingPrice, Map<String, String> attributes) {
        return conn.call(MessageType.UPDATE_ITEM,
                new ItemRequest(itemId, type, name, description, startingPrice, attributes),
                ItemDto.class);
    }

    public CompletableFuture<Void> deleteItem(String itemId) {
        return conn.call(MessageType.DELETE_ITEM, new ItemIdRequest(itemId), Void.class);
    }
}