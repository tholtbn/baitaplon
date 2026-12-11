package com.auction.application.support;

import com.auction.application.port.AuctionRepository;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.domain.model.auction.Auction;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Repository phiên đấu giá trong bộ nhớ, chỉ dùng cho test. */
public final class InMemoryAuctionRepository implements AuctionRepository {

    private final ConcurrentHashMap<String, Auction> data = new ConcurrentHashMap<>();

    @Override
    public Optional<Auction> findById(String auctionId) {
        return Optional.ofNullable(data.get(auctionId));
    }

    @Override
    public List<Auction> findAll() {
        return List.copyOf(data.values());
    }

    @Override
    public List<Auction> findByStatus(AuctionStatus status) {
        return data.values().stream().filter(a -> a.getStatus() == status).toList();
    }

    @Override
    public List<Auction> findBySellerId(String sellerId) {
        return data.values().stream().filter(a -> a.getSellerId().equals(sellerId)).toList();
    }

    @Override
    public void save(Auction auction) {
        data.put(auction.getId(), auction);
    }

    @Override
    public void deleteById(String auctionId) {
        data.remove(auctionId);
    }
}
