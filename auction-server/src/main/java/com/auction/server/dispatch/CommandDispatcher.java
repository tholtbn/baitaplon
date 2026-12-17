package com.auction.server.dispatch;

import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.protocol.Response;
import com.auction.contract.vocab.ErrorCode;
import com.auction.server.error.ExceptionMapper;
import com.auction.server.network.ClientSession;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/** Controller trung tâm: chọn handler theo {@code MessageType} và luôn trả về đúng một Response. */
public class CommandDispatcher {

    private final Map<MessageType, CommandHandler> handlers = new EnumMap<>(MessageType.class);

    public void register(MessageType type, CommandHandler handler) {
        if (handlers.putIfAbsent(type, handler) != null) {
            throw new IllegalStateException("Handler already registered for " + type);
        }
    }

    public Set<MessageType> registeredTypes() {
        return Set.copyOf(handlers.keySet());
    }

    public Response dispatch(Request request, ClientSession session) {
        CommandHandler handler = handlers.get(request.type());
        if (handler == null) {
            return Response.error(
                request.requestId(),
                ErrorCode.BAD_REQUEST,
                "Unsupported message type: " + request.type()
            );
        }
        try {
            return Response.ok(request.requestId(), handler.handle(request, session));
        } catch (Exception e) {
            return ExceptionMapper.toResponse(request.requestId(), e);
        }
    }
}
