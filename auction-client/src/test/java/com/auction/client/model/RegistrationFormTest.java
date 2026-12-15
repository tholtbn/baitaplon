package com.auction.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class RegistrationFormTest {

    @Test
    void validRegistrationHasNoErrors() {
        assertTrue(RegistrationForm.validate("lan.nguyen", "lan@gmail.com", "Abc@123", "Abc@123").isEmpty());
        assertTrue(RegistrationForm.validate("hr_team", "hr@congty.com.vn", "secret1", "secret1").isEmpty());
    }

    @Test
    void randomEmailIsRejected() {
        for (String email : List.of("abc", "abc@gmail", "@gmail.com", "a..b@gmail.com", "lan gmail.com")) {
            List<String> errors = RegistrationForm.validate("lan", email, "secret1", "secret1");
            assertEquals(1, errors.size(), email);
            assertTrue(errors.get(0).startsWith("Email chưa đúng định dạng"), email);
        }
    }

    @Test
    void telexTypedPasswordGetsAKeyboardHint() {
        List<String> errors = RegistrationForm.validate("lan", "lan@gmail.com", "mậtkhẩu1", "mậtkhẩu1");
        assertEquals(List.of(RegistrationForm.VIETNAMESE_INPUT_WARNING), errors);
        assertTrue(RegistrationForm.hasVietnameseOrNonAscii("anhđẹp"));
        assertFalse(RegistrationForm.hasVietnameseOrNonAscii("Abc@123"));
    }

    @Test
    void otherRules() {
        assertTrue(RegistrationForm.validate("lan", "lan@gmail.com", "secret1", "secret2")
                .contains("Mật khẩu nhập lại không khớp."));
        assertTrue(RegistrationForm.validate("admin", "a@gmail.com", "secret1", "secret1").get(0)
                .contains("dành riêng"));
        assertTrue(RegistrationForm.validate("ab", "a@gmail.com", "abc", "abc").size() >= 2);
    }
}
