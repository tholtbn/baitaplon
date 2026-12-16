package com.auction.client.service;

import com.auction.client.network.ServerConnection;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.request.UserIdRequest;
import com.auction.contract.response.UserListResponse;
import java.util.concurrent.CompletableFuture;

public class AdminApi {
    private final ServerConnection conn = ServerConnection.getInstance();

    public CompletableFuture<UserListResponse> listUsers() {
        return conn.call(MessageType.LIST_USERS, null, UserListResponse.class);
    }

    public CompletableFuture<Void> blockUser(String userId) {
        return conn.call(MessageType.BLOCK_USER, new UserIdRequest(userId), Void.class);
    }

    public CompletableFuture<Void> unblockUser(String userId) {
        return conn.call(MessageType.UNBLOCK_USER, new UserIdRequest(userId), Void.class);
    }
}