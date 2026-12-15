package com.shadowbase.service;

import com.shadowbase.dto.ExecuteMigrationRequest;
import com.shadowbase.dto.SqlAnalysisResponse;
import com.shadowbase.dto.SqlAnalysisResponse.RiskWarning;
import com.shadowbase.exception.MigrationValidationException;
import com.shadowbase.model.MigrationExecution;
import com.shadowbase.model.ShadowEnvironment;
import com.shadowbase.model.enums.MigrationStatus;
import com.shadowbase.model.enums.RiskLevel;
import com.shadowbase.parser.SqlAnalysisService;
import com.shadowbase.repository.MigrationExecutionRepository;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class MigrationService {

    private final MigrationExecutionRepository executionRepository;
    private final ShadowContainerService shadowContainerService;
    private final SqlAnalysisService sqlAnalysisService;
    private final JdbcSchemaHelper schemaHelper;
    private final ErrorMonitoringService errorMonitoringService;
    private final SettingsService settingsService;
    private final ActionLogService actionLogService;

    public MigrationService(MigrationExecutionRepository executionRepository,
                            ShadowContainerService shadowContainerService,
                            SqlAnalysisService sqlAnalysisService,
                            JdbcSchemaHelper schemaHelper,
                            ErrorMonitoringService errorMonitoringService,
                            SettingsService settingsService,
                            ActionLogService actionLogService) {
        this.executionRepository = executionRepository;
        this.shadowContainerService = shadowContainerService;
        this.sqlAnalysisService = sqlAnalysisService;
        this.schemaHelper = schemaHelper;
        this.errorMonitoringService = errorMonitoringService;
        this.settingsService = settingsService;
        this.actionLogService = actionLogService;
    }

    public MigrationExecution executeMigration(ExecuteMigrationRequest request) {
        SqlAnalysisResponse analysis = sqlAnalysisService.analyze(request.sqlContent());
        if (!analysis.valid()) {
            throw new IllegalArgumentException("SQL validation failed: " + analysis.syntaxError());
        }

        boolean isHighOrCritical = analysis.overallRiskLevel() == RiskLevel.HIGH
                || analysis.overallRiskLevel() == RiskLevel.CRITICAL;
        boolean force = Boolean.TRUE.equals(request.forceExecute());

        if (isHighOrCritical && settingsService.isBlockHighRiskWithoutConfirmation() && !force) {
            throw new MigrationValidationException(
                    "Potentially destructive SQL operations detected (" + analysis.overallRiskLevel()
                            + "). Confirm before applying to Shadow Database.",
                    analysis
            );
        }

        ShadowEnvironment targetEnv = shadowContainerService.resolveTargetEnvironment(request.environmentId());
        String scriptName = (request.scriptName() != null && !request.scriptName().isBlank())
                ? request.scriptName().trim()
                : "adhoc_migration_" + Instant.now().toEpochMilli() + ".sql";

        String warningsSummary = analysis.warnings().stream()
                .map(w -> "[" + w.riskLevel() + "] " + w.ruleCode() + ": " + w.message())
                .collect(Collectors.joining("\n"));

        List<String> statements = schemaHelper.splitSqlStatements(request.sqlContent());
        MigrationExecution execution = new MigrationExecution();
        execution.setScriptId(request.scriptId());
        execution.setScriptName(scriptName);
        execution.setEnvironmentId(targetEnv.getId());
        execution.setEnvironmentName(targetEnv.getName());
        execution.setSqlContent(request.sqlContent());
        execution.setRiskLevel(analysis.overallRiskLevel());
        execution.setWarningCount(analysis.warnings().size());
        execution.setWarningsSummary(warningsSummary);
        execution.setExecutedAt(Instant.now());

        long startNs = System.nanoTime();
        int executedCount = 0;
        int totalRowsAffected = 0;
        String currentSql = "";

        List<String> resultColumns = null;
        List<Map<String, Object>> resultRows = null;

        try (Connection conn = shadowContainerService.getConnection(targetEnv.getId())) {
            boolean originalAutoCommit = conn.getAutoCommit();
            conn.setAutoCommit(false);
            try (Statement stmt = conn.createStatement()) {
                for (String sql : statements) {
                    currentSql = sql;
                    boolean hasResultSet = stmt.execute(sql);
                    if (hasResultSet) {
                        try (ResultSet rs = stmt.getResultSet()) {
                            ResultSetMetaData rsm = rs.getMetaData();
                            int colCount = rsm.getColumnCount();
                            resultColumns = new ArrayList<>();
                            for (int c = 1; c <= colCount; c++) {
                                resultColumns.add(rsm.getColumnLabel(c).toLowerCase(Locale.ROOT));
                            }
                            resultRows = new ArrayList<>();
                            int rowCap = 0;
                            while (rs.next() && rowCap < 100) {
                                Map<String, Object> row = new LinkedHashMap<>();
                                for (int c = 1; c <= colCount; c++) {
                                    Object val = rs.getObject(c);
                                    if (val instanceof Timestamp ts) {
                                        val = ts.toInstant().toString();
                                    }
                                    row.put(resultColumns.get(c - 1), val);
                                }
                                resultRows.add(row);
                                rowCap++;
                            }
                            totalRowsAffected += resultRows.size();
                        }
                    } else {
                        int updateCount = stmt.getUpdateCount();
                        if (updateCount > 0) {
                            totalRowsAffected += updateCount;
                        }
                    }
                    executedCount++;
                }
                conn.commit();
                execution.setStatus(MigrationStatus.SUCCESS);
            } catch (SQLException ex) {
                try {
                    conn.rollback();
                } catch (SQLException ignored) {
                }
                throw ex;
            } finally {
                try {
                    conn.setAutoCommit(originalAutoCommit);
                } catch (SQLException ignored) {
                }
            }
        } catch (SQLException ex) {
            execution.setStatus(MigrationStatus.FAILED);
            execution.setErrorMessage(ex.getMessage());
            errorMonitoringService.recordSqlException(
                    "MIGRATION_EXECUTION",
                    targetEnv.getId(),
                    targetEnv.getName(),
                    extractPrimaryTarget(analysis.warnings()),
                    "DDL_MIGRATION",
                    ex,
                    currentSql.isBlank() ? request.sqlContent() : currentSql
            );
        }

        execution.setStatementsExecuted(executedCount);
        execution.setRowsAffected(totalRowsAffected);
        execution.setExecutionTimeMs(Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L));
        MigrationExecution saved = executionRepository.save(execution);
        saved.setResultColumns(resultColumns);
        saved.setResultRows(resultRows);

        actionLogService.log(
                "EXECUTE_MIGRATION",
                "SQL Editor",
                targetEnv.getName() + " (" + scriptName + ")",
                saved.getStatus().name(),
                "Executed " + executedCount + " statement(s) [Risk: " + analysis.overallRiskLevel()
                        + "] on '" + targetEnv.getName() + "' (" + saved.getExecutionTimeMs() + " ms)."
        );

        return saved;
    }

    public List<MigrationExecution> getMigrationHistory(Long environmentId) {
        if (environmentId != null) {
            return executionRepository.findByEnvironmentIdOrderByExecutedAtDesc(environmentId);
        }
        return executionRepository.findAllByOrderByExecutedAtDesc();
    }

    private String extractPrimaryTarget(List<RiskWarning> warnings) {
        return warnings.stream()
                .map(RiskWarning::targetObject)
                .findFirst()
                .orElse("SCHEMA");
    }
}
