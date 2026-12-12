package com.auction.client.network;

import com.auction.contract.vocab.ErrorCode;

public class ServerException extends RuntimeException {
    private final ErrorCode code;

    public ServerException(ErrorCode code, String message) {
        super(message);
        this.code = code != null ? code : ErrorCode.INTERNAL;
    }

    public ErrorCode code() {
        return code;
    }
}