package com.auction.infrastructure.seed;

import com.auction.application.port.AuctionRepository;
import com.auction.application.port.IdGenerator;
import com.auction.application.port.ItemRepository;
import com.auction.application.port.PasswordHasher;
import com.auction.application.port.UserRepository;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.auction.Auction;
import com.auction.domain.model.item.Art;
import com.auction.domain.model.item.Electronics;
import com.auction.domain.model.item.Item;
import com.auction.domain.model.item.Vehicle;
import com.auction.domain.model.user.Admin;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import com.auction.domain.rule.AntiSnipingPolicy;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * Nạp dữ liệu demo khi database còn trống: 4 tài khoản, 3 sản phẩm (mỗi loại một), 3 phiên.
 *
 * <ul>
 *   <li>admin / admin123 (ADMIN), seller1 / 123456 (SELLER),
 *       bidder1, bidder2 / 123456 (BIDDER)</li>
 *   <li>Phiên điện thoại: đang diễn ra 30 phút, anti-sniping 30 giây cuối gia hạn 60 giây</li>
 *   <li>Phiên tranh: kết thúc sau 3 phút, để xem phiên tự đóng và xác định người thắng</li>
 *   <li>Phiên ô tô: bắt đầu sau 2 phút (OPEN), để xem phiên tự chuyển RUNNING</li>
 * </ul>
 */
public class DemoDataSeeder {

    public static final String DEMO_PASSWORD = "123456";
    public static final String ADMIN_PASSWORD = "admin123";

    private final UserRepository users;
    private final ItemRepository items;
    private final AuctionRepository auctions;
    private final PasswordHasher hasher;
    private final IdGenerator ids;
    private final Clock clock;

    public DemoDataSeeder(
        UserRepository users,
        ItemRepository items,
        AuctionRepository auctions,
        PasswordHasher hasher,
        IdGenerator ids,
        Clock clock
    ) {
        this.users = users;
        this.items = items;
        this.auctions = auctions;
        this.hasher = hasher;
        this.ids = ids;
        this.clock = clock;
    }

    public static final String ADMIN_USERNAME = "admin";

    /**
     * Đảm bảo hệ thống luôn có một tài khoản quản trị (kể cả database tạo từ trước, khi người dùng đã
     * đăng ký trước đó). Không bao giờ tạo trùng.
     *
     * @return {@code true} nếu vừa tạo tài khoản admin
     */
    public boolean ensureAdmin() {
        boolean hasAdmin = users.findAll().stream().anyMatch(u -> u.getRole() == Role.ADMIN);
        if (hasAdmin || users.findByUsername(ADMIN_USERNAME).isPresent()) {
            return false;
        }
        users.save(new Admin(ids.newId(), ADMIN_USERNAME, hasher.hash(ADMIN_PASSWORD), "admin@auction.local"));
        return true;
    }

    /** Trả về {@code true} nếu đã nạp; {@code false} nếu database đã có dữ liệu nên bỏ qua. */
    public boolean seedIfEmpty() {
        if (!users.findAll().isEmpty()) {
            return false;
        }
        users.save(
            new Admin(ids.newId(), "admin", hasher.hash(ADMIN_PASSWORD), "admin@auction.local")
        );
        Seller seller = new Seller(
            ids.newId(),
            "seller1",
            hasher.hash(DEMO_PASSWORD),
            "seller1@auction.local"
        );
        users.save(seller);
        users.save(
            new Bidder(ids.newId(), "bidder1", hasher.hash(DEMO_PASSWORD), "bidder1@auction.local")
        );
        users.save(
            new Bidder(ids.newId(), "bidder2", hasher.hash(DEMO_PASSWORD), "bidder2@auction.local")
        );

        Item phone = new Electronics(
            ids.newId(),
            seller.getId(),
            "iPhone 15 Pro",
            "Máy 99%, đủ phụ kiện",
            new BigDecimal("15000000"),
            "Apple",
            12
        );
        Item painting = new Art(
            ids.newId(),
            seller.getId(),
            "Tranh sơn dầu Hồ Gươm",
            "Khổ 60x90, có chứng nhận",
            new BigDecimal("5000000"),
            "Nguyễn Văn A",
            2015
        );
        Item car = new Vehicle(
            ids.newId(),
            seller.getId(),
            "Toyota Vios 2020",
            "Một chủ, 40.000 km",
            new BigDecimal("400000000"),
            "Toyota",
            "Vios",
            2020
        );
        items.save(phone);
        items.save(painting);
        items.save(car);

        Instant now = clock.instant();
        AntiSnipingPolicy antiSniping = new AntiSnipingPolicy(
            Duration.ofSeconds(30),
            Duration.ofSeconds(60)
        );
        auctions.save(
            new Auction(
                ids.newId(),
                phone.getId(),
                seller.getId(),
                phone.getStartingPrice(),
                now.minus(Duration.ofMinutes(1)),
                now.plus(Duration.ofMinutes(30)),
                antiSniping
            )
        );
        auctions.save(
            new Auction(
                ids.newId(),
                painting.getId(),
                seller.getId(),
                painting.getStartingPrice(),
                now.minus(Duration.ofMinutes(1)),
                now.plus(Duration.ofMinutes(3)),
                antiSniping
            )
        );
        auctions.save(
            new Auction(
                ids.newId(),
                car.getId(),
                seller.getId(),
                car.getStartingPrice(),
                now.plus(Duration.ofMinutes(2)),
                now.plus(Duration.ofMinutes(60)),
                antiSniping
            )
        );
        return true;
    }
}
