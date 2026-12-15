package com.auction.client.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class MoneyInputTest {

    @Test
    void groupsThousandsWhileTyping() {
        assertEquals("", reformat(""));
        assertEquals("999", reformat("999"));
        assertEquals("1,000", reformat("1000"));
        assertEquals("25,000,000", reformat("25,000,00" + "0"));
        assertEquals("1,234.5", reformat("1234.5"));
    }

    @Test
    void acceptsPastedAmounts() {
        assertEquals("25,000,000", reformat("25.000.000"));
        assertEquals("25,000,000", reformat("25 000 000 đ"));
    }

    @Test
    void rejectsWhatTheServerWouldReject() {
        assertTrue(MoneyInput.reformat("12a").isEmpty());
        assertTrue(MoneyInput.reformat("-5").isEmpty());
        assertTrue(MoneyInput.reformat("100.001").isEmpty());
        assertTrue(MoneyInput.reformat("1".repeat(18)).isEmpty());
    }

    @Test
    void parsesTheGroupedText() {
        assertEquals(new BigDecimal("25000000"), MoneyInput.parse("25,000,000"));
        assertNull(MoneyInput.parse(""));
        assertNull(MoneyInput.parse(null));
        assertNull(MoneyInput.parse("."));
    }

    @Test
    void formatsStoredPriceWithoutRedundantDecimals() {
        assertEquals("25,000,000", MoneyInput.format(new BigDecimal("25000000.00")));
        assertEquals("1,000.5", MoneyInput.format(new BigDecimal("1000.50")));
    }

    @Test
    void caretStaysAfterTheSameDigits() {
        assertEquals(5, MoneyInput.caretAfter("1,234", 4));
        assertEquals(1, MoneyInput.caretAfter("1,234", 1));
        assertEquals(0, MoneyInput.caretAfter("", 0));
    }

    private static String reformat(String typed) {
        return MoneyInput.reformat(typed).orElseThrow();
    }
}
