package com.shadowbase.service;

import com.shadowbase.dto.DashboardStatsResponse;
import com.shadowbase.dto.DashboardStatsResponse.TimelinePoint;
import com.shadowbase.dto.DebeziumStatusResponse;
import com.shadowbase.dto.EnvironmentResponse;
import com.shadowbase.model.ActionLog;
import com.shadowbase.model.CdcEventRecord;
import com.shadowbase.model.MigrationExecution;
import com.shadowbase.model.ReplayErrorRecord;
import com.shadowbase.model.enums.EnvironmentStatus;
import com.shadowbase.model.enums.MigrationStatus;
import com.shadowbase.model.enums.ReplayStatus;
import com.shadowbase.model.enums.RiskLevel;
import com.shadowbase.repository.CdcEventRecordRepository;
import com.shadowbase.repository.MigrationExecutionRepository;
import com.shadowbase.repository.ReplayErrorRecordRepository;
import org.springframework.stereotype.Service;

import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private static final DateTimeFormatter MINUTE_BUCKET_FMT =
            DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault());

    private final CdcEventRecordRepository cdcRepository;
    private final MigrationExecutionRepository migrationRepository;
    private final ReplayErrorRecordRepository errorRepository;
    private final ShadowContainerService shadowContainerService;
    private final DebeziumConnectorService debeziumConnectorService;
    private final ActionLogService actionLogService;
    private final ShadowWorkspaceService workspaceService;

    public DashboardService(CdcEventRecordRepository cdcRepository,
                            MigrationExecutionRepository migrationRepository,
                            ReplayErrorRecordRepository errorRepository,
                            ShadowContainerService shadowContainerService,
                            DebeziumConnectorService debeziumConnectorService,
                            ActionLogService actionLogService,
                            ShadowWorkspaceService workspaceService) {
        this.cdcRepository = cdcRepository;
        this.migrationRepository = migrationRepository;
        this.errorRepository = errorRepository;
        this.shadowContainerService = shadowContainerService;
        this.debeziumConnectorService = debeziumConnectorService;
        this.actionLogService = actionLogService;
        this.workspaceService = workspaceService;
    }

    public DashboardStatsResponse getDashboardStats() {
        List<CdcEventRecord> allEvents = cdcRepository.findAllByOrderByCapturedAtDesc();
        List<MigrationExecution> allMigrations = migrationRepository.findAllByOrderByExecutedAtDesc();
        List<ReplayErrorRecord> allErrors = errorRepository.findAllByOrderByOccurredAtDesc();
        List<EnvironmentResponse> allEnvs = shadowContainerService.listEnvironments();
        EnvironmentResponse activeEnv = shadowContainerService.getActiveEnvironmentResponse().orElse(null);
        DebeziumStatusResponse cdcStatus = debeziumConnectorService.getStatus();

        // Java Stream API aggregations for traffic replay metrics
        long totalReplayed = allEvents.stream()
                .filter(e -> e.getReplayStatus() == ReplayStatus.SUCCESS || e.getReplayStatus() == ReplayStatus.FAILED)
                .count();

        long successfulOps = allEvents.stream()
                .filter(e -> e.getReplayStatus() == ReplayStatus.SUCCESS)
                .count();

        long failedOps = allEvents.stream()
                .filter(e -> e.getReplayStatus() == ReplayStatus.FAILED)
                .count();

        double sqlErrorRate = totalReplayed == 0
                ? 0.0
                : Math.round(((double) failedOps * 100.0 / totalReplayed) * 100.0) / 100.0;

        long totalMigrations = allMigrations.size();
        long successfulMigrations = allMigrations.stream()
                .filter(m -> m.getStatus() == MigrationStatus.SUCCESS)
                .count();
        long failedMigrations = allMigrations.stream()
                .filter(m -> m.getStatus() == MigrationStatus.FAILED)
                .count();
        long highRiskWarningsCount = allMigrations.stream()
                .filter(m -> m.getRiskLevel() == RiskLevel.HIGH || m.getRiskLevel() == RiskLevel.CRITICAL)
                .count();

        int runningEnvs = (int) allEnvs.stream()
                .filter(e -> e.status() == EnvironmentStatus.RUNNING)
                .count();

        Map<String, Long> operationsByTable = allEvents.stream()
                .collect(Collectors.groupingBy(
                        CdcEventRecord::getTableName,
                        LinkedHashMap::new,
                        Collectors.counting()
                ));

        Map<String, Long> operationsByType = allEvents.stream()
                .collect(Collectors.groupingBy(
                        e -> e.getOperation().name(),
                        LinkedHashMap::new,
                        Collectors.counting()
                ));

        Map<String, Long> errorsByCategory = allErrors.stream()
                .collect(Collectors.groupingBy(
                        e -> e.getCategory().name(),
                        LinkedHashMap::new,
                        Collectors.counting()
                ));

        // Build chronological replay timeline grouped by HH:mm
        List<TimelinePoint> replayTimeline = allEvents.stream()
                .sorted(Comparator.comparing(CdcEventRecord::getCapturedAt))
                .collect(Collectors.groupingBy(
                        e -> MINUTE_BUCKET_FMT.format(e.getCapturedAt()),
                        LinkedHashMap::new,
                        Collectors.toList()
                ))
                .entrySet()
                .stream()
                .map(entry -> {
                    long ok = entry.getValue().stream()
                            .filter(ev -> ev.getReplayStatus() == ReplayStatus.SUCCESS)
                            .count();
                    long fail = entry.getValue().stream()
                            .filter(ev -> ev.getReplayStatus() == ReplayStatus.FAILED)
                            .count();
                    return new TimelinePoint(entry.getKey(), ok, fail);
                })
                .toList();

        List<ReplayErrorRecord> recentErrors = allErrors.stream().limit(8).toList();
        List<MigrationExecution> recentMigrations = allMigrations.stream().limit(6).toList();
        List<ActionLog> recentActions = actionLogService.getRecentActions().stream().limit(30).toList();
        Map<String, Object> routingStatus = workspaceService.getRoutingStatus();

        return new DashboardStatsResponse(
                totalReplayed,
                successfulOps,
                failedOps,
                sqlErrorRate,
                totalMigrations,
                successfulMigrations,
                failedMigrations,
                highRiskWarningsCount,
                allErrors.size(),
                activeEnv,
                allEnvs.size(),
                runningEnvs,
                cdcStatus.cdcMode(),
                cdcStatus.mockMode(),
                cdcStatus.kafkaReachable() && cdcStatus.kafkaConsumerRunning(),
                cdcStatus.debeziumReachable(),
                operationsByTable,
                operationsByType,
                errorsByCategory,
                replayTimeline,
                recentErrors,
                recentMigrations,
                recentActions,
                routingStatus
        );
    }
}
