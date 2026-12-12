package com.vendingmachine.admin.security;

import com.vendingmachine.admin.entity.AdminUser;
import com.vendingmachine.admin.repository.AdminUserRepository;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminAuthInterceptorTest {

    @Mock
    private AdminJwtService adminJwtService;

    @Mock
    private AdminUserRepository adminUserRepository;

    private AdminAuthInterceptor interceptor;

    @BeforeEach
    void setUp() {
        interceptor = new AdminAuthInterceptor(adminJwtService, adminUserRepository);
    }

    @Test
    void preHandle_allowsOptionsPreflightAndLoginEndpoint() {
        MockHttpServletRequest optionsReq = new MockHttpServletRequest("OPTIONS", "/api/v1/admin/reconciliation/orders");
        assertThat(interceptor.preHandle(optionsReq, new MockHttpServletResponse(), new Object())).isTrue();

        MockHttpServletRequest loginReq = new MockHttpServletRequest("POST", "/api/v1/admin/auth/login");
        assertThat(interceptor.preHandle(loginReq, new MockHttpServletResponse(), new Object())).isTrue();

        verifyNoInteractions(adminJwtService, adminUserRepository);
    }

    @Test
    void preHandle_acceptsCookieTokenAndSetsCurrentAdminAttribute() {
        UUID adminId = UUID.randomUUID();
        AdminUser admin = new AdminUser();
        admin.setId(adminId);
        admin.setUsername("opsadmin");
        admin.setTokenVersion(2);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/admin/reconciliation/orders");
        request.setCookies(new Cookie("admin_access_token", "valid-jwt"));

        when(adminJwtService.parseAndValidateToken("valid-jwt"))
                .thenReturn(new AdminJwtService.AdminTokenClaims(adminId, "opsadmin", 2, 9999999999L));
        when(adminUserRepository.findByUsername("opsadmin")).thenReturn(Optional.of(admin));

        boolean allowed = interceptor.preHandle(request, new MockHttpServletResponse(), new Object());

        assertThat(allowed).isTrue();
        assertThat(request.getAttribute(AdminAuthInterceptor.CURRENT_ADMIN_ATTR)).isSameAs(admin);
    }

    @Test
    void preHandle_requiresCsrfHeaderOnMutatingRequests() {
        UUID adminId = UUID.randomUUID();
        AdminUser admin = new AdminUser();
        admin.setId(adminId);
        admin.setUsername("opsadmin");
        admin.setTokenVersion(1);

        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/admin/auth/logout");
        request.addHeader("Authorization", "Bearer valid-jwt");

        when(adminJwtService.parseAndValidateToken("valid-jwt"))
                .thenReturn(new AdminJwtService.AdminTokenClaims(adminId, "opsadmin", 1, 9999999999L));
        when(adminUserRepository.findByUsername("opsadmin")).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> interceptor.preHandle(request, new MockHttpServletResponse(), new Object()))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(ErrorCode.CSRF_HEADER_MISSING);

        request.addHeader("X-Requested-With", "XMLHttpRequest");
        assertThat(interceptor.preHandle(request, new MockHttpServletResponse(), new Object())).isTrue();
    }
}
