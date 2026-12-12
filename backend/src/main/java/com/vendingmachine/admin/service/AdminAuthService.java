package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.AdminLoginRequestDto;
import com.vendingmachine.admin.dto.AdminLoginResponseDto;
import com.vendingmachine.admin.entity.AdminUser;
import com.vendingmachine.admin.repository.AdminUserRepository;
import com.vendingmachine.admin.security.AdminJwtService;
import com.vendingmachine.admin.security.AdminLoginRateLimiter;
import com.vendingmachine.admin.security.AdminPasswordService;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AdminAuthService {

    private static final Logger log = LoggerFactory.getLogger(AdminAuthService.class);

    private final AdminUserRepository adminUserRepository;
    private final AdminPasswordService adminPasswordService;
    private final AdminJwtService adminJwtService;
    private final AdminLoginRateLimiter rateLimiter;
    private final long expirationSeconds;

    public AdminAuthService(
            AdminUserRepository adminUserRepository,
            AdminPasswordService adminPasswordService,
            AdminJwtService adminJwtService,
            long expirationSeconds) {
        this(adminUserRepository, adminPasswordService, adminJwtService, new AdminLoginRateLimiter(), expirationSeconds);
    }

    @Autowired
    public AdminAuthService(
            AdminUserRepository adminUserRepository,
            AdminPasswordService adminPasswordService,
            AdminJwtService adminJwtService,
            AdminLoginRateLimiter rateLimiter,
            @Value("${app.admin.jwt.expiration-seconds:28800}") long expirationSeconds) {
        this.adminUserRepository = adminUserRepository;
        this.adminPasswordService = adminPasswordService;
        this.adminJwtService = adminJwtService;
        this.rateLimiter = rateLimiter != null ? rateLimiter : new AdminLoginRateLimiter();
        this.expirationSeconds = expirationSeconds;
    }

    @Transactional(readOnly = true)
    public AdminLoginResponseDto login(AdminLoginRequestDto request) {
        return login(request, "unknown");
    }

    @Transactional(readOnly = true)
    public AdminLoginResponseDto login(AdminLoginRequestDto request, String clientIp) {
        if (request == null || request.getUsername() == null || request.getPassword() == null) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Dữ liệu đăng nhập không hợp lệ.", HttpStatus.BAD_REQUEST);
        }

        String username = request.getUsername().trim();
        if (username.isEmpty()) {
            throw new BusinessException(ErrorCode.VALIDATION_ERROR, "Dữ liệu đăng nhập không hợp lệ.", HttpStatus.BAD_REQUEST);
        }
        if (rateLimiter.isBlocked(username, clientIp)) {
            long remainingSeconds = rateLimiter.getRemainingLockoutSeconds(username, clientIp);
            log.warn("Login blocked by rate limiter for user {} from IP {} ({}s remaining)", username, clientIp, remainingSeconds);
            throw new BusinessException(
                    "TOO_MANY_LOGIN_ATTEMPTS",
                    "Tài khoản tạm thời bị khóa do đăng nhập sai quá nhiều lần. Vui lòng thử lại sau " + remainingSeconds + " giây.",
                    HttpStatus.TOO_MANY_REQUESTS
            );
        }

        AdminUser user = adminUserRepository.findByUsername(username)
                .orElseThrow(() -> {
                    rateLimiter.recordFailure(username, clientIp);
                    log.warn("Login failed: Username {} not found", username);
                    return new BusinessException(ErrorCode.UNAUTHORIZED, "Tên đăng nhập hoặc mật khẩu không chính xác.", HttpStatus.UNAUTHORIZED);
                });

        boolean passwordMatch = adminPasswordService.verifyPassword(request.getPassword(), user.getPasswordHash());
        if (!passwordMatch) {
            rateLimiter.recordFailure(username, clientIp);
            log.warn("Login failed: Incorrect password for user {}", username);
            throw new BusinessException(ErrorCode.UNAUTHORIZED, "Tên đăng nhập hoặc mật khẩu không chính xác.", HttpStatus.UNAUTHORIZED);
        }

        rateLimiter.recordSuccess(username, clientIp);
        String token = adminJwtService.generateToken(user.getId(), user.getUsername(), user.getTokenVersion());
        log.info("Admin {} logged in successfully", user.getUsername());

        return new AdminLoginResponseDto(user.getUsername(), token, expirationSeconds, "Đăng nhập thành công.");
    }

    /**
     * Increments the admin's tokenVersion so previously issued JWTs are rejected immediately.
     */
    @Transactional
    public void revokeSession(AdminUser actor) {
        if (actor == null || actor.getId() == null) {
            return;
        }
        adminUserRepository.findById(actor.getId()).ifPresent(user -> {
            int currentVersion = user.getTokenVersion() != null ? user.getTokenVersion() : 1;
            user.setTokenVersion(currentVersion + 1);
            user.setUpdatedAt(Instant.now());
            adminUserRepository.save(user);
            log.info("Revoked active session tokens for admin {} (new tokenVersion={})",
                    user.getUsername(), user.getTokenVersion());
        });
    }
}
