package com.auction.client.model;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Kiểm tra form đăng ký phía client (không dùng JavaFX nên test được). Luật trùng với
 * {@code CredentialRules} ở server; server vẫn kiểm tra lại.
 */
public final class RegistrationForm {

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9._-]{3,32}");
    private static final Pattern EMAIL = Pattern.compile(
            "(?!\\.)(?!.*\\.\\.)[A-Za-z0-9._%+-]{1,64}(?<!\\.)"
                    + "@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,24}");
    private static final Pattern PASSWORD = Pattern.compile("[\\x21-\\x7E]{6,64}");
    private static final Set<String> RESERVED = Set.of("admin", "administrator", "root", "system", "sysadmin");

    /** Thông báo khi phát hiện chữ có dấu trong ô mật khẩu (đang bật Telex/VNI). */
    public static final String VIETNAMESE_INPUT_WARNING =
            "Có vẻ bạn đang bật bộ gõ tiếng Việt (Telex/VNI): mật khẩu đang có chữ có dấu. "
                    + "Hãy chuyển sang gõ tiếng Anh (Ctrl+Shift hoặc phím tắt của Unikey/EVKey) rồi nhập lại.";

    private RegistrationForm() {}

    /** {@code true} nếu chuỗi có ký tự ngoài bảng ASCII, thường do bộ gõ tiếng Việt chèn vào. */
    public static boolean hasVietnameseOrNonAscii(String text) {
        return text != null && text.chars().anyMatch(c -> c > 0x7E);
    }

    /** Kiểm tra toàn bộ form; trả về danh sách lỗi tiếng Việt (rỗng = hợp lệ). */
    public static List<String> validate(String username, String email, String password, String confirmPassword) {
        List<String> errors = new ArrayList<>();
        String user = username == null ? "" : username.trim();
        if (!USERNAME.matcher(user).matches()) {
            errors.add("Tên đăng nhập 3–32 ký tự, chỉ gồm chữ không dấu, số, dấu chấm, gạch dưới hoặc gạch ngang.");
        } else if (RESERVED.contains(user.toLowerCase(Locale.ROOT))) {
            errors.add("Tên đăng nhập \"" + user + "\" dành riêng cho hệ thống, hãy chọn tên khác.");
        }
        String mail = email == null ? "" : email.trim();
        if (mail.length() > 254 || !EMAIL.matcher(mail).matches()) {
            errors.add("Email chưa đúng định dạng, ví dụ: example@gmail.com hoặc ten@congty.com.vn.");
        }
        if (hasVietnameseOrNonAscii(password)) {
            errors.add(VIETNAMESE_INPUT_WARNING);
        } else if (password == null || !PASSWORD.matcher(password).matches()) {
            errors.add("Mật khẩu 6–64 ký tự, gồm chữ không dấu, số hoặc ký hiệu, không có khoảng trắng.");
        }
        if (password != null && !password.equals(confirmPassword)) {
            errors.add("Mật khẩu nhập lại không khớp.");
        }
        return errors;
    }
}
