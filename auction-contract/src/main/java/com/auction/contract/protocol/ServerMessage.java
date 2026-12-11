package com.auction.contract.protocol;

/**
 * Mọi dòng server gửi xuống client: hoặc là {@link Response} (trả lời một Request, có requestId),
 * hoặc là {@link ServerEvent} (server chủ động đẩy, có eventType).
 */
public sealed interface ServerMessage permits Response, ServerEvent {}
