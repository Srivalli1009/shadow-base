package com.shadowbase.controller;

import com.shadowbase.dto.CreateEnvironmentRequest;
import com.shadowbase.dto.EnvironmentResponse;
import com.shadowbase.dto.EnvironmentResponse.TableMetadata;
import com.shadowbase.service.MockProductionService;
import com.shadowbase.service.ShadowContainerService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/environments")
public class EnvironmentController {

    private final ShadowContainerService containerService;
    private final MockProductionService mockProductionService;

    public EnvironmentController(ShadowContainerService containerService,
                                 MockProductionService mockProductionService) {
        this.containerService = containerService;
        this.mockProductionService = mockProductionService;
    }

    @GetMapping
    public List<EnvironmentResponse> listEnvironments() {
        return containerService.listEnvironments();
    }

    @GetMapping("/{id}")
    public EnvironmentResponse getEnvironment(@PathVariable Long id) {
        return containerService.getEnvironment(id);
    }

    @PostMapping
    public ResponseEntity<EnvironmentResponse> createEnvironment(@RequestBody(required = false) CreateEnvironmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(containerService.createEnvironment(request));
    }

    @PostMapping("/{id}/start")
    public EnvironmentResponse startEnvironment(@PathVariable Long id) {
        return containerService.startEnvironment(id);
    }

    @PostMapping("/{id}/stop")
    public EnvironmentResponse stopEnvironment(@PathVariable Long id) {
        return containerService.stopEnvironment(id);
    }

    @PostMapping("/{id}/activate")
    public EnvironmentResponse activateEnvironment(@PathVariable Long id) {
        return containerService.activateEnvironment(id);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> destroyEnvironment(@PathVariable Long id) {
        containerService.destroyEnvironment(id);
        return ResponseEntity.ok(Map.of("destroyed", true, "id", id));
    }

    @GetMapping("/capabilities")
    public Map<String, Object> getCapabilities() {
        boolean dockerAvailable = containerService.isDockerAvailable();
        List<TableMetadata> mockProdTables = mockProductionService.inspectTables();
        return Map.of(
                "dockerAvailable", dockerAvailable,
                "mockProdMode", mockProductionService.getMode(),
                "mockProdJdbcUrl", mockProductionService.getEffectiveJdbcUrl(),
                "mockProdTables", mockProdTables
        );
    }
}
