package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.ReconciliationAuditLogFilterDto;
import com.vendingmachine.admin.dto.ReconciliationAuditLogSummaryDto;
import com.vendingmachine.admin.entity.AdminUser;
import com.vendingmachine.admin.entity.ReconciliationAuditLog;
import com.vendingmachine.admin.repository.ReconciliationAuditLogRepository;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.order.entity.Order;
import com.vendingmachine.order.entity.OrderStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReconciliationAuditLogQueryServiceTest {

    @Mock
    private ReconciliationAuditLogRepository repository;

    @InjectMocks
    private ReconciliationAuditLogQueryService service;

    @Test
    void searchAuditLogs_filtersByAdminAndTimeRange() {
        Instant t1 = Instant.parse("2026-12-10T08:00:00Z");
        Instant t2 = Instant.parse("2026-12-11T08:00:00Z");

        ReconciliationAuditLog log1 = buildLog("admin1", "REFUND", t1);
        ReconciliationAuditLog log2 = buildLog("admin2", "REFUND", t2);

        when(repository.findByActionOrderByCreatedAtDesc("REFUND")).thenReturn(List.of(log2, log1));

        List<ReconciliationAuditLogSummaryDto> result = service.searchAuditLogs(
                new ReconciliationAuditLogFilterDto("admin1", "refund", t1.minusSeconds(60), t1.plusSeconds(60))
        );

        assertThat(result).hasSize(1);
        assertThat(result.get(0).adminUsername()).isEqualTo("admin1");
        assertThat(result.get(0).action()).isEqualTo("REFUND");
    }

    @Test
    void searchAuditLogs_rejectsInvalidDateRange() {
        Instant from = Instant.parse("2026-12-12T00:00:00Z");
        Instant to = Instant.parse("2026-12-11T00:00:00Z");

        assertThatThrownBy(() -> service.searchAuditLogs(new ReconciliationAuditLogFilterDto(null, null, from, to)))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void countByAction_groupsCountsCorrectly() {
        ReconciliationAuditLog log1 = buildLog("admin1", "REFUND", Instant.parse("2026-12-10T08:00:00Z"));
        ReconciliationAuditLog log2 = buildLog("admin1", "MARK_COMPLETED", Instant.parse("2026-12-10T09:00:00Z"));
        ReconciliationAuditLog log3 = buildLog("admin2", "REFUND", Instant.parse("2026-12-10T10:00:00Z"));

        when(repository.findAllByOrderByCreatedAtDesc()).thenReturn(List.of(log3, log2, log1));

        Map<String, Long> counts = service.countByAction(ReconciliationAuditLogFilterDto.empty());
        assertThat(counts).containsEntry("REFUND", 2L).containsEntry("MARK_COMPLETED", 1L);
    }

    private ReconciliationAuditLog buildLog(String username, String action, Instant createdAt) {
        AdminUser admin = new AdminUser();
        admin.setId(UUID.randomUUID());
        admin.setUsername(username);

        Order order = new Order();
        order.setId(UUID.randomUUID());
        order.setPublicOrderCode("VM001-20261210-ABCD");

        ReconciliationAuditLog log = new ReconciliationAuditLog();
        log.setId(UUID.randomUUID());
        log.setAdminUser(admin);
        log.setOrder(order);
        log.setAction(action);
        log.setPreviousStatus(OrderStatus.NEEDS_RECONCILIATION);
        log.setNewStatus(OrderStatus.COMPLETED);
        log.setReason("Verified manually");
        log.setCreatedAt(createdAt);
        return log;
    }
}
