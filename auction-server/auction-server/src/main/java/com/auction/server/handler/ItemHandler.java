package com.auction.server.handler;

import com.auction.application.factory.ItemFactory;
import com.auction.application.mapper.DtoMapper;
import com.auction.application.port.IdGenerator;
import com.auction.application.service.AuthService;
import com.auction.application.service.ItemService;
import com.auction.application.service.Permissions;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.request.ItemIdRequest;
import com.auction.contract.request.ItemRequest;
import com.auction.contract.response.ItemListResponse;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.user.User;
import com.auction.server.dispatch.CommandDispatcher;
import com.auction.server.network.ClientSession;

/** LIST_MY_ITEMS, CREATE_ITEM, UPDATE_ITEM, DELETE_ITEM (chỉ Seller). */
public class ItemHandler extends HandlerSupport {

    private final ItemService itemService;
    private final ItemFactory itemFactory;
    private final IdGenerator ids;

    public ItemHandler(
        AuthService authService,
        ItemService itemService,
        ItemFactory itemFactory,
        IdGenerator ids
    ) {
        super(authService);
        this.itemService = itemService;
        this.itemFactory = itemFactory;
        this.ids = ids;
    }

    public void registerTo(CommandDispatcher dispatcher) {
        dispatcher.register(MessageType.LIST_MY_ITEMS, this::listMine);
        dispatcher.register(MessageType.CREATE_ITEM, this::create);
        dispatcher.register(MessageType.UPDATE_ITEM, this::update);
        dispatcher.register(MessageType.DELETE_ITEM, this::delete);
    }

    Object listMine(Request request, ClientSession session) {
        User user = currentUser(request, session);
        return new ItemListResponse(
            itemService.listMyItems(user).stream().map(DtoMapper::toItemDto).toList()
        );
    }

    Object create(Request request, ClientSession session) {
        User user = currentUser(request, session);
        Permissions.requireSeller(user); // kiểm tra quyền trước khi dựng sản phẩm
        ItemRequest r = payload(request, ItemRequest.class);
        Item item = itemFactory.create(
            required(request, r.type(), "type"),
            ids.newId(),
            user.getId(),
            r.name(),
            r.description(),
            r.startingPrice(),
            r.attributes()
        );
        return DtoMapper.toItemDto(itemService.createItem(user, item));
    }

    /** Sửa tên, mô tả, giá khởi điểm. Loại sản phẩm và thuộc tính riêng giữ nguyên. */
    Object update(Request request, ClientSession session) {
        User user = currentUser(request, session);
        ItemRequest r = payload(request, ItemRequest.class);
        Item updated = itemService.updateItem(
            user,
            required(request, r.itemId(), "itemId"),
            r.name(),
            r.description(),
            r.startingPrice()
        );
        return DtoMapper.toItemDto(updated);
    }

    Object delete(Request request, ClientSession session) {
        User user = currentUser(request, session);
        ItemIdRequest r = payload(request, ItemIdRequest.class);
        itemService.deleteItem(user, required(request, r.itemId(), "itemId"));
        return null;
    }
}
