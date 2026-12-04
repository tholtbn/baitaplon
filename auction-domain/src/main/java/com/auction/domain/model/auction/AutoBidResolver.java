package com.auction.domain.model.auction;

import com.auction.domain.model.Guard;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

public final class AutoBidResolver {

    private static final int MAX_STEPS = 1000;

    private static final Comparator<AutoBid> PRIORITY = Comparator
            .comparing(AutoBid::registeredAt)
            .thenComparing(AutoBid::maxBid, Comparator.reverseOrder())
            .thenComparing(AutoBid::bidderId);

    private AutoBidResolver() {}

    public static List<BidTransaction> resolve(
            Auction auction, Collection<AutoBid> autoBids, Instant now) {
        Guard.requireNonNull(auction, "auction");
        Guard.requireNonNull(autoBids, "autoBids");
        Guard.requireNonNull(now, "now");

        PriorityQueue<AutoBid> queue = new PriorityQueue<>(PRIORITY);
        for (AutoBid autoBid : autoBids) {
            if (!autoBid.bidderId().equals(auction.getSellerId())) {
                queue.add(autoBid);
            }
        }

        List<BidTransaction> placed = new ArrayList<>();
        for (int step = 0; step < MAX_STEPS; step++) {
            AutoBid next = pollNextBidder(auction, queue);
            if (next == null) {
                break;
            }
            placed.add(auction.placeBid(next.bidderId(), nextAmount(auction, next), now));
            queue.add(next); // vẫn tham gia các vòng sau nếu bị vượt giá
        }
        return placed;
    }

    /** Lấy người bid kế tiếp theo độ ưu tiên, hoặc null nếu không còn ai. */
    private static AutoBid pollNextBidder(Auction auction, PriorityQueue<AutoBid> queue) {
        String leader = auction.getLeaderId().orElse(null);
        List<AutoBid> skippedLeader = new ArrayList<>();
        AutoBid chosen = null;

        while (!queue.isEmpty()) {
            AutoBid candidate = queue.poll();
            if (candidate.bidderId().equals(leader)) {
                skippedLeader.add(candidate);
            } else if (candidate.canAfford(nextAmount(auction, candidate))) {
                chosen = candidate;
                break;
            }
            // Không đủ tiền: loại vĩnh viễn vì giá chỉ tăng.
        }

        queue.addAll(skippedLeader);
        return chosen;
    }

    private static BigDecimal nextAmount(Auction auction, AutoBid bid) {
        return auction.getBids().isEmpty()
                ? auction.getCurrentPrice()
                : auction.getCurrentPrice().add(bid.increment());
    }
}