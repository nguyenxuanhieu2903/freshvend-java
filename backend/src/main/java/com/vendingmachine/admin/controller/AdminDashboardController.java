package com.vendingmachine.admin.controller;

import com.vendingmachine.admin.dto.AdminDashboardSummaryDto;
import com.vendingmachine.admin.service.AdminDashboardSummaryService;
import com.vendingmachine.common.ApiResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
public class AdminDashboardController {

    private final AdminDashboardSummaryService adminDashboardSummaryService;

    public AdminDashboardController(AdminDashboardSummaryService adminDashboardSummaryService) {
        this.adminDashboardSummaryService = adminDashboardSummaryService;
    }

    @GetMapping("/summary")
    public ResponseEntity<ApiResponse<AdminDashboardSummaryDto>> getSummary(
            @RequestParam(name = "machineId", required = false) String machineId,
            @RequestParam(name = "lowStockThreshold", required = false) Integer lowStockThreshold) {
        AdminDashboardSummaryDto summary = adminDashboardSummaryService.getDashboardSummary(machineId, lowStockThreshold);
        return ResponseEntity.ok(ApiResponse.of(summary));
    }
}
