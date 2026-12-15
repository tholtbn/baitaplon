package com.auction.client.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.auction.contract.vocab.ErrorCode;
import org.junit.jupiter.api.Test;

class ErrorMessagesTest {

    @Test
    void knownServerMessagesAreShownInVietnamese() {
        assertEquals("Giá đặt phải cao hơn giá hiện tại 1,200,000 đ.", ErrorMessages.mapCode(
                ErrorCode.INVALID_BID, "Bid must be higher than the current price 1200000.00"));
        assertEquals("Số tiền đặt chỉ được có tối đa 2 chữ số thập phân.", ErrorMessages.mapCode(
                ErrorCode.VALIDATION, "amount must have at most 2 decimal places"));
        assertEquals("Không hủy được phiên đã có người đặt giá.", ErrorMessages.mapCode(
                ErrorCode.INVALID_STATE, "Cannot cancel an auction that already has bids"));
    }

    @Test
    void unknownMessagesFallBackToTheErrorCode() {
        assertEquals("Bạn không có quyền thực hiện thao tác này.",
                ErrorMessages.mapCode(ErrorCode.FORBIDDEN, "something new"));
        assertTrue(ErrorMessages.mapCode(ErrorCode.VALIDATION, "something new").contains("something new"));
        assertEquals("Phiên đấu giá đã đóng hoặc chưa bắt đầu.",
                ErrorMessages.mapCode(ErrorCode.AUCTION_CLOSED, null));
    }
}
