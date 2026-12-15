package com.shadowbase.controller;

import com.shadowbase.dto.EnvironmentResponse;
import com.shadowbase.model.DatabaseBranch;
import com.shadowbase.service.SampleQueriesCatalog;
import com.shadowbase.service.SampleQueriesCatalog.SampleQuery;
import com.shadowbase.service.ShadowWorkspaceService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/workspace")
public class ShadowWorkspaceController {

    private final ShadowWorkspaceService workspaceService;
    private final SampleQueriesCatalog sampleQueriesCatalog;

    public ShadowWorkspaceController(ShadowWorkspaceService workspaceService,
                                     SampleQueriesCatalog sampleQueriesCatalog) {
        this.workspaceService = workspaceService;
        this.sampleQueriesCatalog = sampleQueriesCatalog;
    }

    @PostMapping("/shadowbase")
    public ResponseEntity<EnvironmentResponse> createShadowBase(@RequestBody Map<String, Object> body) {
        String sourceDbKey = body.get("sourceDbKey") != null ? body.get("sourceDbKey").toString() : "ecommerce_db";
        String shadowName = body.get("shadowName") != null ? body.get("shadowName").toString() : null;
        boolean copyData = !(body.get("copyData") instanceof Boolean b) || b;
        boolean forceEmbedded = body.get("forceEmbeddedFallback") instanceof Boolean fe && fe;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(workspaceService.createShadowBaseForDatabase(sourceDbKey, shadowName, copyData, forceEmbedded));
    }

    @GetMapping("/branches")
    public List<DatabaseBranch> listBranches(@RequestParam(required = false) String sourceDbKey) {
        return workspaceService.listBranches(sourceDbKey);
    }

    @PostMapping("/branches")
    public ResponseEntity<Map<String, Object>> createBranch(@RequestBody Map<String, Object> body) {
        String sourceDbKey = body.get("sourceDbKey") != null ? body.get("sourceDbKey").toString() : "ecommerce_db";
        String branchName = body.get("branchName") != null ? body.get("branchName").toString() : null;
        Long baseShadowId = body.get("baseShadowId") instanceof Number n ? n.longValue() : null;
        Boolean forceEmbedded = body.get("forceEmbeddedFallback") instanceof Boolean fe ? fe : null;
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(workspaceService.createBranch(sourceDbKey, branchName, baseShadowId, forceEmbedded));
    }

    @GetMapping("/sample-queries")
    public Map<String, List<SampleQuery>> getSampleQueries() {
        return sampleQueriesCatalog.getSamplesByDatabase();
    }

    @GetMapping("/routing")
    public Map<String, Object> getRoutingStatus() {
        return workspaceService.getRoutingStatus();
    }

    @PostMapping("/shift")
    public Map<String, Object> shiftToShadowBase(@RequestBody(required = false) Map<String, Object> body) {
        Long shadowEnvId = body != null && body.get("shadowEnvironmentId") instanceof Number n ? n.longValue() : null;
        String sourceDbKey = body != null && body.get("sourceDbKey") != null ? body.get("sourceDbKey").toString() : null;
        return workspaceService.shiftTrafficToShadowBase(shadowEnvId, sourceDbKey);
    }

    @PostMapping("/rollback")
    public Map<String, Object> rollbackToOriginal(@RequestBody(required = false) Map<String, String> body) {
        String reason = body != null ? body.get("reason") : null;
        return workspaceService.rollbackToOriginalDatabase(reason);
    }
}
