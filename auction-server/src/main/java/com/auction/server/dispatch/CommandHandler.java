package com.auction.server.dispatch;

import com.auction.contract.protocol.Request;
import com.auction.server.network.ClientSession;

/**
 * Xử lý một loại lệnh (Command Pattern): mỗi {@code MessageType} gắn với một handler.
 * Trả về payload của Response thành công (có thể {@code null}); lỗi thì ném exception để
 * {@link CommandDispatcher} chuyển thành Response lỗi.
 */
@FunctionalInterface
public interface CommandHandler {
    Object handle(Request request, ClientSession session) throws Exception;
}
