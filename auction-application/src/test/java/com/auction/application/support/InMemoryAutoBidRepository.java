package com.auction.application.support;

import com.auction.application.port.AutoBidRepository;
import com.auction.domain.model.auction.AutoBid;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Repository auto-bid trong bộ nhớ: mỗi bidder tối đa một auto-bid mỗi phiên. */
public final class InMemoryAutoBidRepository implements AutoBidRepository {

    private final ConcurrentHashMap<String, Map<String, AutoBid>> data = new ConcurrentHashMap<>();

    @Override
    public List<AutoBid> findByAuctionId(String auctionId) {
        Map<String, AutoBid> bids = data.get(auctionId);
        return bids == null ? List.of() : List.copyOf(bids.values());
    }

    @Override
    public void save(String auctionId, AutoBid autoBid) {
        data.computeIfAbsent(auctionId, k -> new ConcurrentHashMap<>()).put(autoBid.bidderId(), autoBid);
    }

    @Override
    public void delete(String auctionId, String bidderId) {
        Map<String, AutoBid> bids = data.get(auctionId);
        if (bids != null) {
            bids.remove(bidderId);
        }
    }

    @Override
    public void deleteByBidderId(String bidderId) {
        data.values().forEach(bids -> bids.remove(bidderId));
    }
}
