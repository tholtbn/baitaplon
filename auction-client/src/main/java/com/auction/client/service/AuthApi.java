package com.auction.client.service;

import com.auction.client.model.SessionContext;
import com.auction.client.network.ServerConnection;
import com.auction.contract.dto.UserDto;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.request.LoginRequest;
import com.auction.contract.request.RegisterRequest;
import com.auction.contract.request.SwitchRoleRequest;
import com.auction.contract.response.LoginResponse;
import com.auction.contract.vocab.Role;
import java.util.concurrent.CompletableFuture;

public class AuthApi {
    private final ServerConnection conn = ServerConnection.getInstance();

    public CompletableFuture<LoginResponse> login(String username, String password) {
        return conn.call(MessageType.LOGIN, new LoginRequest(username, password), LoginResponse.class)
                .thenApply(res -> {
                    SessionContext.setSession(res.token(), res.user());
                    return res;
                });
    }

    public CompletableFuture<UserDto> register(String username, String password, String email, Role role) {
        return conn.call(MessageType.REGISTER,
                new RegisterRequest(username, password, email, role), UserDto.class);
    }

    /**
     * Chuyển chế độ mua (BIDDER) / bán (SELLER). Token giữ nguyên; cập nhật lại thông tin người dùng
     * trong phiên để màn hình biết vai trò mới.
     */
    public CompletableFuture<UserDto> switchRole(Role role) {
        return conn.call(MessageType.SWITCH_ROLE, new SwitchRoleRequest(role), UserDto.class)
                .thenApply(user -> {
                    SessionContext.setSession(SessionContext.token(), user);
                    return user;
                });
    }

    public CompletableFuture<Void> logout() {
        return conn.call(MessageType.LOGOUT, null, Void.class)
                .whenComplete((r, ex) -> SessionContext.clear());
    }
}