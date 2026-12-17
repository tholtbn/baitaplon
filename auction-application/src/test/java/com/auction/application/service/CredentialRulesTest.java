package com.auction.application.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.auction.domain.exception.ValidationException;
import java.util.List;
import org.junit.jupiter.api.Test;

class CredentialRulesTest {

    @Test
    void acceptsPersonalAndCompanyEmails() {
        for (String email : List.of("example@gmail.com", "nguyen.van.a@congty.com.vn", "a_b+tag@mail.uet.vnu.edu.vn",
                "SALES@My-Company.io")) {
            assertDoesNotThrow(() -> CredentialRules.email(email), email);
        }
        assertEquals("sales@my-company.io", CredentialRules.email("  SALES@My-Company.io "));
    }

    @Test
    void rejectsRandomTextAsEmail() {
        for (String email : List.of("abc", "abc@", "@gmail.com", "abc@gmail", "a@@gmail.com", "a..b@gmail.com",
                ".a@gmail.com", "a.@gmail.com", "a@-gmail.com", "a b@gmail.com", "nguyễn@gmail.com",
                "a@gmail.c", "a@gmail.com.", "")) {
            assertThrows(ValidationException.class, () -> CredentialRules.email(email), email);
        }
    }

    @Test
    void passwordMustBeUnaccentedAndLongEnough() {
        assertDoesNotThrow(() -> CredentialRules.password("Abc@123"));
        assertThrows(ValidationException.class, () -> CredentialRules.password("abc12"));        // quá ngắn
        assertThrows(ValidationException.class, () -> CredentialRules.password("mậtkhẩu123"));   // đang bật Telex
        assertThrows(ValidationException.class, () -> CredentialRules.password("abc 1234"));      // có khoảng trắng
        assertThrows(ValidationException.class, () -> CredentialRules.password(null));
    }

    @Test
    void usernameRules() {
        assertEquals("bidder_01", CredentialRules.username(" bidder_01 "));
        assertThrows(ValidationException.class, () -> CredentialRules.username("ab"));
        assertThrows(ValidationException.class, () -> CredentialRules.username("tênđăngnhập"));
        assertThrows(ValidationException.class, () -> CredentialRules.username("Admin"));       // tên dành riêng
        assertThrows(ValidationException.class, () -> CredentialRules.username("root"));
    }
}
