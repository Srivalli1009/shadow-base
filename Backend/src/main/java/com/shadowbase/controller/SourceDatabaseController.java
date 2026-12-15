package com.shadowbase.controller;

import com.shadowbase.service.SourceDatabaseService;
import com.shadowbase.service.SourceDatabaseService.SourceDatabaseDetail;
import com.shadowbase.service.SourceDatabaseService.SourceDatabaseSummary;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/source-databases")
public class SourceDatabaseController {

    private final SourceDatabaseService sourceDatabaseService;

    public SourceDatabaseController(SourceDatabaseService sourceDatabaseService) {
        this.sourceDatabaseService = sourceDatabaseService;
    }

    @GetMapping
    public List<SourceDatabaseSummary> listSourceDatabases() {
        return sourceDatabaseService.listSourceDatabases();
    }

    @GetMapping("/details")
    public List<SourceDatabaseDetail> listAllSourceDatabaseDetails() {
        return sourceDatabaseService.getAllSourceDatabaseDetails();
    }

    @GetMapping("/{key}")
    public SourceDatabaseDetail getSourceDatabase(@PathVariable String key) {
        return sourceDatabaseService.getSourceDatabaseDetail(key);
    }
}
