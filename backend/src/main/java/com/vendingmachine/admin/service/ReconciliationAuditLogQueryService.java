package com.vendingmachine.admin.service;

import com.vendingmachine.admin.dto.ReconciliationAuditLogFilterDto;
import com.vendingmachine.admin.dto.ReconciliationAuditLogSummaryDto;
import com.vendingmachine.admin.entity.ReconciliationAuditLog;
import com.vendingmachine.admin.repository.ReconciliationAuditLogRepository;
import com.vendingmachine.common.exception.BusinessException;
import com.vendingmachine.common.exception.ErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class ReconciliationAuditLogQueryService {

    private final ReconciliationAuditLogRepository auditLogRepository;

    public ReconciliationAuditLogQueryService(ReconciliationAuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    public List<ReconciliationAuditLogSummaryDto> searchAuditLogs(ReconciliationAuditLogFilterDto filter) {
        ReconciliationAuditLogFilterDto effective = filter != null ? filter : ReconciliationAuditLogFilterDto.empty();
        validateRange(effective.from(), effective.to());

        String normalizedAdmin = normalize(effective.adminUsername());
        String normalizedAction = normalize(effective.action());

        List<ReconciliationAuditLog> source = normalizedAction != null
                ? auditLogRepository.findByActionOrderByCreatedAtDesc(normalizedAction.toUpperCase(Locale.ROOT))
                : auditLogRepository.findAllByOrderByCreatedAtDesc();

        return source.stream()
                .filter(log -> matchesAdmin(log, normalizedAdmin))
                .filter(log -> matchesTimeRange(log.getCreatedAt(), effective.from(), effective.to()))
                .map(ReconciliationAuditLogSummaryDto::fromEntity)
                .toList();
    }

    public Map<String, Long> countByAction(ReconciliationAuditLogFilterDto filter) {
        return searchAuditLogs(filter).stream()
                .collect(Collectors.groupingBy(
                        dto -> dto.action() != null ? dto.action() : "UNKNOWN",
                        Collectors.counting()
                ));
    }

    private void validateRange(Instant from, Instant to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BusinessException(
                    ErrorCode.VALIDATION_ERROR,
                    "Thời gian bắt đầu không được lớn hơn thời gian kết thúc.",
                    HttpStatus.BAD_REQUEST
            );
        }
    }

    private boolean matchesAdmin(ReconciliationAuditLog log, String normalizedAdmin) {
        if (normalizedAdmin == null) {
            return true;
        }
        String username = log.getAdminUser() != null ? log.getAdminUser().getUsername() : null;
        return username != null && username.trim().toLowerCase(Locale.ROOT).equals(normalizedAdmin);
    }

    private boolean matchesTimeRange(Instant createdAt, Instant from, Instant to) {
        if (createdAt == null) {
            return from == null && to == null;
        }
        if (from != null && createdAt.isBefore(from)) {
            return false;
        }
        if (to != null && createdAt.isAfter(to)) {
            return false;
        }
        return true;
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
