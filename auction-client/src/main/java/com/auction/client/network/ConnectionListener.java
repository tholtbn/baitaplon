package com.auction.client.network;

public interface ConnectionListener {
    void onDisconnected(String reason);
    void onReconnected();
}