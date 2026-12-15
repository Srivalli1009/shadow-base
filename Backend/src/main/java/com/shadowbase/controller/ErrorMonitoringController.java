package com.shadowbase.controller;

import com.shadowbase.model.ReplayErrorRecord;
import com.shadowbase.model.enums.ErrorCategory;
import com.shadowbase.service.ErrorMonitoringService;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/errors")
public class ErrorMonitoringController {

    private final ErrorMonitoringService errorMonitoringService;

    public ErrorMonitoringController(ErrorMonitoringService errorMonitoringService) {
        this.errorMonitoringService = errorMonitoringService;
    }

    @GetMapping
    public List<ReplayErrorRecord> listErrors(@RequestParam(required = false) ErrorCategory category,
                                              @RequestParam(required = false) String sourceType) {
        return errorMonitoringService.getFilteredErrors(category, sourceType);
    }

    @GetMapping("/summary")
    public Map<String, Long> getSummary() {
        return errorMonitoringService.getErrorCountsByCategory();
    }

    @DeleteMapping
    public Map<String, Object> clearErrors() {
        errorMonitoringService.clearErrors();
        return Map.of("cleared", true);
    }
}
