package com.auction.server.handler;

import com.auction.application.mapper.DtoMapper;
import com.auction.application.service.AuthService;
import com.auction.application.service.AutoBidService;
import com.auction.application.service.UserService;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.request.LoginRequest;
import com.auction.contract.request.RegisterRequest;
import com.auction.contract.request.SwitchRoleRequest;
import com.auction.contract.response.LoginResponse;
import com.auction.contract.response.PongResponse;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.user.User;
import com.auction.server.dispatch.CommandDispatcher;
import com.auction.server.network.ClientSession;
import com.auction.server.network.SessionRegistry;
import java.time.Clock;

/** REGISTER, LOGIN, LOGOUT, SWITCH_ROLE (chuyển chế độ mua/bán), PING. */
public class AuthHandler extends HandlerSupport {

    private final UserService userService;
    private final AutoBidService autoBidService;
    private final SessionRegistry registry;
    private final Clock clock;

    public AuthHandler(AuthService authService, UserService userService,
                       AutoBidService autoBidService, SessionRegistry registry, Clock clock) {
        super(authService);
        this.userService = userService;
        this.autoBidService = autoBidService;
        this.registry = registry;
        this.clock = clock;
    }

    public void registerTo(CommandDispatcher dispatcher) {
        dispatcher.register(MessageType.REGISTER, this::register);
        dispatcher.register(MessageType.LOGIN, this::login);
        dispatcher.register(MessageType.LOGOUT, this::logout);
        dispatcher.register(MessageType.SWITCH_ROLE, this::switchRole);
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

    /**
     * Token vẫn giữ nguyên (gắn với id tài khoản), client chỉ cần cập nhật thông tin người dùng.
     * Chuyển sang chế độ bán thì tắt các auto-bid đang chạy.
     */
    Object switchRole(Request request, ClientSession session) {
        SwitchRoleRequest r = payload(request, SwitchRoleRequest.class);
        User switched = userService.switchRole(
            currentUser(request, session),
            required(request, r.role(), "role")
        );
        if (switched.getRole() == Role.SELLER) {
            autoBidService.removeAllAutoBids(switched.getId());
        }
        return DtoMapper.toUserDto(switched);
    }
}
