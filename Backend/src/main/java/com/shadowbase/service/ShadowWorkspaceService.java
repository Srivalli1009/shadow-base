package com.shadowbase.service;

import com.shadowbase.dto.EnvironmentResponse;
import com.shadowbase.exception.ShadowEnvironmentException;
import com.shadowbase.model.AppSetting;
import com.shadowbase.model.DatabaseBranch;
import com.shadowbase.model.ShadowEnvironment;
import com.shadowbase.repository.AppSettingRepository;
import com.shadowbase.repository.DatabaseBranchRepository;
import com.shadowbase.service.SourceDatabaseService.SourceDatabaseCatalog;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class ShadowWorkspaceService {

    private static final String KEY_ROUTING_TARGET = "routing.activeTarget";
    private static final String KEY_ROUTING_SOURCE_DB = "routing.sourceDbKey";
    private static final String KEY_ROUTING_SHADOW_ID = "routing.shadowEnvId";
    private static final String KEY_ROUTING_SHADOW_NAME = "routing.shadowEnvName";
    private static final String KEY_ROUTING_SHIFTED_AT = "routing.shiftedAt";

    private final SourceDatabaseService sourceDatabaseService;
    private final ShadowContainerService shadowContainerService;
    private final JdbcSchemaHelper schemaHelper;
    private final DatabaseBranchRepository branchRepository;
    private final AppSettingRepository settingRepository;
    private final ActionLogService actionLogService;

    public ShadowWorkspaceService(SourceDatabaseService sourceDatabaseService,
                                  ShadowContainerService shadowContainerService,
                                  JdbcSchemaHelper schemaHelper,
                                  DatabaseBranchRepository branchRepository,
                                  AppSettingRepository settingRepository,
                                  ActionLogService actionLogService) {
        this.sourceDatabaseService = sourceDatabaseService;
        this.shadowContainerService = shadowContainerService;
        this.schemaHelper = schemaHelper;
        this.branchRepository = branchRepository;
        this.settingRepository = settingRepository;
        this.actionLogService = actionLogService;
    }

    /**
     * Creates a separate isolated ShadowBase environment cloned from one of the 5 Source Databases.
     */
    public EnvironmentResponse createShadowBaseForDatabase(String sourceDbKey,
                                                           String customName,
                                                           boolean copyData,
                                                           boolean forceEmbedded) {
        SourceDatabaseCatalog catalog = sourceDatabaseService.requireCatalog(sourceDbKey);
        String envName = (customName != null && !customName.isBlank())
                ? customName.trim()
                : "shadow-" + catalog.key() + "-" + UUID.randomUUID().toString().substring(0, 4);

        EnvironmentResponse created = shadowContainerService.createShadowForSourceDatabase(
                envName,
                catalog.key(),
                "main",
                forceEmbedded,
                conn -> {
                    schemaHelper.executeScriptStatements(conn, catalog.baselineSchemaSql());
                    if (copyData) {
                        schemaHelper.executeScriptStatements(conn, catalog.seedDataSql());
                    }
                }
        );

        DatabaseBranch mainBranch = new DatabaseBranch();
        mainBranch.setBranchName("main");
        mainBranch.setSourceDbKey(catalog.key());
        mainBranch.setParentBranchName("origin/" + catalog.key());
        mainBranch.setShadowEnvironmentId(created.id());
        mainBranch.setShadowEnvironmentName(created.name());
        mainBranch.setStatus("ACTIVE");
        branchRepository.save(mainBranch);

        actionLogService.log(
                "CREATE_SHADOWBASE",
                "ShadowBase Creation",
                created.name() + " (" + catalog.key() + ")",
                "SUCCESS",
                "Created isolated ShadowBase '" + created.name() + "' from " + catalog.displayName()
                        + (copyData ? " with full baseline schema + rows." : " (schema only).")
        );

        return created;
    }

    /**
     * Creates an isolated database branch (e.g. feature/drop-column-test) from the selected database
     * so users can run SQL experiments safely on branches inside SQL Editor.
     */
    public Map<String, Object> createBranch(String sourceDbKey, String branchName, Long baseShadowId, Boolean forceEmbedded) {
        String cleanSource = (sourceDbKey != null && !sourceDbKey.isBlank()) ? sourceDbKey : "ecommerce_db";
        SourceDatabaseCatalog catalog = sourceDatabaseService.requireCatalog(cleanSource);
        String cleanBranch = (branchName != null && !branchName.isBlank())
                ? branchName.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/_-]", "-")
                : "branch-" + UUID.randomUUID().toString().substring(0, 5);

        String envName = "branch-" + catalog.key() + "-" + cleanBranch.replace("/", "-");
        boolean embedded = Boolean.TRUE.equals(forceEmbedded);

        EnvironmentResponse branchEnv = shadowContainerService.createShadowForSourceDatabase(
                envName,
                catalog.key(),
                cleanBranch,
                embedded,
                conn -> {
                    schemaHelper.executeScriptStatements(conn, catalog.baselineSchemaSql());
                    schemaHelper.executeScriptStatements(conn, catalog.seedDataSql());
                }
        );

        String parentName = "origin/" + catalog.key();
        if (baseShadowId != null) {
            try {
                EnvironmentResponse parentEnv = shadowContainerService.getEnvironment(baseShadowId);
                parentName = parentEnv.name();
            } catch (Exception ignored) {
            }
        }

        DatabaseBranch branch = new DatabaseBranch();
        branch.setBranchName(cleanBranch);
        branch.setSourceDbKey(catalog.key());
        branch.setParentBranchName(parentName);
        branch.setShadowEnvironmentId(branchEnv.id());
        branch.setShadowEnvironmentName(branchEnv.name());
        branch.setStatus("ACTIVE");
        DatabaseBranch savedBranch = branchRepository.save(branch);

        actionLogService.log(
                "CREATE_BRANCH",
                "SQL Editor",
                cleanBranch + " (" + catalog.key() + ")",
                "SUCCESS",
                "Branched '" + cleanBranch + "' off " + parentName + " -> isolated DB '" + branchEnv.name() + "'."
        );

        return Map.of("branch", savedBranch, "environment", branchEnv);
    }

    public List<DatabaseBranch> listBranches(String sourceDbKey) {
        if (sourceDbKey != null && !sourceDbKey.isBlank()) {
            return branchRepository.findBySourceDbKeyOrderByCreatedAtDesc(sourceDbKey);
        }
        return branchRepository.findAllByOrderByCreatedAtDesc();
    }

    /**
     * Shifts live application traffic routing from the Original Source Database to the target ShadowBase Database.
     */
    public Map<String, Object> shiftTrafficToShadowBase(Long shadowEnvironmentId, String sourceDbKey) {
        ShadowEnvironment env = shadowContainerService.resolveTargetEnvironment(shadowEnvironmentId);
        String resolvedSource = (sourceDbKey != null && !sourceDbKey.isBlank())
                ? sourceDbKey
                : (env.getSourceDbKey() != null ? env.getSourceDbKey() : "ecommerce_db");

        // Ensure target shadow DB is reachable before shifting
        try (Connection conn = shadowContainerService.getConnection(env.getId())) {
            if (!conn.isValid(2)) {
                throw new ShadowEnvironmentException("ShadowBase '" + env.getName() + "' connection is unhealthy.");
            }
        } catch (SQLException ex) {
            throw new ShadowEnvironmentException("Cannot shift traffic: ShadowBase connection check failed: " + ex.getMessage(), ex);
        }

        shadowContainerService.activateEnvironment(env.getId());
        String now = Instant.now().toString();
        saveSetting(KEY_ROUTING_TARGET, "SHADOWBASE");
        saveSetting(KEY_ROUTING_SOURCE_DB, resolvedSource);
        saveSetting(KEY_ROUTING_SHADOW_ID, String.valueOf(env.getId()));
        saveSetting(KEY_ROUTING_SHADOW_NAME, env.getName());
        saveSetting(KEY_ROUTING_SHIFTED_AT, now);

        actionLogService.log(
                "SHIFT_TO_SHADOWBASE",
                "Cutover",
                resolvedSource + " -> " + env.getName(),
                "SUCCESS",
                "Shifted application database traffic from original '" + resolvedSource
                        + "' to ShadowBase '" + env.getName() + "' with zero downtime."
        );

        return getRoutingStatus();
    }

    public Map<String, Object> rollbackToOriginalDatabase(String reason) {
        String source = getSetting(KEY_ROUTING_SOURCE_DB, "ecommerce_db");
        String prevShadow = getSetting(KEY_ROUTING_SHADOW_NAME, "none");
        saveSetting(KEY_ROUTING_TARGET, "ORIGINAL");

        actionLogService.log(
                "ROLLBACK_TO_ORIGINAL",
                "Cutover",
                prevShadow + " -> " + source,
                "WARNING",
                "Rolled back traffic to original database '" + source + "'. Reason: "
                        + (reason != null && !reason.isBlank() ? reason : "Operator requested rollback")
        );

        return getRoutingStatus();
    }

    public Map<String, Object> getRoutingStatus() {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("activeTarget", getSetting(KEY_ROUTING_TARGET, "ORIGINAL"));
        map.put("sourceDbKey", getSetting(KEY_ROUTING_SOURCE_DB, "ecommerce_db"));
        String idStr = getSetting(KEY_ROUTING_SHADOW_ID, "");
        map.put("shadowEnvironmentId", idStr.isBlank() ? null : Long.parseLong(idStr));
        map.put("shadowEnvironmentName", getSetting(KEY_ROUTING_SHADOW_NAME, null));
        map.put("shiftedAt", getSetting(KEY_ROUTING_SHIFTED_AT, null));
        return map;
    }

    private String getSetting(String key, String fallback) {
        return settingRepository.findById(key)
                .map(AppSetting::getSettingValue)
                .orElse(fallback);
    }

    private void saveSetting(String key, String value) {
        AppSetting s = settingRepository.findById(key).orElse(new AppSetting(key, value, "Runtime routing state"));
        s.setSettingValue(value == null ? "" : value);
        settingRepository.save(s);
    }
}
