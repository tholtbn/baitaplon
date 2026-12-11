package com.auction.contract.protocol;

import com.auction.contract.vocab.ErrorCode;

/**
 * Dòng nhận được không đúng giao thức. Mang theo {@code requestId} (nếu đọc được) để server vẫn
 * trả lời đúng request thay vì im lặng.
 */
public class ProtocolException extends RuntimeException {

    private final String requestId;
    private final ErrorCode code;

    public ProtocolException(String requestId, ErrorCode code, String message) {
        super(message);
        this.requestId = requestId;
        this.code = code;
    }

    public ProtocolException(String requestId, ErrorCode code, String message, Throwable cause) {
        super(message, cause);
        this.requestId = requestId;
        this.code = code;
    }

    /** Có thể null nếu không đọc được requestId từ dòng lỗi. */
    public String requestId() {
        return requestId;
    }

    public ErrorCode code() {
        return code;
    }

    /** Response lỗi tương ứng để server gửi lại client. */
    public Response toResponse() {
        return Response.error(requestId, code, getMessage());
    }
}
