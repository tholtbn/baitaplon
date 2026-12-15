package com.auction.application.service;

import com.auction.application.exception.AuthenticationException;
import com.auction.application.exception.DuplicateUserException;
import com.auction.application.exception.ForbiddenException;
import com.auction.application.port.BlockListRepository;
import com.auction.application.port.IdGenerator;
import com.auction.application.port.PasswordHasher;
import com.auction.application.port.TokenService;
import com.auction.application.port.UserRepository;
import com.auction.contract.vocab.Role;
import com.auction.domain.model.Guard;
import com.auction.domain.model.user.Bidder;
import com.auction.domain.model.user.Seller;
import com.auction.domain.model.user.User;

public class AuthService {

    /** Kết quả đăng nhập: LoginResponse cần cả token lẫn user. */
    public record LoginResult(String token, User user) {}

    private final UserRepository userRepository;
    private final PasswordHasher passwordHasher;
    private final TokenService tokenService;
    private final BlockListRepository blockList;
    private final IdGenerator idGenerator;

    /** Làm cho "kiểm tra trùng username rồi lưu" thành một bước nguyên tử. */
    private final Object registerLock = new Object();

    public AuthService(
            UserRepository userRepository,
            PasswordHasher passwordHasher,
            TokenService tokenService,
            BlockListRepository blockList,
            IdGenerator idGenerator) {
        this.userRepository = userRepository;
        this.passwordHasher = passwordHasher;
        this.tokenService = tokenService;
        this.blockList = blockList;
        this.idGenerator = idGenerator;
    }

    /** Chính sách: tự đăng ký được BIDDER và SELLER; ADMIN chỉ được tạo sẵn (seed). */
    public User register(String username, String rawPassword, String email, Role role) {
        Guard.requireNotBlank(username, "username");
        Guard.requireNotBlank(rawPassword, "password");
        Guard.requireNotBlank(email, "email");
        username = CredentialRules.username(username);
        email = CredentialRules.email(email);
        CredentialRules.password(rawPassword);

        // Tài khoản mới mặc định là người mua; muốn bán thì chuyển chế độ trong ứng dụng (UserService.switchRole).
        Role requested = role == null ? Role.BIDDER : role;
        if (requested == Role.ADMIN) {
            throw new ForbiddenException("Cannot self-register as admin");
        }

        String passwordHash = passwordHasher.hash(rawPassword);
        String id = idGenerator.newId();

        synchronized (registerLock) {
            if (userRepository.findByUsername(username).isPresent()) {
                throw new DuplicateUserException(username);
            }
            User user = requested == Role.SELLER
                    ? new Seller(id, username, passwordHash, email)
                    : new Bidder(id, username, passwordHash, email);
            userRepository.save(user);
            return user;
        }
    }

    public LoginResult login(String username, String rawPassword) {
        if (username == null || rawPassword == null) {
            throw new AuthenticationException("Invalid username or password");
        }
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new AuthenticationException("Invalid username or password"));

        if (!passwordHasher.matches(rawPassword, user.getPasswordHash())) {
            throw new AuthenticationException("Invalid username or password");
        }
        if (blockList.isBlocked(user.getId())) {
            // protocol.md mục 3: tài khoản bị khóa đăng nhập → FORBIDDEN (khác sai mật khẩu).
            throw new ForbiddenException("Account is blocked");
        }
        return new LoginResult(tokenService.issue(user.getId()), user);
    }

    /** Đổi token thành User; mọi lệnh cần đăng nhập đều đi qua hàm này. */
    public User authenticate(String token) {
        if (token == null || token.isBlank()) {
            throw new AuthenticationException("Missing token");
        }
        String userId = tokenService.userIdOf(token)
                .orElseThrow(() -> new AuthenticationException("Invalid or expired token"));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthenticationException("Invalid or expired token"));

        if (blockList.isBlocked(userId)) {
            tokenService.revoke(token);
            throw new AuthenticationException("Account is blocked");
        }
        return user;
    }

    public void logout(String token) {
        tokenService.revoke(token);
    }
}
