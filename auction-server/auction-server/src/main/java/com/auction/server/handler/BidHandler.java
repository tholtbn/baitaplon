package com.auction.server.handler;

import com.auction.application.mapper.DtoMapper;
import com.auction.application.service.AuthService;
import com.auction.application.service.AutoBidService;
import com.auction.application.service.BiddingService;
import com.auction.contract.dto.AutoBidDto;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.request.AuctionIdRequest;
import com.auction.contract.request.PlaceBidRequest;
import com.auction.contract.request.SetAutoBidRequest;
import com.auction.domain.model.auction.AutoBid;
import com.auction.domain.model.user.User;
import com.auction.server.dispatch.CommandDispatcher;
import com.auction.server.network.ClientSession;

/**
 * PLACE_BID, SET_AUTO_BID, REMOVE_AUTO_BID. Tính đúng khi nhiều người đặt giá cùng lúc do tầng
 * application đảm bảo (khóa theo từng phiên); handler chỉ chuyển request vào service.
 */
public class BidHandler extends HandlerSupport {

    private final BiddingService biddingService;
    private final AutoBidService autoBidService;

    public BidHandler(
        AuthService authService,
        BiddingService biddingService,
        AutoBidService autoBidService
    ) {
        super(authService);
        this.biddingService = biddingService;
        this.autoBidService = autoBidService;
    }

    public void registerTo(CommandDispatcher dispatcher) {
        dispatcher.register(MessageType.PLACE_BID, this::placeBid);
        dispatcher.register(MessageType.SET_AUTO_BID, this::setAutoBid);
        dispatcher.register(MessageType.REMOVE_AUTO_BID, this::removeAutoBid);
    }

    Object placeBid(Request request, ClientSession session) {
        User user = currentUser(request, session);
        PlaceBidRequest r = payload(request, PlaceBidRequest.class);
        return DtoMapper.toBidDto(
            biddingService.placeBid(
                required(request, r.auctionId(), "auctionId"),
                user,
                required(request, r.amount(), "amount")
            ),
            bidderId -> user.getUsername()
        );
    }

    Object setAutoBid(Request request, ClientSession session) {
        User user = currentUser(request, session);
        SetAutoBidRequest r = payload(request, SetAutoBidRequest.class);
        String auctionId = required(request, r.auctionId(), "auctionId");
        AutoBid autoBid = autoBidService.setAutoBid(
            user,
            auctionId,
            required(request, r.maxBid(), "maxBid"),
            required(request, r.increment(), "increment")
        );
        return new AutoBidDto(
            auctionId,
            autoBid.bidderId(),
            autoBid.maxBid(),
            autoBid.increment(),
            autoBid.registeredAt()
        );
    }

    Object removeAutoBid(Request request, ClientSession session) {
        User user = currentUser(request, session);
        AuctionIdRequest r = payload(request, AuctionIdRequest.class);
        autoBidService.removeAutoBid(user, required(request, r.auctionId(), "auctionId"));
        return null;
    }
}
