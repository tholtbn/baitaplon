package com.auction.client.model;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Quy tắc của ô nhập tiền, tách khỏi JavaFX để kiểm thử được: tự chèn dấu phẩy ngăn cách hàng nghìn
 * khi gõ (25000000 → 25,000,000), dấu chấm là phần thập phân, tối đa 2 chữ số.
 */
public final class MoneyInput {

    /** Khớp giới hạn của server: 17 chữ số phần nguyên, 2 chữ số thập phân. */
    private static final Pattern TYPED = Pattern.compile("\\d{0,17}(\\.\\d{0,2})?");

    /** Số dán từ nơi khác theo kiểu Việt Nam, vd. 25.000.000 (từ hai dấu chấm trở lên). */
    private static final Pattern DOT_GROUPED = Pattern.compile("\\d{1,3}(\\.\\d{3}){2,}");

    private MoneyInput() {}

    /** Nội dung ô sau khi chèn dấu phẩy; rỗng (Optional) nếu không phải số tiền, tức là bỏ lần gõ. */
    public static Optional<String> reformat(String typed) {
        String plain = withoutGrouping(typed);
        if (!TYPED.matcher(plain).matches()) {
            return Optional.empty();
        }
        int dot = plain.indexOf('.');
        String integerPart = dot < 0 ? plain : plain.substring(0, dot);
        String decimalPart = dot < 0 ? "" : plain.substring(dot);
        return Optional.of(group(integerPart) + decimalPart);
    }

    /** Hiển thị số có sẵn trong ô nhập, bỏ phần ".00" thừa. */
    public static String format(BigDecimal amount) {
        return reformat(amount.stripTrailingZeros().toPlainString()).orElse(amount.toPlainString());
    }

    /** Số tiền trong ô, null nếu trống hoặc không hợp lệ. */
    public static BigDecimal parse(String text) {
        if (text == null) {
            return null;
        }
        try {
            return new BigDecimal(withoutGrouping(text));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Vị trí con trỏ sao cho bên trái nó có đúng {@code count} ký tự không phải dấu phẩy. */
    public static int caretAfter(String formatted, int count) {
        int position = 0;
        for (int seen = 0; position < formatted.length() && seen < count; position++) {
            if (formatted.charAt(position) != ',') {
                seen++;
            }
        }
        return position;
    }

    /** Số ký tự không phải dấu phẩy. */
    public static int significantLength(String text) {
        return withoutGrouping(text).length();
    }

    private static String withoutGrouping(String text) {
        String plain = text.replaceAll("[,\\sđ]", "");
        return DOT_GROUPED.matcher(plain).matches() ? plain.replace(".", "") : plain;
    }

    private static String group(String digits) {
        StringBuilder result = new StringBuilder(digits);
        for (int i = digits.length() - 3; i > 0; i -= 3) {
            result.insert(i, ',');
        }
        return result.toString();
    }
}
