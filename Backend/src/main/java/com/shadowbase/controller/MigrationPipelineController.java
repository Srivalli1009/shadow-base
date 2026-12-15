package com.shadowbase.controller;

import com.shadowbase.model.MigrationRun;
import com.shadowbase.service.MigrationPipelineService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/pipeline")
public class MigrationPipelineController {

    private final MigrationPipelineService pipelineService;

    public MigrationPipelineController(MigrationPipelineService pipelineService) {
        this.pipelineService = pipelineService;
    }

    @GetMapping("/runs")
    public List<MigrationRun> listRuns() {
        return pipelineService.listRuns();
    }

    @GetMapping("/runs/{runId}")
    public Map<String, Object> getRun(@PathVariable Long runId) {
        return pipelineService.getRunState(runId);
    }

    @PostMapping("/step1-analyze")
    public ResponseEntity<Map<String, Object>> step1Analyze(@RequestBody Map<String, String> body) {
        String sourceDbKey = body.getOrDefault("sourceDbKey", "ecommerce_db");
        String customSql = body.get("proposedMigrationSql");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(pipelineService.startAndAnalyze(sourceDbKey, customSql));
    }

    @PostMapping("/runs/{runId}/step2-create-shadow")
    public Map<String, Object> step2CreateShadow(@PathVariable Long runId,
                                                   @RequestBody(required = false) Map<String, Object> body) {
        String updatedSql = body != null && body.get("updatedMigrationSql") != null
                ? body.get("updatedMigrationSql").toString()
                : null;
        Boolean forceEmbedded = body != null && body.get("forceEmbeddedFallback") instanceof Boolean b ? b : null;
        return pipelineService.createShadowDatabase(runId, updatedSql, forceEmbedded);
    }

    @PostMapping("/runs/{runId}/step3-migrate-data")
    public Map<String, Object> step3MigrateData(@PathVariable Long runId,
                                                @RequestBody(required = false) Map<String, Integer> body) {
        Integer batchSize = body != null ? body.get("batchSize") : 2;
        return pipelineService.migrateDataInBatches(runId, batchSize);
    }

    @PostMapping("/runs/{runId}/step4-sync-cdc")
    public Map<String, Object> step4SyncCdc(@PathVariable Long runId,
                                            @RequestBody(required = false) Map<String, Object> body) {
        Integer count = body != null && body.get("count") instanceof Number n ? n.intValue() : 3;
        String op = body != null && body.get("operation") != null ? body.get("operation").toString() : "AUTO";
        return pipelineService.synchronizeCdc(runId, count, op);
    }

    @PostMapping("/runs/{runId}/step5-validate")
    public Map<String, Object> step5Validate(@PathVariable Long runId) {
        return pipelineService.validateData(runId);
    }

    @PostMapping("/runs/{runId}/step6-compatibility")
    public Map<String, Object> step6Compatibility(@PathVariable Long runId) {
        return pipelineService.testApplicationCompatibility(runId);
    }

    @PostMapping("/runs/{runId}/step7-cutover")
    public Map<String, Object> step7Cutover(@PathVariable Long runId) {
        return pipelineService.cutoverToShadow(runId);
    }

    @PostMapping("/runs/{runId}/step8-monitor")
    public Map<String, Object> step8Monitor(@PathVariable Long runId) {
        return pipelineService.monitorPostCutover(runId);
    }

    @PostMapping("/runs/{runId}/step8-rollback")
    public Map<String, Object> step8Rollback(@PathVariable Long runId,
                                             @RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : null;
        return pipelineService.rollbackToSource(runId, reason);
    }

    @PostMapping("/runs/{runId}/step9-cleanup")
    public Map<String, Object> step9Cleanup(@PathVariable Long runId) {
        return pipelineService.cleanupAndFinish(runId);
    }
}
