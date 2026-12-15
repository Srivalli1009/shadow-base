package com.shadowbase.controller;

import com.shadowbase.dto.SaveScriptRequest;
import com.shadowbase.model.MigrationScript;
import com.shadowbase.service.ScriptManagementService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/scripts")
public class ScriptController {

    private final ScriptManagementService scriptService;

    public ScriptController(ScriptManagementService scriptService) {
        this.scriptService = scriptService;
    }

    @GetMapping
    public List<MigrationScript> listScripts() {
        return scriptService.getAllScripts();
    }

    @GetMapping("/{id}")
    public MigrationScript getScript(@PathVariable Long id) {
        return scriptService.getScript(id);
    }

    @PostMapping
    public ResponseEntity<MigrationScript> createScript(@Valid @RequestBody SaveScriptRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(scriptService.createScript(request));
    }

    @PutMapping("/{id}")
    public MigrationScript updateScript(@PathVariable Long id, @Valid @RequestBody SaveScriptRequest request) {
        return scriptService.updateScript(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> deleteScript(@PathVariable Long id) {
        scriptService.deleteScript(id);
        return ResponseEntity.ok(Map.of("deleted", true, "id", id));
    }

    @GetMapping("/{id}/export")
    public ResponseEntity<byte[]> exportScript(@PathVariable Long id) {
        MigrationScript script = scriptService.getScript(id);
        String filename = scriptService.formatExportFilename(script);
        byte[] content = script.getSqlContent().getBytes(StandardCharsets.UTF_8);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("application/sql; charset=UTF-8"))
                .body(content);
    }
}
