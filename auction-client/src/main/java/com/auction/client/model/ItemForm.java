package com.auction.client.model;

import com.auction.contract.vocab.ItemType;
import java.math.BigDecimal;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Logic của form sản phẩm phía Seller, tách khỏi JavaFX để kiểm thử được: ghép/tách mô tả theo
 * tình trạng, gom thông số riêng theo loại, và kiểm tra dữ liệu trước khi gửi lên server.
 *
 * <p>Tên khóa thông số (brand, warrantyMonths...) phải khớp {@code ItemFactory} ở server.
 */
public final class ItemForm {

    /** Các lựa chọn tình trạng hiển thị trong ComboBox. */
    public static final List<String> CONDITIONS =
            List.of("Mới 100%", "Như mới (99%)", "Đã qua sử dụng", "Cần sửa chữa");

    /** Giới hạn của server (Item, Guard.requireMoney); kiểm tra trước để báo lỗi ngay trên form. */
    static final int MAX_TEXT_LENGTH = 255;
    static final int MAX_DESCRIPTION_LENGTH = 2000;
    private static final int MONEY_SCALE = 2;
    private static final int MONEY_INTEGER_DIGITS = 17;

    static final String CONDITION_PREFIX = "Tình trạng: ";

    /** Một thông số riêng: khóa gửi lên server, nhãn tiếng Việt, có phải là số nguyên không. */
    public record Field(String key, String label, boolean integer, int min, int max) {}

    private static final int THIS_YEAR = Year.now().getValue();

    private static final Map<ItemType, List<Field>> FIELDS = Map.of(
            ItemType.ELECTRONICS, List.of(
                    new Field("brand", "Hãng sản xuất", false, 0, 0),
                    new Field("warrantyMonths", "Bảo hành (tháng)", true, 0, 120)),
            ItemType.ART, List.of(
                    new Field("artist", "Tác giả", false, 0, 0),
                    new Field("creationYear", "Năm sáng tác", true, 1, THIS_YEAR)),
            ItemType.VEHICLE, List.of(
                    new Field("make", "Hãng xe", false, 0, 0),
                    new Field("model", "Dòng xe", false, 0, 0),
                    new Field("manufactureYear", "Năm sản xuất", true, 1886, THIS_YEAR + 1)));

    private ItemForm() {}

    public static List<Field> fieldsOf(ItemType type) {
        return type == null ? List.of() : FIELDS.getOrDefault(type, List.of());
    }

    /** Mô tả gửi lên server = dòng "Tình trạng: ..." + phần thông tin khác (nếu có). */
    public static String composeDescription(String condition, String otherInfo) {
        String other = otherInfo == null ? "" : otherInfo.trim();
        if (condition == null || condition.isBlank()) {
            return other;
        }
        return other.isEmpty() ? CONDITION_PREFIX + condition : CONDITION_PREFIX + condition + "\n" + other;
    }

    /** Tách mô tả đã lưu thành {tình trạng (có thể null), thông tin khác}. */
    public static String[] splitDescription(String description) {
        if (description == null || description.isBlank()) {
            return new String[] {null, ""};
        }
        String text = description.replace("\r", "");
        if (!text.startsWith(CONDITION_PREFIX)) {
            return new String[] {null, text};
        }
        int newline = text.indexOf('\n');
        String condition = (newline < 0 ? text : text.substring(0, newline)).substring(CONDITION_PREFIX.length()).trim();
        String other = newline < 0 ? "" : text.substring(newline + 1).trim();
        return new String[] {condition, other};
    }

    /**
     * Kiểm tra form; trả về danh sách lỗi bằng tiếng Việt (rỗng = hợp lệ).
     *
     * @param attributes thông số riêng, khóa theo {@link #fieldsOf}
     */
    public static List<String> validate(ItemType type, String name, String startingPrice, String condition,
                                        Map<String, String> attributes) {
        List<String> errors = new ArrayList<>();
        if (type == null) {
            errors.add("Chọn loại sản phẩm.");
        }
        if (name == null || name.isBlank()) {
            errors.add("Nhập tên sản phẩm.");
        } else if (name.trim().length() > MAX_TEXT_LENGTH) {
            errors.add("Tên sản phẩm tối đa " + MAX_TEXT_LENGTH + " ký tự.");
        }
        BigDecimal price = parseMoney(startingPrice);
        if (price == null || price.signum() <= 0) {
            errors.add("Giá khởi điểm phải là số lớn hơn 0 (không dùng dấu chấm ngăn cách).");
        } else if (!fitsMoneyFormat(price)) {
            errors.add("Giá khởi điểm tối đa 17 chữ số phần nguyên và 2 chữ số thập phân.");
        }
        if (condition == null || condition.isBlank()) {
            errors.add("Chọn tình trạng sản phẩm.");
        }
        for (Field field : fieldsOf(type)) {
            String value = attributes == null ? null : attributes.get(field.key());
            if (value == null || value.isBlank()) {
                errors.add("Nhập " + field.label().toLowerCase() + ".");
            } else if (!field.integer() && value.trim().length() > MAX_TEXT_LENGTH) {
                errors.add(field.label() + " tối đa " + MAX_TEXT_LENGTH + " ký tự.");
            } else if (field.integer()) {
                Integer number = parseInt(value);
                if (number == null || number < field.min() || number > field.max()) {
                    errors.add(field.label() + " phải là số nguyên từ " + field.min() + " đến " + field.max() + ".");
                }
            }
        }
        return errors;
    }

    /** Gom các ô thông số thành map gửi lên server (bỏ khoảng trắng thừa, giữ thứ tự). */
    public static Map<String, String> attributes(ItemType type, Map<String, String> rawValues) {
        Map<String, String> result = new LinkedHashMap<>();
        for (Field field : fieldsOf(type)) {
            String value = rawValues.get(field.key());
            result.put(field.key(), value == null ? "" : value.trim());
        }
        return result;
    }

    public static BigDecimal parseMoney(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static boolean fitsMoneyFormat(BigDecimal value) {
        BigDecimal normalized = value.stripTrailingZeros();
        return normalized.scale() <= MONEY_SCALE
                && (long) normalized.precision() - normalized.scale() <= MONEY_INTEGER_DIGITS;
    }

    /** Lỗi của phần mô tả đã ghép (tình trạng + thông tin khác), null nếu hợp lệ. */
    public static String descriptionError(String description) {
        return description != null && description.length() > MAX_DESCRIPTION_LENGTH
                ? "Mô tả tối đa " + MAX_DESCRIPTION_LENGTH + " ký tự." : null;
    }

    private static Integer parseInt(String text) {
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
