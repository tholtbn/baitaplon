package com.auction.server.handler;

import com.auction.application.service.AuctionService;
import com.auction.application.service.AuthService;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.request.SubscribeRequest;
import com.auction.server.dispatch.CommandDispatcher;
import com.auction.server.network.ClientSession;
import com.auction.server.network.SessionRegistry;

/**
 * SUBSCRIBE / UNSUBSCRIBE: đăng ký nhận event realtime của một phiên. Đăng ký xong mới trả ảnh
 * chụp phiên, nên client không lỡ bid nào xảy ra giữa hai bước (docs/protocol.md mục 7).
 */
public class SubscriptionHandler extends HandlerSupport {

    private final AuctionService auctionService;
    private final AuctionViews views;
    private final SessionRegistry registry;

    public SubscriptionHandler(
        AuthService authService,
        AuctionService auctionService,
        AuctionViews views,
        SessionRegistry registry
    ) {
        super(authService);
        this.auctionService = auctionService;
        this.views = views;
        this.registry = registry;
    }

    public void registerTo(CommandDispatcher dispatcher) {
        dispatcher.register(MessageType.SUBSCRIBE, this::subscribe);
        dispatcher.register(MessageType.UNSUBSCRIBE, this::unsubscribe);
    }

    Object subscribe(Request request, ClientSession session) {
        currentUser(request, session);
        String auctionId = auctionId(request);
        auctionService.getAuction(auctionId); // NOT_FOUND nếu phiên không tồn tại
        registry.subscribe(auctionId, session);
        return views.toDto(auctionService.getAuction(auctionId));
    }

    Object unsubscribe(Request request, ClientSession session) {
        currentUser(request, session);
        registry.unsubscribe(auctionId(request), session);
        return null;
    }

    private static String auctionId(Request request) {
        return required(request, payload(request, SubscribeRequest.class).auctionId(), "auctionId");
    }
}
