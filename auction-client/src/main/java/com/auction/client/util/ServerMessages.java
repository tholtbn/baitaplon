package com.auction.client.util;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Dịch các câu lỗi tiếng Anh của server sang tiếng Việt để hiển thị. Server giữ tiếng Anh vì câu đó
 * còn dùng cho log và test; câu chưa có trong bảng thì {@link #translate} trả về rỗng.
 */
final class ServerMessages {

    private static final Map<String, String> FIELDS = Map.ofEntries(
            Map.entry("amount", "Số tiền đặt"),
            Map.entry("maxBid", "Giá tối đa"),
            Map.entry("increment", "Bước giá"),
            Map.entry("startingPrice", "Giá khởi điểm"),
            Map.entry("name", "Tên sản phẩm"),
            Map.entry("description", "Mô tả"),
            Map.entry("brand", "Hãng sản xuất"),
            Map.entry("warrantyMonths", "Thời gian bảo hành"),
            Map.entry("artist", "Tác giả"),
            Map.entry("creationYear", "Năm sáng tác"),
            Map.entry("make", "Hãng xe"),
            Map.entry("model", "Dòng xe"),
            Map.entry("manufactureYear", "Năm sản xuất"),
            Map.entry("startTime", "Thời điểm bắt đầu"),
            Map.entry("endTime", "Thời điểm kết thúc"));

    private static final Map<Pattern, Function<Matcher, String>> RULES = new LinkedHashMap<>();

    static {
        rule("Bid must be at least the starting price (.+)",
                m -> "Giá đặt phải từ giá khởi điểm " + money(m.group(1)) + " trở lên.");
        rule("Bid must be higher than the current price (.+)",
                m -> "Giá đặt phải cao hơn giá hiện tại " + money(m.group(1)) + ".");
        rule("maxBid must be higher than the current price (.+)",
                m -> "Giá tối đa phải cao hơn giá hiện tại " + money(m.group(1)) + ".");
        rule("Seller cannot bid on their own auction", m -> "Bạn không thể đặt giá phiên của chính mình.");
        rule("increment must not exceed maxBid", m -> "Bước giá không được lớn hơn giá tối đa.");
        rule("endTime must be in the future", m -> "Thời điểm kết thúc phải ở tương lai.");
        rule("endTime must be after startTime", m -> "Thời điểm kết thúc phải sau thời điểm bắt đầu.");
        rule("window and extension must not be negative", m -> "Thời gian gia hạn không được âm.");
        rule("Cannot edit an item in an active auction", m -> "Không sửa được sản phẩm đang có phiên đấu giá.");
        rule("Cannot delete an item that has been used in an auction",
                m -> "Không xóa được sản phẩm đã từng đưa vào phiên đấu giá.");
        rule("Item already has an active or completed auction",
                m -> "Sản phẩm này đang có phiên đấu giá hoặc đã có người thắng.");
        rule("Cannot cancel an auction that already has bids", m -> "Không hủy được phiên đã có người đặt giá.");
        rule("Admin cannot block their own account", m -> "Không thể tự khóa tài khoản của chính mình.");
        rule("Username already exists: (.+)", m -> "Tên đăng nhập \"" + m.group(1) + "\" đã có người dùng.");
        rule("Username '(.+)' is reserved", m -> "Tên đăng nhập \"" + m.group(1) + "\" dành riêng cho hệ thống.");
        rule("(\\w+) must not be (?:blank|null)", m -> field(m) + " không được để trống.");
        rule("(\\w+) must be greater than zero", m -> field(m) + " phải lớn hơn 0.");
        rule("(\\w+) must have at most (\\d+) decimal places",
                m -> field(m) + " chỉ được có tối đa " + m.group(2) + " chữ số thập phân.");
        rule("(\\w+) is too large", m -> field(m) + " quá lớn.");
        rule("(\\w+) must be at most (\\d+) characters", m -> field(m) + " tối đa " + m.group(2) + " ký tự.");
        rule("(\\w+) must be at least (\\d+)", m -> field(m) + " phải từ " + m.group(2) + " trở lên.");
        rule("Missing attribute: (\\w+)", m -> field(m) + " không được để trống.");
        rule("Attribute (\\w+) must be an integer: .*", m -> field(m) + " phải là số nguyên.");
    }

    private ServerMessages() {}

    static Optional<String> translate(String serverMessage) {
        if (serverMessage == null) {
            return Optional.empty();
        }
        for (Map.Entry<Pattern, Function<Matcher, String>> rule : RULES.entrySet()) {
            Matcher matcher = rule.getKey().matcher(serverMessage);
            if (matcher.matches()) {
                return Optional.of(rule.getValue().apply(matcher));
            }
        }
        return Optional.empty();
    }

    private static void rule(String regex, Function<Matcher, String> translation) {
        RULES.put(Pattern.compile(regex), translation);
    }

    private static String field(Matcher matcher) {
        return FIELDS.getOrDefault(matcher.group(1), matcher.group(1));
    }

    private static String money(String plainAmount) {
        try {
            return Formats.money(new BigDecimal(plainAmount));
        } catch (NumberFormatException e) {
            return plainAmount;
        }
    }
}
