package com.shadowbase.controller;

import com.shadowbase.dto.DebeziumStatusResponse;
import com.shadowbase.dto.GenerateTrafficRequest;
import com.shadowbase.dto.ReplayEventRequest;
import com.shadowbase.model.CdcEventRecord;
import com.shadowbase.service.DebeziumConnectorService;
import com.shadowbase.service.SettingsService;
import com.shadowbase.service.TrafficReplayService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/cdc")
public class CdcReplayController {

    private final TrafficReplayService replayService;
    private final DebeziumConnectorService debeziumService;
    private final SettingsService settingsService;

    public CdcReplayController(TrafficReplayService replayService,
                               DebeziumConnectorService debeziumService,
                               SettingsService settingsService) {
        this.replayService = replayService;
        this.debeziumService = debeziumService;
        this.settingsService = settingsService;
    }

    @GetMapping("/status")
    public DebeziumStatusResponse getStatus() {
        return debeziumService.getStatus();
    }

    @GetMapping("/events")
    public List<CdcEventRecord> getRecentEvents() {
        return replayService.getRecentEvents();
    }

    @PostMapping("/generate")
    public List<CdcEventRecord> generateAndReplay(@RequestBody(required = false) GenerateTrafficRequest request) {
        return replayService.generateAndReplayTraffic(request);
    }

    @PostMapping("/replay")
    public CdcEventRecord replayCustomEvent(@Valid @RequestBody ReplayEventRequest request) {
        return replayService.replayDebeziumEvent(
                request.rawPayloadJson(),
                request.topic(),
                "MANUAL_CDC_PAYLOAD",
                request.environmentId()
        );
    }

    @PostMapping("/events/{id}/replay")
    public CdcEventRecord replayExisting(@PathVariable Long id,
                                         @RequestParam(required = false) Long environmentId) {
        return replayService.replayExistingEvent(id, environmentId);
    }

    @PostMapping("/auto-stream")
    public DebeziumStatusResponse toggleAutoStream(@RequestBody Map<String, Boolean> body) {
        boolean enabled = Boolean.TRUE.equals(body.get("enabled"));
        settingsService.setAutoStreamEnabled(enabled);
        return debeziumService.getStatus();
    }

    @PostMapping("/debezium/register")
    public DebeziumStatusResponse registerDebeziumConnector() {
        return debeziumService.registerConnector();
    }

    @PostMapping("/kafka/start")
    public DebeziumStatusResponse startKafkaConsumer() {
        return debeziumService.startKafkaConsumer();
    }

    @PostMapping("/kafka/stop")
    public DebeziumStatusResponse stopKafkaConsumer() {
        return debeziumService.stopKafkaConsumer();
    }

    @DeleteMapping("/events")
    public Map<String, Object> clearEvents() {
        replayService.clearEvents();
        return Map.of("cleared", true);
    }
}
