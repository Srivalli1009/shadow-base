package com.shadowbase.dto;

import com.shadowbase.model.ActionLog;
import com.shadowbase.model.MigrationExecution;
import com.shadowbase.model.ReplayErrorRecord;

import java.util.List;
import java.util.Map;

public record DashboardStatsResponse(
        long totalQueriesReplayed,
        long successfulOperations,
        long failedOperations,
        double sqlErrorRate,
        long totalMigrationsExecuted,
        long successfulMigrations,
        long failedMigrations,
        long highRiskWarningsCount,
        long totalErrorsLogged,
        EnvironmentResponse activeEnvironment,
        int totalEnvironments,
        int runningEnvironments,
        String cdcMode,
        boolean mockMode,
        boolean kafkaConnected,
        boolean debeziumConnected,
        Map<String, Long> operationsByTable,
        Map<String, Long> operationsByType,
        Map<String, Long> errorsByCategory,
        List<TimelinePoint> replayTimeline,
        List<ReplayErrorRecord> recentErrors,
        List<MigrationExecution> recentMigrations,
        List<ActionLog> recentActions,
        Map<String, Object> routingStatus
) {
    public record TimelinePoint(
            String label,
            long success,
            long failed
    ) {
    }
}
