package com.shadowbase.controller;

import com.shadowbase.dto.SettingsPayload;
import com.shadowbase.service.SettingsService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/settings")
public class SettingsController {

    private final SettingsService settingsService;

    public SettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    public SettingsPayload getSettings() {
        return settingsService.getSettings();
    }

    @PutMapping
    public SettingsPayload updateSettings(@RequestBody SettingsPayload payload) {
        return settingsService.updateSettings(payload);
    }
}
