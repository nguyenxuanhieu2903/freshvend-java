package com.vendingmachine.admin.controller;

import com.vendingmachine.admin.dto.AdminLoginRequestDto;
import com.vendingmachine.admin.dto.AdminLoginResponseDto;
import com.vendingmachine.admin.service.AdminAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/auth")
public class AdminAuthController {

    private final AdminAuthService adminAuthService;

    @Value("${app.admin.cookie.secure:false}")
    private boolean cookieSecure;

    public AdminAuthController(AdminAuthService adminAuthService) {
        this.adminAuthService = adminAuthService;
    }

    @PostMapping("/login")
    public ResponseEntity<AdminLoginResponseDto> login(
            @Valid @RequestBody AdminLoginRequestDto request,
            HttpServletRequest httpRequest,
            HttpServletResponse response) {
        String clientIp = resolveClientIp(httpRequest);
        AdminLoginResponseDto dto = adminAuthService.login(request, clientIp);

        ResponseCookie cookie = ResponseCookie.from("admin_access_token", dto.getToken())
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/api/v1")
                .maxAge(dto.getExpiresInSeconds())
                .sameSite("Lax")
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
        return ResponseEntity.ok(dto);
    }

    @PostMapping("/logout")
    public ResponseEntity<java.util.Map<String, String>> logout(HttpServletResponse response) {
        ResponseCookie expiredCookie = ResponseCookie.from("admin_access_token", "")
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/api/v1")
                .maxAge(0)
                .sameSite("Lax")
                .build();

        response.addHeader(HttpHeaders.SET_COOKIE, expiredCookie.toString());
        return ResponseEntity.ok(java.util.Map.of("message", "Đăng xuất thành công."));
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "unknown";
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int commaIdx = forwarded.indexOf(',');
            return (commaIdx > 0 ? forwarded.substring(0, commaIdx) : forwarded).trim();
        }
        return request.getRemoteAddr() != null ? request.getRemoteAddr() : "unknown";
    }
}
