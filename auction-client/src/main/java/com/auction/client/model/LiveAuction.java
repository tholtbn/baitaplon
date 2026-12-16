package com.auction.client.model;

import com.auction.contract.dto.AuctionDto;
import com.auction.contract.dto.BidDto;
import com.auction.contract.dto.UserDto;
import com.auction.contract.event.AuctionExtendedPayload;
import com.auction.contract.event.AuctionFinishedPayload;
import com.auction.contract.event.BidPlacedPayload;
import com.auction.contract.vocab.AuctionStatus;
import com.auction.contract.vocab.Role;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Trạng thái phiên đang xem ở client, ghép từ ảnh chụp (SUBSCRIBE), lịch sử bid và event realtime.
 * Tách khỏi JavaFX để kiểm thử được. Chỉ dùng trên luồng JavaFX nên không cần đồng bộ.
 *
 * <p>Ba nguồn trên có thể đến lệch thứ tự hoặc trùng nhau (docs/protocol.md mục 7), nên mọi giá trị
 * chỉ đi một chiều: giá và giờ kết thúc chỉ tăng, trạng thái chỉ tiến, bid trùng id bị bỏ qua.
 */
public final class LiveAuction {

    private AuctionDto snapshot;
    private AuctionStatus status = AuctionStatus.OPEN;
    private BigDecimal price;
    private String leaderId;
    private String leaderName;
    private Instant endTime;

    /** Luôn sắp theo giá tăng dần, cũng là thứ tự đặt giá (bid sau luôn cao hơn bid trước). */
    private final List<BidDto> bids = new ArrayList<>();
    private final Set<String> bidIds = new HashSet<>();

    public void applySnapshot(AuctionDto dto) {
        snapshot = dto;
        advanceStatus(dto.status());
        raisePrice(dto.currentPrice(), dto.leaderId(), dto.leaderName());
        extendEndTime(dto.endTime());
    }

    public void applyHistory(List<BidDto> history) {
        for (BidDto bid : history) {
            addBid(bid);
        }
    }

    public void applyBidPlaced(BidPlacedPayload event) {
        addBid(event.bid());
        extendEndTime(event.endTime());
    }

    public void applyStarted() {
        advanceStatus(AuctionStatus.RUNNING);
    }

    public void applyExtended(AuctionExtendedPayload event) {
        extendEndTime(event.newEndTime());
    }

    public void applyFinished(AuctionFinishedPayload event) {
        raisePrice(event.finalPrice(), event.winnerId(), event.winnerName());
        advanceStatus(AuctionStatus.FINISHED);
    }

    public void applyCanceled() {
        advanceStatus(AuctionStatus.CANCELED);
    }

    private void addBid(BidDto bid) {
        if (!bidIds.add(bid.id())) {
            return;
        }
        bids.add(bid);
        bids.sort(Comparator.comparing(BidDto::amount));
        raisePrice(bid.amount(), bid.bidderId(), bid.bidderName());
    }

    private void raisePrice(BigDecimal amount, String bidderId, String bidderName) {
        int comparison = price == null ? 1 : amount.compareTo(price);
        // Bid đầu tiên có thể đúng bằng giá khởi điểm: giá không đổi nhưng đã có người dẫn đầu.
        if (comparison > 0 || (comparison == 0 && leaderId == null)) {
            price = amount;
            leaderId = bidderId;
            leaderName = bidderName;
        }
    }

    private void extendEndTime(Instant candidate) {
        if (candidate != null && (endTime == null || candidate.isAfter(endTime))) {
            endTime = candidate;
        }
    }

    /** Thứ tự khai báo trong enum đúng bằng chiều chuyển trạng thái, nên so sánh được trực tiếp. */
    private void advanceStatus(AuctionStatus next) {
        if (next.compareTo(status) > 0) {
            status = next;
        }
    }

    /** Đã nhận ảnh chụp từ server chưa; chưa có thì chưa đủ dữ liệu để hiển thị. */
    public boolean isLoaded() {
        return snapshot != null;
    }

    public AuctionDto snapshot() {
        return snapshot;
    }

    public AuctionStatus status() {
        return status;
    }

    public BigDecimal price() {
        return price;
    }

    /** Tên người dẫn đầu (hoặc người thắng khi phiên đã kết thúc), rỗng nếu chưa có bid. */
    public Optional<String> leaderName() {
        return Optional.ofNullable(leaderName != null ? leaderName : leaderId);
    }

    public Instant endTime() {
        return endTime;
    }

    public List<BidDto> bidsAscending() {
        return Collections.unmodifiableList(bids);
    }

    public boolean isRunning() {
        return isLoaded() && status == AuctionStatus.RUNNING;
    }

    /** Chỉ người thắng hoặc Admin được xác nhận thanh toán; server kiểm tra lại. */
    public boolean canBePaidBy(UserDto user) {
        return isLoaded() && user != null && status == AuctionStatus.FINISHED && leaderId != null
                && (user.role() == Role.ADMIN || user.id().equals(leaderId));
    }
}
