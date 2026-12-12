package com.vendingmachine.admin.config;

import com.vendingmachine.admin.repository.AdminUserRepository;
import com.vendingmachine.admin.security.AdminAuthInterceptor;
import com.vendingmachine.admin.security.AdminJwtService;
import com.vendingmachine.admin.security.AdminSecurityHeadersFilter;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AdminSecurityConfig {

    @Bean
    public AdminAuthInterceptor adminAuthInterceptor(AdminJwtService adminJwtService, AdminUserRepository adminUserRepository) {
        return new AdminAuthInterceptor(adminJwtService, adminUserRepository);
    }

    @Bean
    public FilterRegistrationBean<AdminSecurityHeadersFilter> adminSecurityHeadersFilter() {
        FilterRegistrationBean<AdminSecurityHeadersFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(new AdminSecurityHeadersFilter());
        registration.addUrlPatterns("/api/v1/admin/*");
        registration.setOrder(1);
        return registration;
    }
}
