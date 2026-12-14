package com.auction.server.handler;

import com.auction.application.mapper.DtoMapper;
import com.auction.application.service.AuthService;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.request.LoginRequest;
import com.auction.contract.request.RegisterRequest;
import com.auction.contract.response.LoginResponse;
import com.auction.contract.response.PongResponse;
import com.auction.server.dispatch.CommandDispatcher;
import com.auction.server.network.ClientSession;
import com.auction.server.network.SessionRegistry;
import java.time.Clock;

/** REGISTER, LOGIN, LOGOUT, PING. */
public class AuthHandler extends HandlerSupport {

    private final SessionRegistry registry;
    private final Clock clock;

    public AuthHandler(AuthService authService, SessionRegistry registry, Clock clock) {
        super(authService);
        this.registry = registry;
        this.clock = clock;
    }

    public void registerTo(CommandDispatcher dispatcher) {
        dispatcher.register(MessageType.REGISTER, this::register);
        dispatcher.register(MessageType.LOGIN, this::login);
        dispatcher.register(MessageType.LOGOUT, this::logout);
        dispatcher.register(MessageType.PING, (request, session) ->
            new PongResponse(clock.instant())
        );
    }

    Object register(Request request, ClientSession session) {
        RegisterRequest r = payload(request, RegisterRequest.class);
        return DtoMapper.toUserDto(
            authService.register(r.username(), r.password(), r.email(), r.role())
        );
    }

    Object login(Request request, ClientSession session) {
        LoginRequest r = payload(request, LoginRequest.class);
        AuthService.LoginResult result = authService.login(r.username(), r.password());
        session.setUserId(result.user().getId());
        return new LoginResponse(result.token(), DtoMapper.toUserDto(result.user()));
    }

    Object logout(Request request, ClientSession session) {
        authService.logout(request.token());
        registry.unsubscribeAll(session);
        session.setUserId(null);
        return null;
    }
}
