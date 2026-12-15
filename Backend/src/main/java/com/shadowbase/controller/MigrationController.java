package com.shadowbase.controller;

import com.shadowbase.dto.ExecuteMigrationRequest;
import com.shadowbase.model.MigrationExecution;
import com.shadowbase.service.MigrationService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/migrations")
public class MigrationController {

    private final MigrationService migrationService;

    public MigrationController(MigrationService migrationService) {
        this.migrationService = migrationService;
    }

    @PostMapping("/execute")
    public MigrationExecution executeMigration(@Valid @RequestBody ExecuteMigrationRequest request) {
        return migrationService.executeMigration(request);
    }

    @GetMapping("/history")
    public List<MigrationExecution> getHistory(@RequestParam(required = false) Long environmentId) {
        return migrationService.getMigrationHistory(environmentId);
    }
}
