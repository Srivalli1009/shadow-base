package com.shadowbase.controller;

import com.shadowbase.dto.DashboardStatsResponse;
import com.shadowbase.model.ActionLog;
import com.shadowbase.service.ActionLogService;
import com.shadowbase.service.DashboardService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;
    private final ActionLogService actionLogService;

    public DashboardController(DashboardService dashboardService, ActionLogService actionLogService) {
        this.dashboardService = dashboardService;
        this.actionLogService = actionLogService;
    }

    @GetMapping("/stats")
    public DashboardStatsResponse getStats() {
        return dashboardService.getDashboardStats();
    }

    @GetMapping("/actions")
    public List<ActionLog> getActions() {
        return actionLogService.getRecentActions();
    }

    @DeleteMapping("/actions")
    public Map<String, Object> clearActions() {
        actionLogService.clearActions();
        return Map.of("cleared", true);
    }
}
