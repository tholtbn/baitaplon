package com.auction.server.handler;

import com.auction.application.mapper.DtoMapper;
import com.auction.application.service.AuthService;
import com.auction.application.service.UserService;
import com.auction.contract.protocol.MessageType;
import com.auction.contract.protocol.Request;
import com.auction.contract.request.UserIdRequest;
import com.auction.contract.response.UserListResponse;
import com.auction.domain.model.user.User;
import com.auction.server.dispatch.CommandDispatcher;
import com.auction.server.network.ClientSession;

/** LIST_USERS, BLOCK_USER, UNBLOCK_USER (chỉ Admin; quyền do UserService kiểm tra). */
public class AdminHandler extends HandlerSupport {

    private final UserService userService;

    public AdminHandler(AuthService authService, UserService userService) {
        super(authService);
        this.userService = userService;
    }

    public void registerTo(CommandDispatcher dispatcher) {
        dispatcher.register(MessageType.LIST_USERS, this::listUsers);
        dispatcher.register(MessageType.BLOCK_USER, this::block);
        dispatcher.register(MessageType.UNBLOCK_USER, this::unblock);
    }

    Object listUsers(Request request, ClientSession session) {
        User admin = currentUser(request, session);
        return new UserListResponse(
            userService
                .listUsers(admin)
                .stream()
                .map(u -> DtoMapper.toUserDto(u, userService.isBlocked(u.getId())))
                .toList()
        );
    }

    Object block(Request request, ClientSession session) {
        User admin = currentUser(request, session);
        userService.blockUser(admin, userId(request));
        return null;
    }

    Object unblock(Request request, ClientSession session) {
        User admin = currentUser(request, session);
        userService.unblockUser(admin, userId(request));
        return null;
    }

    private static String userId(Request request) {
        return required(request, payload(request, UserIdRequest.class).userId(), "userId");
    }
}
