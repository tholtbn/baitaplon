package com.auction.domain.model;

import com.auction.domain.exception.ValidationException;
import java.math.BigDecimal;

/** Các hàm kiểm tra điều kiện đầu vào dùng chung cho entity (tránh lặp code validate). */
public final class Guard {

    /** Số chữ số thập phân tối đa của tiền. */
    public static final int MONEY_SCALE = 2;

    /** Số chữ số phần nguyên tối đa của tiền. */
    public static final int MONEY_INTEGER_DIGITS = 17;

    private Guard() {}

    /** Trả về chính {@code value} nếu không null, ngược lại ném {@link ValidationException}. */
    public static <T> T requireNonNull(T value, String fieldName) {
        if (value == null) {
            throw new ValidationException(fieldName + " must not be null");
        }
        return value;
    }

    /** Trả về chính {@code value} nếu không null và không rỗng/toàn khoảng trắng. */
    public static String requireNotBlank(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(fieldName + " must not be blank");
        }
        return value;
    }

    /** Trả về chính {@code value} nếu lớn hơn 0. */
    public static BigDecimal requirePositive(BigDecimal value, String fieldName) {
        if (value == null || value.signum() <= 0) {
            throw new ValidationException(fieldName + " must be greater than zero");
        }
        return value;
    }

    /**
     * Số tiền hợp lệ: lớn hơn 0, tối đa {@link #MONEY_SCALE} chữ số thập phân và
     * {@link #MONEY_INTEGER_DIGITS} chữ số phần nguyên. Khớp cột DECIMAL(19,2) của database: nếu cho
     * qua 100.001 thì database làm tròn thành 100.00 và giá "cao hơn" hóa ra bằng giá cũ.
     */
    public static BigDecimal requireMoney(BigDecimal value, String fieldName) {
        requirePositive(value, fieldName);
        BigDecimal normalized = value.stripTrailingZeros();
        if (normalized.scale() > MONEY_SCALE) {
            throw new ValidationException(
                    fieldName + " must have at most " + MONEY_SCALE + " decimal places");
        }
        if ((long) normalized.precision() - normalized.scale() > MONEY_INTEGER_DIGITS) {
            throw new ValidationException(fieldName + " is too large");
        }
        return value;
    }

    /** Trả về chính {@code value} nếu không null và không dài quá {@code maxLength} ký tự. */
    public static String requireMaxLength(String value, int maxLength, String fieldName) {
        if (requireNonNull(value, fieldName).length() > maxLength) {
            throw new ValidationException(
                    fieldName + " must be at most " + maxLength + " characters");
        }
        return value;
    }

    /** Trả về chính {@code value} nếu {@code value >= minimum}. */
    public static int requireAtLeast(int value, int minimum, String fieldName) {
        if (value < minimum) {
            throw new ValidationException(fieldName + " must be at least " + minimum);
        }
        return value;
    }
}