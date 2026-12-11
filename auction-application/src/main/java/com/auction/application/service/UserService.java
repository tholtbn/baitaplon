package com.auction.application.service;

import com.auction.application.exception.NotFoundException;
import com.auction.application.port.BlockListRepository;
import com.auction.application.port.UserRepository;
import com.auction.domain.exception.ValidationException;
import com.auction.domain.model.user.User;

import java.util.List;

public class UserService {

    private final UserRepository userRepository;
    private final BlockListRepository blockList;

    public UserService(UserRepository userRepository, BlockListRepository blockList) {
        this.userRepository = userRepository;
        this.blockList = blockList;
    }

    public List<User> listUsers(User admin) {
        Permissions.requireAdmin(admin);
        return userRepository.findAll();
    }

    public void blockUser(User admin, String userId) {
        Permissions.requireAdmin(admin);
        if (admin.getId().equals(userId)) {
            throw new ValidationException("Admin cannot block their own account");
        }
        findUser(userId);
        blockList.block(userId);
    }

    public void unblockUser(User admin, String userId) {
        Permissions.requireAdmin(admin);
        findUser(userId);
        blockList.unblock(userId);
    }

    public boolean isBlocked(String userId) {
        return blockList.isBlocked(userId);
    }

    private User findUser(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User", userId));
    }
}
