package com.vendingmachine.admin.security;

import com.vendingmachine.admin.entity.AdminUser;
import com.vendingmachine.admin.repository.AdminUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

    @Mock
    private AdminUserRepository adminUserRepository;

    @Mock
    private AdminPasswordService adminPasswordService;

    @Test
    void run_trimsUsernameBeforeLookupAndSave() {
        AdminBootstrapRunner runner = new AdminBootstrapRunner(adminUserRepository, adminPasswordService);
        ReflectionTestUtils.setField(runner, "bootstrapUsername", "  opsadmin  ");
        ReflectionTestUtils.setField(runner, "bootstrapPassword", "StrongPass@2026");

        when(adminUserRepository.findByUsername("opsadmin")).thenReturn(Optional.empty());
        when(adminPasswordService.hashPassword("StrongPass@2026")).thenReturn("$2a$10$hashed");

        runner.run(new DefaultApplicationArguments());

        verify(adminUserRepository).findByUsername("opsadmin");
        ArgumentCaptor<AdminUser> savedCaptor = ArgumentCaptor.forClass(AdminUser.class);
        verify(adminUserRepository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getUsername()).isEqualTo("opsadmin");
        assertThat(savedCaptor.getValue().getTokenVersion()).isEqualTo(1);
    }

    @Test
    void run_skipsBootstrapWhenPasswordIsTooShort() {
        AdminBootstrapRunner runner = new AdminBootstrapRunner(adminUserRepository, adminPasswordService);
        ReflectionTestUtils.setField(runner, "bootstrapUsername", "opsadmin");
        ReflectionTestUtils.setField(runner, "bootstrapPassword", "short");

        runner.run(new DefaultApplicationArguments());

        verify(adminUserRepository, never()).save(any());
    }

    @Test
    void run_preservesExistingAdminWithoutOverwriting() {
        AdminBootstrapRunner runner = new AdminBootstrapRunner(adminUserRepository, adminPasswordService);
        ReflectionTestUtils.setField(runner, "bootstrapUsername", "opsadmin");
        ReflectionTestUtils.setField(runner, "bootstrapPassword", "StrongPass@2026");

        when(adminUserRepository.findByUsername("opsadmin")).thenReturn(Optional.of(new AdminUser()));

        runner.run(new DefaultApplicationArguments());

        verify(adminUserRepository, never()).save(any());
    }
}
