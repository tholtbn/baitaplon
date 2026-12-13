package com.auction.domain.model.auction;

import com.auction.domain.model.Guard;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/**
 * Giải quyết các lệnh đấu giá tự động của một phiên.
 *
 * <p>Luật: người đăng ký auto-bid sớm hơn được ưu tiên đặt giá trước; mỗi lần đặt đúng một bước
 * giá của mình và không bao giờ vượt {@code maxBid}; người đang dẫn đầu không tự vượt chính mình.
 *
 * <p>Cuộc "đấu qua lại" giữa hai auto-bid có thể rất dài khi khoảng giá lớn mà bước giá nhỏ. Vì vậy:
 * <ul>
 *   <li>tối đa {@link #MAX_VISIBLE_STEPS} bid đầu được ghi lại từng bước như bình thường;
 *   <li>nếu cuộc đấu vẫn chưa kết thúc, phần còn lại được tính thẳng bằng số học (không lặp từng
 *       bước) và ghi thành <b>một</b> bid cuối của người thắng. Kết quả cuối (người dẫn đầu, giá
 *       cuối) giống hệt việc đặt giá từng bước đến hết.
 * </ul>
 */
public final class AutoBidResolver {

    /** Số bid tối đa ghi lại từng bước trong một lần resolve. */
    static final int MAX_VISIBLE_STEPS = 50;

    /** Thứ tự ưu tiên: đăng ký sớm hơn, rồi maxBid cao hơn, rồi bidderId (để kết quả xác định). */
    private static final Comparator<AutoBid> PRIORITY = Comparator
            .comparing(AutoBid::registeredAt)
            .thenComparing(AutoBid::maxBid, Comparator.reverseOrder())
            .thenComparing(AutoBid::bidderId);

    private AutoBidResolver() {}

    public static List<BidTransaction> resolve(
            Auction auction, Collection<AutoBid> autoBids, Instant now) {
        return resolve(auction, autoBids, now, MAX_VISIBLE_STEPS);
    }

    /** Dành cho test: cho phép chỉnh số bước ghi lại từng bước. */
    static List<BidTransaction> resolve(
            Auction auction, Collection<AutoBid> autoBids, Instant now, int maxVisibleSteps) {
        Guard.requireNonNull(auction, "auction");
        Guard.requireNonNull(autoBids, "autoBids");
        Guard.requireNonNull(now, "now");
        Guard.requireAtLeast(maxVisibleSteps, 1, "maxVisibleSteps");

        List<AutoBid> eligible = new ArrayList<>();
        for (AutoBid autoBid : autoBids) {
            if (!autoBid.bidderId().equals(auction.getSellerId())) {
                eligible.add(autoBid);
            }
        }
        PriorityQueue<AutoBid> queue = new PriorityQueue<>(PRIORITY);
        queue.addAll(eligible);

        List<BidTransaction> placed = new ArrayList<>();
        boolean finished = false;
        for (int step = 0; step < maxVisibleSteps; step++) {
            AutoBid next = pollNextBidder(auction, queue);
            if (next == null) {
                finished = true;
                break;
            }
            placed.add(auction.placeBid(next.bidderId(), nextAmount(auction, next), now));
            queue.add(next); // vẫn tham gia các vòng sau nếu bị vượt giá
        }

        if (!finished && pollNextBidder(auction, queue) != null) {
            settleRemainder(auction, eligible, now, placed);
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

    /** Tính kết quả cuối của phần cuộc đấu còn lại rồi ghi thành một bid. */
    private static void settleRemainder(
            Auction auction, List<AutoBid> eligible, Instant now, List<BidTransaction> placed) {
        String leader = auction.getLeaderId().orElse(null);
        BigDecimal price = auction.getCurrentPrice();
        Outcome end = fastForward(leader, price, eligible);

        boolean changed = !end.leaderId().equals(leader) || end.price().compareTo(price) > 0;
        if (changed) {
            placed.add(auction.placeBid(end.leaderId(), end.price(), now));
        }
    }

    /** Người dẫn đầu và giá cuối khi cuộc đấu kết thúc. */
    private record Outcome(String leaderId, BigDecimal price) {}

    /**
     * Mô phỏng cùng luật với vòng lặp từng bước nhưng nhảy qua các vòng đấu qua lại.
     *
     * <p>Mấu chốt: trong số những người còn đủ tiền đặt giá, sau tối đa một bước cuộc đấu chỉ còn
     * diễn ra giữa hai người ưu tiên cao nhất (a1, a2): a1 dẫn thì a2 đặt, a2 dẫn thì a1 đặt. Khi
     * người dẫn đầu thuộc cặp này, số vòng trọn vẹn (cả hai cùng đặt được) tính được bằng phép chia
     * nguyên nên có thể cộng thẳng vào giá. Sau khi nhảy, chỉ còn tối đa vài bước để có người hết
     * tiền; vòng lặp ngoài xử lý tiếp bằng các bước thường.
     */
    private static Outcome fastForward(String leader, BigDecimal price, List<AutoBid> eligible) {
        while (true) {
            final BigDecimal currentPrice = price;
            final String currentLeader = leader;
            List<AutoBid> affordable = eligible.stream()
                    .filter(b -> b.canAfford(currentPrice.add(b.increment())))
                    .sorted(PRIORITY)
                    .toList();

            AutoBid first = affordable.stream()
                    .filter(b -> !b.bidderId().equals(currentLeader))
                    .findFirst()
                    .orElse(null);
            if (first == null) {
                return new Outcome(leader, price);
            }

            BigDecimal jump = fullRoundsJump(affordable, leader, price);
            if (jump.signum() > 0) {
                price = price.add(jump);
                continue;
            }
            price = price.add(first.increment());
            leader = first.bidderId();
        }
    }

    /**
     * Nếu người dẫn đầu thuộc cặp ưu tiên cao nhất thì trả về tổng mức giá tăng của các vòng trọn
     * vẹn (đối thủ đặt rồi người dẫn đầu đặt lại), ngược lại trả về 0.
     */
    private static BigDecimal fullRoundsJump(
            List<AutoBid> affordable, String leader, BigDecimal price) {
        if (affordable.size() < 2) {
            return BigDecimal.ZERO;
        }
        AutoBid a1 = affordable.get(0);
        AutoBid a2 = affordable.get(1);
        AutoBid holder;
        AutoBid challenger;
        if (a1.bidderId().equals(leader)) {
            holder = a1;
            challenger = a2;
        } else if (a2.bidderId().equals(leader)) {
            holder = a2;
            challenger = a1;
        } else {
            return BigDecimal.ZERO;
        }

        BigDecimal round = holder.increment().add(challenger.increment());
        // Số lần đối thủ còn đặt được: price + (k-1)*round + inc <= max.
        BigDecimal challengerRoom = challenger.maxBid().subtract(price).subtract(challenger.increment());
        // Số lần người dẫn đầu còn đáp lại được: price + k*round <= max.
        BigDecimal holderRoom = holder.maxBid().subtract(price);
        if (challengerRoom.signum() < 0 || holderRoom.signum() < 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal challengerBids = floorDiv(challengerRoom, round).add(BigDecimal.ONE);
        BigDecimal holderReplies = floorDiv(holderRoom, round);
        BigDecimal rounds = challengerBids.min(holderReplies);
        return rounds.multiply(round);
    }

    private static BigDecimal floorDiv(BigDecimal numerator, BigDecimal denominator) {
        return new BigDecimal(numerator.divideToIntegralValue(denominator).toBigInteger());
    }
}
