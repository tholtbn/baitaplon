package com.auction.contract.protocol;

import com.auction.contract.json.Json;
import com.auction.contract.vocab.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Mã hóa/giải mã một dòng JSON của giao thức. Client và server cùng dùng lớp này để không bên nào
 * tự nối chuỗi JSON hay tự phân biệt Response/Event theo cách riêng.
 *
 * <p>Quy ước: mỗi message là đúng MỘT dòng; ký tự xuống dòng bên trong chuỗi luôn bị Jackson escape
 * thành {@code \n} nên không phá khung. Người gọi thêm '\n' khi ghi ra socket.
 */
public final class MessageCodec {

    private MessageCodec() {}

    public static String encode(Request request) {
        return write(request);
    }

    public static String encode(ServerMessage message) {
        return write(message);
    }

    /**
     * Giải mã dòng client gửi lên. Đọc {@code requestId} trước để dù {@code type} sai vẫn trả lời
     * được đúng request.
     *
     * @throws ProtocolException BAD_REQUEST nếu dòng quá dài, không phải JSON object, thiếu
     *     requestId/type hoặc type không tồn tại
     */
    public static Request decodeRequest(String line) {
        JsonNode root = readObject(line, null);
        String requestId = text(root.get("requestId"));
        if (requestId == null || requestId.isBlank()) {
            throw new ProtocolException(null, ErrorCode.BAD_REQUEST, "requestId is required");
        }
        String typeName = text(root.get("type"));
        if (typeName == null || typeName.isBlank()) {
            throw new ProtocolException(requestId, ErrorCode.BAD_REQUEST, "type is required");
        }
        MessageType type;
        try {
            type = MessageType.valueOf(typeName);
        } catch (IllegalArgumentException e) {
            throw new ProtocolException(
                    requestId, ErrorCode.BAD_REQUEST, "Unknown message type: " + typeName);
        }
        JsonNode payload = root.get("payload");
        if (payload != null && payload.isNull()) {
            payload = null;
        }
        return new Request(requestId, type, text(root.get("token")), payload);
    }

    /**
     * Giải mã dòng server gửi xuống: có {@code requestId} là Response, có {@code eventType} là
     * ServerEvent.
     */
    public static ServerMessage decodeServerMessage(String line) {
        JsonNode root = readObject(line, null);
        try {
            if (root.has("requestId")) {
                return Json.mapper().treeToValue(root, Response.class);
            }
            if (root.has("eventType")) {
                return Json.mapper().treeToValue(root, ServerEvent.class);
            }
        } catch (JsonProcessingException e) {
            throw new ProtocolException(null, ErrorCode.BAD_REQUEST, "Malformed server message", e);
        }
        throw new ProtocolException(
                null, ErrorCode.BAD_REQUEST, "Message has neither requestId nor eventType");
    }

    private static JsonNode readObject(String line, String requestId) {
        if (line == null || line.isBlank()) {
            throw new ProtocolException(requestId, ErrorCode.BAD_REQUEST, "Empty message");
        }
        if (line.length() > Protocol.MAX_LINE_CHARS) {
            throw new ProtocolException(requestId, ErrorCode.BAD_REQUEST, "Message too large");
        }
        JsonNode root;
        try {
            root = Json.mapper().readTree(line);
        } catch (JsonProcessingException e) {
            throw new ProtocolException(requestId, ErrorCode.BAD_REQUEST, "Malformed JSON", e);
        }
        if (root == null || !root.isObject()) {
            throw new ProtocolException(
                    requestId, ErrorCode.BAD_REQUEST, "Message must be a JSON object");
        }
        return root;
    }

    private static String text(JsonNode node) {
        return node != null && node.isTextual() ? node.asText() : null;
    }

    private static String write(Object value) {
        try {
            String line = Json.mapper().writeValueAsString(value);
            if (line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) {
                throw new IllegalStateException("Encoded message must be a single line");
            }
            return line;
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Cannot encode message", e);
        }
    }
}
