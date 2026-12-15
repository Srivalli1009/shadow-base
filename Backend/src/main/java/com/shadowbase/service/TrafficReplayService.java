package com.shadowbase.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shadowbase.dto.GenerateTrafficRequest;
import com.shadowbase.exception.ResourceNotFoundException;
import com.shadowbase.exception.ShadowEnvironmentException;
import com.shadowbase.model.CdcEventRecord;
import com.shadowbase.model.ShadowEnvironment;
import com.shadowbase.model.enums.CdcOperation;
import com.shadowbase.model.enums.ErrorCategory;
import com.shadowbase.model.enums.ReplayStatus;
import com.shadowbase.repository.CdcEventRecordRepository;
import com.shadowbase.service.MockProductionService.EmittedCdcEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class TrafficReplayService {

    private static final Logger log = LoggerFactory.getLogger(TrafficReplayService.class);

    private final CdcEventRecordRepository eventRepository;
    private final ShadowContainerService shadowContainerService;
    private final MockProductionService mockProductionService;
    private final SourceDatabaseService sourceDatabaseService;
    private final JdbcSchemaHelper schemaHelper;
    private final ErrorMonitoringService errorMonitoringService;
    private final SettingsService settingsService;
    private final ActionLogService actionLogService;
    private final ObjectMapper objectMapper;

    public TrafficReplayService(CdcEventRecordRepository eventRepository,
                                ShadowContainerService shadowContainerService,
                                MockProductionService mockProductionService,
                                SourceDatabaseService sourceDatabaseService,
                                JdbcSchemaHelper schemaHelper,
                                ErrorMonitoringService errorMonitoringService,
                                SettingsService settingsService,
                                ActionLogService actionLogService,
                                ObjectMapper objectMapper) {
        this.eventRepository = eventRepository;
        this.shadowContainerService = shadowContainerService;
        this.mockProductionService = mockProductionService;
        this.sourceDatabaseService = sourceDatabaseService;
        this.schemaHelper = schemaHelper;
        this.errorMonitoringService = errorMonitoringService;
        this.settingsService = settingsService;
        this.actionLogService = actionLogService;
        this.objectMapper = objectMapper;
    }

    /**
     * Generates realistic DML mutations on the Mock Production DB (or selected Source Database),
     * captures Debezium-format CDC events, and replays them via the Java replay/consumer engine
     * against the active or selected Shadow Database.
     */
    public List<CdcEventRecord> generateAndReplayTraffic(GenerateTrafficRequest request) {
        int count = (request != null && request.count() != null)
                ? Math.max(1, Math.min(request.count(), 50))
                : 1;
        String table = request != null ? request.tableName() : null;
        String operation = request != null ? request.operation() : null;
        String sourceDbKey = request != null ? request.sourceDbKey() : null;
        Long requestedTargetId = request != null ? request.targetEnvironmentId() : null;

        // Verify a running shadow environment exists before generating replay burst
        ShadowEnvironment activeEnv = shadowContainerService.resolveTargetEnvironment(requestedTargetId);

        List<CdcEventRecord> results = new ArrayList<>();
        String modeLabel = settingsService.isMockModeEnabled() ? "MOCK_MODE" : "DEBEZIUM_SIMULATED";
        for (int i = 0; i < count; i++) {
            EmittedCdcEvent emitted = (sourceDbKey != null && !sourceDbKey.isBlank())
                    ? sourceDatabaseService.executeSourceMutation(sourceDbKey, operation)
                    : mockProductionService.executeMockProductionChange(table, operation);
            CdcEventRecord replayed = replayDebeziumEvent(
                    emitted.rawPayloadJson(),
                    emitted.topic(),
                    modeLabel,
                    activeEnv.getId()
            );
            results.add(replayed);
        }

        long ok = results.stream().filter(r -> r.getReplayStatus() == ReplayStatus.SUCCESS).count();
        long failed = results.stream().filter(r -> r.getReplayStatus() == ReplayStatus.FAILED).count();
        actionLogService.log(
                "CDC_TRAFFIC_REPLAY",
                "Traffic Replay",
                activeEnv.getName(),
                failed > 0 ? "WARNING" : "SUCCESS",
                "Java CDC consumer replayed " + results.size() + " event(s) from "
                        + (sourceDbKey != null && !sourceDbKey.isBlank() ? sourceDbKey : "mock_production")
                        + " into '" + activeEnv.getName() + "' (" + ok + " ok, " + failed + " failed)."
        );

        return results;
    }

    /**
     * Scheduled continuous mock CDC stream when user toggles Auto-Stream ON in UI.
     */
    @Scheduled(fixedDelay = 4000)
    public void scheduledAutoTraffic() {
        if (!settingsService.isAutoStreamEnabled()) {
            return;
        }
        if (shadowContainerService.getActiveRunningEntity().isEmpty()) {
            return;
        }
        try {
            generateAndReplayTraffic(new GenerateTrafficRequest(1, "AUTO", "AUTO"));
        } catch (Exception ex) {
            log.debug("Auto-stream tick skipped: {}", ex.getMessage());
        }
    }

    /**
     * Replays a raw Debezium CDC event (from Kafka consumer, Mock CDC stream, or manual replay API)
     * against the target Shadow Database. Never touches Production.
     */
    public CdcEventRecord replayDebeziumEvent(String rawPayloadJson,
                                              String topic,
                                              String sourceMode,
                                              Long targetEnvId) {
        if (rawPayloadJson == null || rawPayloadJson.isBlank()) {
            throw new IllegalArgumentException("Debezium CDC payload cannot be empty.");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(rawPayloadJson);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Invalid JSON in Debezium CDC payload: " + ex.getMessage());
        }

        JsonNode payload = root.has("payload") && root.get("payload").isObject()
                ? root.get("payload")
                : root;

        String opCode = payload.path("op").asText("c");
        CdcOperation operation = CdcOperation.fromDebeziumOp(opCode);
        String tableName = extractTableName(payload, topic);

        CdcEventRecord record = new CdcEventRecord();
        record.setEventUuid(UUID.randomUUID().toString());
        record.setTopic(topic != null && !topic.isBlank() ? topic : "shadowbase.public." + tableName);
        record.setTableName(tableName);
        record.setOperation(operation);
        record.setSourceMode(sourceMode != null ? sourceMode : "MOCK_MODE");
        record.setRawPayloadJson(rawPayloadJson);
        record.setCapturedAt(Instant.now());

        ShadowEnvironment targetEnv;
        try {
            targetEnv = shadowContainerService.resolveTargetEnvironment(targetEnvId);
        } catch (ShadowEnvironmentException ex) {
            record.setReplayStatus(ReplayStatus.SKIPPED);
            record.setErrorMessage(ex.getMessage());
            record.setReplayedAt(Instant.now());
            return eventRepository.save(record);
        }

        record.setTargetEnvironmentId(targetEnv.getId());
        record.setTargetEnvironmentName(targetEnv.getName());

        long startNs = System.nanoTime();
        String generatedSql = null;
        try (Connection conn = shadowContainerService.getConnection(targetEnv.getId())) {
            Map<String, String> colTypes = schemaHelper.getColumnSqlTypes(conn, tableName);
            SqlPlan plan = buildSqlPlan(tableName, operation, payload, colTypes);
            generatedSql = plan.sql();
            record.setGeneratedSql(generatedSql);

            try (PreparedStatement ps = conn.prepareStatement(plan.sql())) {
                for (int i = 0; i < plan.bindings().size(); i++) {
                    ParamBinding binding = plan.bindings().get(i);
                    bindParameter(ps, i + 1, binding.value(), binding.sqlType());
                }
                ps.executeUpdate();
            }

            record.setReplayStatus(ReplayStatus.SUCCESS);
            record.setExecutionTimeMs(Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L));
            record.setReplayedAt(Instant.now());
            return eventRepository.save(record);
        } catch (SQLException ex) {
            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            record.setReplayStatus(ReplayStatus.FAILED);
            record.setExecutionTimeMs(elapsedMs);
            record.setErrorMessage(ex.getMessage());
            record.setReplayedAt(Instant.now());
            if (record.getGeneratedSql() == null) {
                record.setGeneratedSql(generatedSql != null ? generatedSql : "-- Failed building SQL for " + tableName);
            }
            errorMonitoringService.recordSqlException(
                    "TRAFFIC_REPLAY",
                    targetEnv.getId(),
                    targetEnv.getName(),
                    tableName,
                    operation.name(),
                    ex,
                    record.getGeneratedSql()
            );
            return eventRepository.save(record);
        } catch (Exception ex) {
            long elapsedMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            record.setReplayStatus(ReplayStatus.FAILED);
            record.setExecutionTimeMs(elapsedMs);
            record.setErrorMessage(ex.getMessage());
            record.setReplayedAt(Instant.now());
            errorMonitoringService.recordGeneralError(
                    "TRAFFIC_REPLAY",
                    targetEnv.getId(),
                    targetEnv.getName(),
                    tableName,
                    operation.name(),
                    ErrorCategory.UNKNOWN,
                    ex.getMessage(),
                    record.getGeneratedSql(),
                    "Verify Debezium payload schema matches target table definition."
            );
            return eventRepository.save(record);
        }
    }

    public CdcEventRecord replayExistingEvent(Long eventId, Long targetEnvironmentId) {
        CdcEventRecord existing = eventRepository.findById(eventId)
                .orElseThrow(() -> new ResourceNotFoundException("CDC event not found with id: " + eventId));
        return replayDebeziumEvent(
                existing.getRawPayloadJson(),
                existing.getTopic(),
                "MANUAL_REPLAY",
                targetEnvironmentId
        );
    }

    public List<CdcEventRecord> getRecentEvents() {
        return eventRepository.findTop200ByOrderByCapturedAtDesc();
    }

    public void clearEvents() {
        eventRepository.deleteAll();
    }

    private String extractTableName(JsonNode payload, String topic) {
        String sourceTable = payload.path("source").path("table").asText(null);
        if (sourceTable != null && !sourceTable.isBlank()) {
            return sanitizeIdentifier(sourceTable);
        }
        if (topic != null && topic.contains(".")) {
            String[] parts = topic.split("\\.");
            return sanitizeIdentifier(parts[parts.length - 1]);
        }
        return "orders";
    }

    private SqlPlan buildSqlPlan(String table,
                                 CdcOperation operation,
                                 JsonNode payload,
                                 Map<String, String> colTypes) {
        JsonNode after = payload.get("after");
        JsonNode before = payload.get("before");

        if (operation == CdcOperation.INSERT || operation == CdcOperation.READ) {
            if (after == null || !after.isObject() || after.isEmpty()) {
                throw new IllegalArgumentException("Debezium INSERT/READ event missing 'after' fields for table " + table);
            }
            Map<String, JsonNode> fields = toOrderedMap(after);
            List<String> columns = new ArrayList<>();
            List<ParamBinding> bindings = new ArrayList<>();

            for (Map.Entry<String, JsonNode> entry : fields.entrySet()) {
                String col = sanitizeIdentifier(entry.getKey());
                columns.add(col);
                bindings.add(new ParamBinding(entry.getValue(), colTypes.get(col)));
            }
            String colClause = String.join(", ", columns);
            String placeholders = columns.stream().map(c -> "?").reduce((a, b) -> a + ", " + b).orElse("");
            String sql = "INSERT INTO " + table + " (" + colClause + ") VALUES (" + placeholders + ")";
            return new SqlPlan(sql, bindings);
        }

        if (operation == CdcOperation.UPDATE) {
            if (after == null || !after.isObject() || after.isEmpty()) {
                throw new IllegalArgumentException("Debezium UPDATE event missing 'after' fields for table " + table);
            }
            Map<String, JsonNode> fields = toOrderedMap(after);
            String pkCol = fields.containsKey("id") ? "id" : fields.keySet().iterator().next();
            JsonNode pkValue = (before != null && before.has(pkCol) && !before.get(pkCol).isNull())
                    ? before.get(pkCol)
                    : after.get(pkCol);

            List<String> assignments = new ArrayList<>();
            List<ParamBinding> bindings = new ArrayList<>();
            for (Map.Entry<String, JsonNode> entry : fields.entrySet()) {
                String col = sanitizeIdentifier(entry.getKey());
                if (col.equals(pkCol)) {
                    continue;
                }
                assignments.add(col + " = ?");
                bindings.add(new ParamBinding(entry.getValue(), colTypes.get(col)));
            }
            bindings.add(new ParamBinding(pkValue, colTypes.get(pkCol)));
            String sql = "UPDATE " + table + " SET " + String.join(", ", assignments) + " WHERE " + pkCol + " = ?";
            return new SqlPlan(sql, bindings);
        }

        // DELETE
        JsonNode sourceObj = (before != null && before.isObject() && !before.isEmpty()) ? before : after;
        if (sourceObj == null || !sourceObj.isObject() || sourceObj.isEmpty()) {
            throw new IllegalArgumentException("Debezium DELETE event missing key fields for table " + table);
        }
        Map<String, JsonNode> fields = toOrderedMap(sourceObj);
        String pkCol = fields.containsKey("id") ? "id" : fields.keySet().iterator().next();
        JsonNode pkValue = sourceObj.get(pkCol);
        String sql = "DELETE FROM " + table + " WHERE " + pkCol + " = ?";
        return new SqlPlan(sql, List.of(new ParamBinding(pkValue, colTypes.get(pkCol))));
    }

    private Map<String, JsonNode> toOrderedMap(JsonNode obj) {
        Map<String, JsonNode> map = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> it = obj.fields();
        while (it.hasNext()) {
            Map.Entry<String, JsonNode> entry = it.next();
            map.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
        }
        return map;
    }

    private void bindParameter(PreparedStatement ps, int index, JsonNode value, String sqlType) throws SQLException {
        if (value == null || value.isNull()) {
            ps.setNull(index, Types.NULL);
            return;
        }
        String normalizedType = sqlType == null ? "" : sqlType.toUpperCase(Locale.ROOT);

        if (normalizedType.contains("TIMESTAMP") || normalizedType.contains("DATE")) {
            if (value.isNumber()) {
                ps.setTimestamp(index, Timestamp.from(Instant.ofEpochMilli(value.asLong())));
                return;
            }
            if (value.isTextual()) {
                try {
                    ps.setTimestamp(index, Timestamp.from(Instant.parse(value.asText())));
                    return;
                } catch (Exception ignored) {
                    ps.setTimestamp(index, Timestamp.valueOf(value.asText().replace("T", " ").replace("Z", "")));
                    return;
                }
            }
        }

        if (normalizedType.contains("BOOL")) {
            ps.setBoolean(index, value.asBoolean());
            return;
        }

        if (normalizedType.contains("NUMERIC") || normalizedType.contains("DECIMAL")) {
            ps.setBigDecimal(index, new BigDecimal(value.asText()));
            return;
        }

        if (normalizedType.contains("BIGINT") || normalizedType.contains("INT8")) {
            ps.setLong(index, value.asLong());
            return;
        }

        if (normalizedType.contains("INT") || normalizedType.contains("INT4")) {
            ps.setInt(index, value.asInt());
            return;
        }

        // Generic fallback (also handles columns that were dropped in Shadow DB so DB throws SQL error)
        if (value.isBoolean()) {
            ps.setBoolean(index, value.asBoolean());
        } else if (value.isIntegralNumber()) {
            ps.setLong(index, value.asLong());
        } else if (value.isFloatingPointNumber()) {
            ps.setBigDecimal(index, value.decimalValue());
        } else {
            ps.setString(index, value.asText());
        }
    }

    private String sanitizeIdentifier(String raw) {
        String clean = raw.trim().toLowerCase(Locale.ROOT);
        if (!clean.matches("[a-z_][a-z0-9_]*")) {
            throw new IllegalArgumentException("Unsafe SQL identifier in CDC event: " + raw);
        }
        return clean;
    }

    private record ParamBinding(JsonNode value, String sqlType) {
    }

    private record SqlPlan(String sql, List<ParamBinding> bindings) {
    }
}
