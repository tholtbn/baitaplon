package com.auction.client.service;

import com.auction.client.network.ServerConnection;
import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.AutoBidDto;
import com.auction.contract.dto.BidDto;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.request.AuctionIdRequest;
import com.auction.contract.request.CreateAuctionRequest;
import com.auction.contract.request.ListAuctionsRequest;
import com.auction.contract.request.PlaceBidRequest;
import com.auction.contract.request.SetAutoBidRequest;
import com.auction.contract.request.SubscribeRequest;
import com.auction.contract.response.AuctionListResponse;
import com.auction.contract.response.BidHistoryResponse;
import com.auction.contract.vocab.AuctionStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.concurrent.CompletableFuture;

public class AuctionApi {
    private final ServerConnection conn = ServerConnection.getInstance();

    public CompletableFuture<AuctionListResponse> listAuctions(AuctionStatus status, Boolean mine) {
        return conn.call(MessageType.LIST_AUCTIONS,
                new ListAuctionsRequest(status, mine), AuctionListResponse.class);
    }

    public CompletableFuture<AuctionDto> getAuction(String auctionId) {
        return conn.call(MessageType.GET_AUCTION, new AuctionIdRequest(auctionId), AuctionDto.class);
    }

    public CompletableFuture<AuctionDto> subscribe(String auctionId) {
        return conn.call(MessageType.SUBSCRIBE, new SubscribeRequest(auctionId), AuctionDto.class);
    }

    public CompletableFuture<Void> unsubscribe(String auctionId) {
        return conn.call(MessageType.UNSUBSCRIBE, new SubscribeRequest(auctionId), Void.class);
    }

    public CompletableFuture<BidHistoryResponse> getBidHistory(String auctionId) {
        return conn.call(MessageType.GET_BID_HISTORY,
                new AuctionIdRequest(auctionId), BidHistoryResponse.class);
    }

    public CompletableFuture<BidDto> placeBid(String auctionId, BigDecimal amount) {
        return conn.call(MessageType.PLACE_BID,
                new PlaceBidRequest(auctionId, amount), BidDto.class);
    }

    public CompletableFuture<AutoBidDto> setAutoBid(String auctionId, BigDecimal maxBid, BigDecimal increment) {
        return conn.call(MessageType.SET_AUTO_BID,
                new SetAutoBidRequest(auctionId, maxBid, increment), AutoBidDto.class);
    }

    public CompletableFuture<Void> removeAutoBid(String auctionId) {
        return conn.call(MessageType.REMOVE_AUTO_BID, new AuctionIdRequest(auctionId), Void.class);
    }

    public CompletableFuture<AuctionDto> createAuction(String itemId, Instant start, Instant end,
                                                       Long snipingWindowSec, Long snipingExtSec) {
        return conn.call(MessageType.CREATE_AUCTION,
                new CreateAuctionRequest(itemId, start, end, snipingWindowSec, snipingExtSec),
                AuctionDto.class);
    }

    public CompletableFuture<AuctionDto> cancelAuction(String auctionId) {
        return conn.call(MessageType.CANCEL_AUCTION, new AuctionIdRequest(auctionId), AuctionDto.class);
    }

    public CompletableFuture<AuctionDto> payAuction(String auctionId) {
        return conn.call(MessageType.PAY_AUCTION, new AuctionIdRequest(auctionId), AuctionDto.class);
    }
}