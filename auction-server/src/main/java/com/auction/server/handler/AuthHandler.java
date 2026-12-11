package com.auction.server.handler;

import com.auction.server.network.ClientSession;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

public class AuthHandler {
    private final Object authService; // Thay bằng AuthService thật khi tầng application ổn định

    public AuthHandler(Object authService) {
        this.authService = Objects.requireNonNull(authService, "authService must not be null");
    }

    public JsonObject handleLogin(JsonObject req, ClientSession session) {
        String username = requireNonBlankString(req, "username");
        String password = requireNonEmptyString(req, "password");

        // TODO: Gọi AuthService xác thực và cấp token qua TokenService, ví dụ:
        // var authResult = ((AuthService) authService).login(username, password);
        String userId = "user-" + username;
        String token = UUID.randomUUID().toString();
        if (session != null) {
            session.setAuthenticated(userId, token);
        }

        JsonObject data = new JsonObject();
        data.addProperty("userId", userId);
        data.addProperty("username", username);
        data.addProperty("token", token);
        return data;
    }

    public JsonObject handleRegister(JsonObject req, ClientSession session) {
        String username = requireNonBlankString(req, "username");
        String password = requireNonEmptyString(req, "password");
        String role = optionalTrimmedString(req, "role", "BIDDER").toUpperCase(Locale.ROOT);

        // TODO: Gọi AuthService đăng ký tài khoản, ví dụ:
        // var created = ((AuthService) authService).register(username, password, role);

        JsonObject data = new JsonObject();
        data.addProperty("username", username);
        data.addProperty("role", role);
        data.addProperty("registered", true);
        return data;
    }

    private String requireNonBlankString(JsonObject req, String field) {
        String value = requireNonEmptyString(req, field).trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }

    private String requireNonEmptyString(JsonObject req, String field) {
        if (req == null || !req.has(field)) {
            throw new IllegalArgumentException(field + " is required");
        }
        JsonElement el = req.get(field);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        String value = el.getAsString();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(field + " must not be empty");
        }
        return value;
    }

    private String optionalTrimmedString(JsonObject req, String field, String defaultValue) {
        if (req == null || !req.has(field)) {
            return defaultValue;
        }
        JsonElement el = req.get(field);
        if (el == null || el.isJsonNull() || !el.isJsonPrimitive()) {
            return defaultValue;
        }
        String value = el.getAsString().trim();
        return value.isEmpty() ? defaultValue : value;
    }
}
