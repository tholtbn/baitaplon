package com.auction.contract.protocol;

/** Hằng số của giao thức Client–Server. Mô tả đầy đủ ở docs/protocol.md. */
public final class Protocol {

    /** Tăng khi thay đổi giao thức theo cách không tương thích ngược. */
    public static final int VERSION = 1;

    public static final int DEFAULT_PORT = 8080;

    /** Độ dài tối đa của một dòng JSON (ký tự). Server đóng kết nối nếu vượt quá. */
    public static final int MAX_LINE_CHARS = 64 * 1024;

    /** Server đóng kết nối nếu client im lặng quá thời gian này (client nên gửi PING định kỳ). */
    public static final int IDLE_TIMEOUT_SECONDS = 60;

    /** Khoảng thời gian khuyến nghị giữa hai PING của client. */
    public static final int PING_INTERVAL_SECONDS = 20;

    private Protocol() {}
}
