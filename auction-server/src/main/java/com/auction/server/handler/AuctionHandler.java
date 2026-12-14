package com.auction.server.handler;

import com.auction.application.mapper.DtoMapper;
import com.auction.application.service.AuctionService;
import com.auction.application.service.AuthService;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.request.AuctionIdRequest;
import com.auction.contract.request.CreateAuctionRequest;
import com.auction.contract.request.ListAuctionsRequest;
import com.auction.contract.response.AuctionListResponse;
import com.auction.contract.response.BidHistoryResponse;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.user.User;
import com.auction.domain.rule.AntiSnipingPolicy;
import com.auction.server.dispatch.CommandDispatcher;
import com.auction.server.network.ClientSession;
import java.time.Duration;
import java.util.List;

/** LIST_AUCTIONS, GET_AUCTION, GET_BID_HISTORY, CREATE_AUCTION, CANCEL_AUCTION, PAY_AUCTION. */
public class AuctionHandler extends HandlerSupport {

    private final AuctionService auctionService;
    private final AuctionViews views;

    public AuctionHandler(
        AuthService authService,
        AuctionService auctionService,
        AuctionViews views
    ) {
        super(authService);
        this.auctionService = auctionService;
        this.views = views;
    }

    public void registerTo(CommandDispatcher dispatcher) {
        dispatcher.register(MessageType.LIST_AUCTIONS, this::list);
        dispatcher.register(MessageType.GET_AUCTION, this::get);
        dispatcher.register(MessageType.GET_BID_HISTORY, this::bidHistory);
        dispatcher.register(MessageType.CREATE_AUCTION, this::create);
        dispatcher.register(MessageType.CANCEL_AUCTION, this::cancel);
        dispatcher.register(MessageType.PAY_AUCTION, this::pay);
    }

    Object list(Request request, ClientSession session) {
        User user = currentUser(request, session);
        ListAuctionsRequest filter =
            request.payload() == null
                ? new ListAuctionsRequest(null, null)
                : request.payloadAs(ListAuctionsRequest.class);
        List<Auction> auctions;
        if (Boolean.TRUE.equals(filter.mine())) {
            auctions = auctionService.listAuctionsBySeller(user.getId());
            if (filter.status() != null) {
                auctions = auctions
                    .stream()
                    .filter(a -> a.getStatus() == filter.status())
                    .toList();
            }
        } else if (filter.status() != null) {
            auctions = auctionService.listAuctionsByStatus(filter.status());
        } else {
            auctions = auctionService.listAuctions();
        }
        return new AuctionListResponse(views.toDtos(auctions));
    }

    Object get(Request request, ClientSession session) {
        currentUser(request, session);
        return views.toDto(auctionService.getAuction(auctionId(request)));
    }

    Object bidHistory(Request request, ClientSession session) {
        currentUser(request, session);
        String auctionId = auctionId(request);
        return new BidHistoryResponse(
            auctionId,
            DtoMapper.toBidDtos(auctionService.getBidHistory(auctionId))
        );
    }

    Object create(Request request, ClientSession session) {
        User user = currentUser(request, session);
        CreateAuctionRequest r = payload(request, CreateAuctionRequest.class);
        Auction auction = auctionService.createAuction(
            user,
            required(request, r.itemId(), "itemId"),
            required(request, r.startTime(), "startTime"),
            required(request, r.endTime(), "endTime"),
            antiSniping(r)
        );
        return views.toDto(auction);
    }

    Object cancel(Request request, ClientSession session) {
        User user = currentUser(request, session);
        return views.toDto(auctionService.cancelAuction(user, auctionId(request)));
    }

    Object pay(Request request, ClientSession session) {
        User user = currentUser(request, session);
        return views.toDto(auctionService.markPaid(user, auctionId(request)));
    }

    /** Hai trường cùng null = tắt anti-sniping (docs/protocol.md). */
    static AntiSnipingPolicy antiSniping(CreateAuctionRequest r) {
        if (r.snipingWindowSeconds() == null && r.snipingExtensionSeconds() == null) {
            return AntiSnipingPolicy.disabled();
        }
        long window = r.snipingWindowSeconds() == null ? 0 : r.snipingWindowSeconds();
        long extension = r.snipingExtensionSeconds() == null ? 0 : r.snipingExtensionSeconds();
        return new AntiSnipingPolicy(Duration.ofSeconds(window), Duration.ofSeconds(extension));
    }

    private static String auctionId(Request request) {
        return required(request, payload(request, AuctionIdRequest.class).auctionId(), "auctionId");
    }
}
