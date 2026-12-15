package com.auction.application.service;

import com.auction.application.exception.AuthenticationException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.exception.NotFoundException;
import com.auction.application.port.BlockListRepository;
import com.auction.application.port.UserRepository;
import com.auction.domain.exception.ValidationException;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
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

    /**
     * Chuyển tài khoản giữa chế độ mua (Bidder) và bán (Seller) ngay trong ứng dụng, không phải đăng
     * ký tài khoản khác. Tài khoản giữ nguyên id, tên, mật khẩu, email; chỉ đổi lớp con.
     *
     * <p>An toàn với dữ liệu cũ: sản phẩm và phiên vẫn gắn với id người bán; bid và auto-bid gắn với
     * id người mua. Domain đã chặn người bán đặt giá phiên của chính mình, kể cả sau khi đổi chế độ.
     *
     * @return tài khoản sau khi chuyển (cùng đối tượng nếu đã ở chế độ đó)
     */
    public User switchRole(User user, Role target) {
        if (user == null) {
            throw new AuthenticationException("Authentication required");
        }
        if (user.getRole() == Role.ADMIN) {
            throw new ForbiddenException("Admin account cannot switch to buyer/seller mode");
        }
        if (target != Role.BIDDER && target != Role.SELLER) {
            throw new ValidationException("Target role must be BIDDER or SELLER");
        }
        if (user.getRole() == target) {
            return user;
        }
        User switched = target == Role.SELLER
                ? new Seller(user.getId(), user.getUsername(), user.getPasswordHash(), user.getEmail())
                : new Bidder(user.getId(), user.getUsername(), user.getPasswordHash(), user.getEmail());
        userRepository.save(switched);
        return switched;
    }

    public boolean isBlocked(String userId) {
        return blockList.isBlocked(userId);
    }

    private User findUser(String userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User", userId));
    }
}
