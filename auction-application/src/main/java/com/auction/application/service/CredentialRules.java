package com.auction.application.service;

import com.auction.domain.exception.ValidationException;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Luật định dạng cho thông tin đăng ký. Client kiểm tra trước để báo lỗi ngay, nhưng server vẫn
 * kiểm tra lại ở đây vì không được tin dữ liệu client gửi lên.
 */
public final class CredentialRules {

    /** 3–32 ký tự: chữ không dấu, số, dấu chấm, gạch dưới, gạch ngang. */
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{3,32}");

    /**
     * Dạng {@code ten@mien.duoi}: phần tên không bắt đầu/kết thúc bằng dấu chấm và không có hai dấu
     * chấm liền nhau; miền gồm các nhãn chữ/số (gạch ngang ở giữa), đuôi cuối là 2–24 chữ cái.
     * Nhận cả gmail.com lẫn miền công ty như congty.com.vn.
     */
    private static final Pattern EMAIL = Pattern.compile(
            "(?!\\.)(?!.*\\.\\.)[A-Za-z0-9._%+-]{1,64}(?<!\\.)"
                    + "@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,24}");

    /** 6–64 ký tự in được trong bảng ASCII, không có khoảng trắng (không dấu tiếng Việt). */
    private static final Pattern PASSWORD = Pattern.compile("[\\x21-\\x7E]{6,64}");

    /** Tên dành riêng cho hệ thống, người dùng không tự đăng ký được (tránh giả làm quản trị). */
    private static final Set<String> RESERVED = Set.of("admin", "administrator", "root", "system", "sysadmin");

    private CredentialRules() {}

    public static String username(String username) {
        String value = username == null ? "" : username.trim();
        if (!USERNAME.matcher(value).matches()) {
            throw new ValidationException(
                    "Username must be 3-32 characters: unaccented letters, digits, '.', '_' or '-'");
        }
        if (RESERVED.contains(value.toLowerCase(Locale.ROOT))) {
            throw new ValidationException("Username '" + value + "' is reserved");
        }
        return value;
    }

    /** Trả về email đã chuẩn hóa (bỏ khoảng trắng, chữ thường). */
    public static String email(String email) {
        String value = email == null ? "" : email.trim();
        if (value.length() > 254 || !EMAIL.matcher(value).matches()) {
            throw new ValidationException("Email must look like name@example.com");
        }
        return value.toLowerCase(Locale.ROOT);
    }

    public static String password(String password) {
        if (password == null || !PASSWORD.matcher(password).matches()) {
            throw new ValidationException(
                    "Password must be 6-64 characters using unaccented letters, digits or symbols (no spaces)");
        }
        return password;
    }
}
