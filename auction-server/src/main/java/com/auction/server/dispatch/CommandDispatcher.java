package com.auction.server.dispatch;

import com.auction.server.network.ClientSession;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class CommandDispatcher {

    public enum MessageType {
        LOGIN,
        REGISTER,
        LIST_AUCTIONS,
        GET_AUCTION,
        CREATE_ITEM,
        PLACE_BID,
        SUBSCRIBE,
        UNSUBSCRIBE
    }

    private final Map<String, CommandHandler> handlers = new ConcurrentHashMap<>();

    public void register(String messageType, CommandHandler handler) {
        if (messageType != null && !messageType.isBlank() && handler != null) {
            handlers.put(normalizeType(messageType), handler);
        }
    }

    public void register(MessageType messageType, CommandHandler handler) {
        if (messageType != null && handler != null) {
            handlers.put(messageType.name(), handler);
        }
    }

    public void dispatch(String messageType, String requestJson, ClientSession session) {
        if (session == null) {
            return;
        }
        String key = messageType != null ? normalizeType(messageType) : "";
        CommandHandler handler = handlers.get(key);
        if (handler != null) {
            handler.handle(requestJson, session);
        } else {
            session.sendResponse("{\"status\":\"ERROR\",\"message\":\"Unknown command type\"}");
        }
    }

    private String normalizeType(String type) {
        return type.trim().toUpperCase(Locale.ROOT);
    }
}
