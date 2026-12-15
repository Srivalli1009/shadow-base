package com.shadowbase.service;

import com.shadowbase.config.ShadowBaseProperties;
import com.shadowbase.dto.CreateEnvironmentRequest;
import com.shadowbase.dto.EnvironmentResponse;
import com.shadowbase.dto.EnvironmentResponse.TableMetadata;
import com.shadowbase.exception.ResourceNotFoundException;
import com.shadowbase.exception.ShadowEnvironmentException;
import com.shadowbase.model.ShadowEnvironment;
import com.shadowbase.model.enums.EngineMode;
import com.shadowbase.model.enums.EnvironmentStatus;
import com.shadowbase.repository.ShadowEnvironmentRepository;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class ShadowContainerService {

    private static final Logger log = LoggerFactory.getLogger(ShadowContainerService.class);

    private final ShadowEnvironmentRepository repository;
    private final ShadowBaseProperties properties;
    private final SettingsService settingsService;
    private final JdbcSchemaHelper schemaHelper;
    private final ActionLogService actionLogService;

    private final Map<Long, ManagedShadowRuntime> runtimes = new ConcurrentHashMap<>();

    public ShadowContainerService(ShadowEnvironmentRepository repository,
                                  ShadowBaseProperties properties,
                                  SettingsService settingsService,
                                  JdbcSchemaHelper schemaHelper,
                                  ActionLogService actionLogService) {
        this.repository = repository;
        this.properties = properties;
        this.settingsService = settingsService;
        this.schemaHelper = schemaHelper;
        this.actionLogService = actionLogService;
    }

    @PostConstruct
    public void reconcilePersistedEnvironments() {
        List<ShadowEnvironment> existing = repository.findAllByOrderByCreatedAtDesc();
        for (ShadowEnvironment env : existing) {
            if (env.getStatus() == EnvironmentStatus.RUNNING) {
                // Re-hydrate embedded instances on restart; mark ephemeral containers stopped if gone
                if (env.getEngineMode() == EngineMode.EMBEDDED_FALLBACK) {
                    try {
                        HikariDataSource ds = createEmbeddedDataSource(env.getJdbcUrl());
                        try (Connection conn = ds.getConnection()) {
                            List<TableMetadata> tables = schemaHelper.inspectSchema(conn);
                            if (tables.isEmpty()) {
                                schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/01-schema.sql"));
                                schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/02-seed.sql"));
                                env.setTableCount(schemaHelper.inspectSchema(conn).size());
                            }
                        }
                        runtimes.put(env.getId(), new ManagedShadowRuntime(null, ds, env.getJdbcUrl(), env.getUsername(), ""));
                    } catch (Exception ex) {
                        env.setStatus(EnvironmentStatus.STOPPED);
                        env.setModeNote("Previous embedded instance expired on restart; click Start to reinitialize.");
                        repository.save(env);
                    }
                } else {
                    env.setStatus(EnvironmentStatus.STOPPED);
                    env.setModeNote("Ephemeral Testcontainers runtime disconnected after server restart.");
                    repository.save(env);
                }
            }
        }
    }

    @PreDestroy
    public void cleanupAll() {
        runtimes.values().forEach(ManagedShadowRuntime::closeAll);
        runtimes.clear();
    }

    public EnvironmentResponse createEnvironment(CreateEnvironmentRequest request) {
        String envName = (request != null && request.name() != null && !request.name().isBlank())
                ? request.name().trim()
                : "shadow-pg-" + UUID.randomUUID().toString().substring(0, 6);
        boolean seedBaseline = request == null || request.seedBaseline() == null || request.seedBaseline();
        boolean forceEmbedded = request != null && Boolean.TRUE.equals(request.forceEmbeddedFallback());
        String image = (request != null && request.postgresImage() != null && !request.postgresImage().isBlank())
                ? request.postgresImage().trim()
                : settingsService.getPostgresImage();

        return provisionAndActivate(envName, null, null, forceEmbedded, image, conn -> {
            schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/01-schema.sql"));
            if (seedBaseline) {
                schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/02-seed.sql"));
            }
        });
    }

    /**
     * Provisions an isolated Shadow Database for the 9-step migration workflow:
     * applies baseline schema DDL + updated schema DDL without copying rows yet.
     */
    public EnvironmentResponse createPipelineShadowEnvironment(String envName,
                                                               String baselineSchemaSql,
                                                               String updatedMigrationSql,
                                                               boolean forceEmbedded) {
        String image = settingsService.getPostgresImage();
        return provisionAndActivate(envName, null, "main", forceEmbedded, image, conn -> {
            schemaHelper.executeScriptStatements(conn, baselineSchemaSql);
            if (updatedMigrationSql != null && !updatedMigrationSql.isBlank()) {
                schemaHelper.executeScriptStatements(conn, updatedMigrationSql);
            }
        });
    }

    public EnvironmentResponse createShadowForSourceDatabase(String envName,
                                                             String sourceDbKey,
                                                             String branchName,
                                                             boolean forceEmbedded,
                                                             SqlInitializer initializer) {
        String image = settingsService.getPostgresImage();
        return provisionAndActivate(envName, sourceDbKey, branchName, forceEmbedded, image, initializer);
    }

    private EnvironmentResponse provisionAndActivate(String envName,
                                                     String sourceDbKey,
                                                     String branchName,
                                                     boolean forceEmbedded,
                                                     String image,
                                                     SqlInitializer initializer) {
        boolean useTestcontainers = settingsService.isTestcontainersEnabled() && !forceEmbedded && isDockerAvailable();

        ShadowEnvironment env = new ShadowEnvironment();
        env.setName(envName);
        env.setSourceDbKey(sourceDbKey);
        env.setBranchName(branchName);
        env.setDatabaseName(properties.getTestcontainers().getDbName());
        env.setUsername(properties.getTestcontainers().getUsername());
        env.setStatus(EnvironmentStatus.CREATING);

        ManagedShadowRuntime runtime;
        if (useTestcontainers) {
            try {
                PostgreSQLContainer<?> container = new PostgreSQLContainer<>(DockerImageName.parse(image))
                        .withDatabaseName(properties.getTestcontainers().getDbName())
                        .withUsername(properties.getTestcontainers().getUsername())
                        .withPassword(properties.getTestcontainers().getPassword());
                container.start();

                String jdbcUrl = container.getJdbcUrl();
                HikariDataSource ds = createPostgresDataSource(jdbcUrl, container.getUsername(), container.getPassword());

                env.setEngineMode(EngineMode.TESTCONTAINERS_DOCKER);
                env.setContainerId(shortId(container.getContainerId()));
                env.setDockerImage(image);
                env.setJdbcUrl(jdbcUrl);
                env.setMappedPort(container.getFirstMappedPort());
                env.setModeNote("Docker container provisioned via Testcontainers (" + image + ")");
                runtime = new ManagedShadowRuntime(container, ds, jdbcUrl, container.getUsername(), container.getPassword());
            } catch (Exception ex) {
                log.warn("Testcontainers startup failed ({}); falling back to isolated PostgreSQL-compatible embedded DB", ex.getMessage());
                runtime = createEmbeddedRuntime(env, "Testcontainers failed (" + ex.getMessage() + "); using isolated embedded PostgreSQL-mode DB");
            }
        } else {
            String reason = forceEmbedded
                    ? "Embedded PostgreSQL-mode selected by user"
                    : "Docker daemon unavailable; using isolated PostgreSQL-compatible embedded instance (Testcontainers fallback)";
            runtime = createEmbeddedRuntime(env, reason);
        }

        try (Connection conn = runtime.dataSource.getConnection()) {
            initializer.initialize(conn);
            List<TableMetadata> tables = schemaHelper.inspectSchema(conn);
            env.setTableCount(tables.size());
        } catch (SQLException ex) {
            runtime.closeAll();
            throw new ShadowEnvironmentException("Failed to initialize schema in Shadow Database: " + ex.getMessage(), ex);
        }

        deactivateOtherTargets();
        env.setActiveTarget(true);
        env.setStatus(EnvironmentStatus.RUNNING);
        env.setLastCheckedAt(Instant.now());
        ShadowEnvironment saved = repository.save(env);
        runtimes.put(saved.getId(), runtime);

        return toResponseWithHealth(saved);
    }

    @FunctionalInterface
    public interface SqlInitializer {
        void initialize(Connection conn) throws SQLException;
    }

    private ManagedShadowRuntime createEmbeddedRuntime(ShadowEnvironment env, String modeNote) {
        String dbId = "shadow_" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        String jdbcUrl = "jdbc:h2:mem:" + dbId + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
        HikariDataSource ds = createEmbeddedDataSource(jdbcUrl);

        env.setEngineMode(EngineMode.EMBEDDED_FALLBACK);
        env.setContainerId("embedded-" + dbId);
        env.setDockerImage("h2:postgresql-compat");
        env.setJdbcUrl(jdbcUrl);
        env.setUsername("sa");
        env.setDatabaseName(dbId);
        env.setMappedPort(null);
        env.setModeNote(modeNote);

        return new ManagedShadowRuntime(null, ds, jdbcUrl, "sa", "");
    }

    public EnvironmentResponse startEnvironment(Long id) {
        ShadowEnvironment env = findEntity(id);
        if (env.getStatus() == EnvironmentStatus.DESTROYED) {
            throw new ShadowEnvironmentException("Destroyed environments cannot be restarted. Create a new Shadow Database.");
        }
        if (env.getStatus() == EnvironmentStatus.RUNNING && runtimes.containsKey(id)) {
            return toResponseWithHealth(env);
        }

        if (env.getEngineMode() == EngineMode.TESTCONTAINERS_DOCKER) {
            // Re-create Testcontainers instance cleanly if previously stopped
            PostgreSQLContainer<?> container = new PostgreSQLContainer<>(
                    DockerImageName.parse(env.getDockerImage() != null ? env.getDockerImage() : settingsService.getPostgresImage()))
                    .withDatabaseName(env.getDatabaseName())
                    .withUsername(properties.getTestcontainers().getUsername())
                    .withPassword(properties.getTestcontainers().getPassword());
            container.start();
            HikariDataSource ds = createPostgresDataSource(container.getJdbcUrl(), container.getUsername(), container.getPassword());
            try (Connection conn = ds.getConnection()) {
                schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/01-schema.sql"));
                schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/02-seed.sql"));
                env.setTableCount(schemaHelper.inspectSchema(conn).size());
            } catch (SQLException ex) {
                ds.close();
                container.stop();
                throw new ShadowEnvironmentException("Failed starting Shadow container: " + ex.getMessage(), ex);
            }
            env.setContainerId(shortId(container.getContainerId()));
            env.setJdbcUrl(container.getJdbcUrl());
            env.setMappedPort(container.getFirstMappedPort());
            runtimes.put(id, new ManagedShadowRuntime(container, ds, container.getJdbcUrl(), container.getUsername(), container.getPassword()));
        } else {
            HikariDataSource ds = createEmbeddedDataSource(env.getJdbcUrl());
            try (Connection conn = ds.getConnection()) {
                List<TableMetadata> tables = schemaHelper.inspectSchema(conn);
                if (tables.isEmpty()) {
                    schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/01-schema.sql"));
                    schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/02-seed.sql"));
                    tables = schemaHelper.inspectSchema(conn);
                }
                env.setTableCount(tables.size());
            } catch (SQLException ex) {
                ds.close();
                throw new ShadowEnvironmentException("Failed starting embedded Shadow DB: " + ex.getMessage(), ex);
            }
            runtimes.put(id, new ManagedShadowRuntime(null, ds, env.getJdbcUrl(), "sa", ""));
        }

        env.setStatus(EnvironmentStatus.RUNNING);
        env.setLastCheckedAt(Instant.now());
        if (repository.findFirstByActiveTargetTrue().isEmpty()) {
            env.setActiveTarget(true);
        }
        return toResponseWithHealth(repository.save(env));
    }

    public EnvironmentResponse stopEnvironment(Long id) {
        ShadowEnvironment env = findEntity(id);
        if (env.getStatus() == EnvironmentStatus.DESTROYED) {
            throw new ShadowEnvironmentException("Environment is already destroyed.");
        }
        ManagedShadowRuntime runtime = runtimes.remove(id);
        if (runtime != null) {
            if (runtime.container != null) {
                runtime.closeAll();
            } else if (runtime.dataSource != null && !runtime.dataSource.isClosed()) {
                // Close pool without SHUTDOWN so embedded state remains inspectable if restarted inside same JVM
                runtime.dataSource.close();
            }
        }
        env.setStatus(EnvironmentStatus.STOPPED);
        env.setLastCheckedAt(Instant.now());
        ShadowEnvironment saved = repository.save(env);
        actionLogService.log("STOP_SHADOWBASE", "Database Environments", saved.getName(), "INFO",
                "Stopped ShadowBase environment '" + saved.getName() + "'.");
        return toResponseWithHealth(saved);
    }

    public EnvironmentResponse activateEnvironment(Long id) {
        ShadowEnvironment env = findEntity(id);
        if (env.getStatus() != EnvironmentStatus.RUNNING) {
            throw new ShadowEnvironmentException("Only RUNNING shadow environments can be set as the active target.");
        }
        deactivateOtherTargets();
        env.setActiveTarget(true);
        ShadowEnvironment saved = repository.save(env);
        actionLogService.log("ACTIVATE_SHADOWBASE", "Database Environments", saved.getName(), "INFO",
                "Set '" + saved.getName() + "' as active ShadowBase target.");
        return toResponseWithHealth(saved);
    }

    public void destroyEnvironment(Long id) {
        ShadowEnvironment env = findEntity(id);
        ManagedShadowRuntime runtime = runtimes.remove(id);
        if (runtime != null) {
            runtime.closeAll();
            if (runtime.container == null && env.getJdbcUrl() != null) {
                try (Connection conn = java.sql.DriverManager.getConnection(env.getJdbcUrl(), "sa", "");
                     Statement stmt = conn.createStatement()) {
                    stmt.execute("SHUTDOWN IMMEDIATELY");
                } catch (SQLException ignored) {
                }
            }
        }
        env.setStatus(EnvironmentStatus.DESTROYED);
        env.setActiveTarget(false);
        env.setTableCount(0);
        repository.save(env);
        actionLogService.log("DESTROY_SHADOWBASE", "Database Environments", env.getName(), "WARNING",
                "Destroyed temporary ShadowBase environment '" + env.getName() + "'.");
    }

    public List<EnvironmentResponse> listEnvironments() {
        return repository.findAllByOrderByCreatedAtDesc().stream()
                .map(this::toResponseWithHealth)
                .toList();
    }

    public EnvironmentResponse getEnvironment(Long id) {
        return toResponseWithHealth(findEntity(id));
    }

    public Optional<EnvironmentResponse> getActiveEnvironmentResponse() {
        return getActiveRunningEntity().map(this::toResponseWithHealth);
    }

    public Optional<ShadowEnvironment> getActiveRunningEntity() {
        Optional<ShadowEnvironment> active = repository.findFirstByActiveTargetTrue()
                .filter(env -> env.getStatus() == EnvironmentStatus.RUNNING);
        if (active.isPresent()) {
            return active;
        }
        return repository.findByStatus(EnvironmentStatus.RUNNING).stream().findFirst();
    }

    public ShadowEnvironment resolveTargetEnvironment(Long requestedEnvironmentId) {
        if (requestedEnvironmentId != null) {
            ShadowEnvironment env = findEntity(requestedEnvironmentId);
            if (env.getStatus() != EnvironmentStatus.RUNNING) {
                throw new ShadowEnvironmentException("Target Shadow Environment '" + env.getName() + "' is " + env.getStatus() + ". Start it before executing operations.");
            }
            return env;
        }
        return getActiveRunningEntity().orElseThrow(() ->
                new ShadowEnvironmentException("No active RUNNING Shadow Database found. Create or start a Shadow Environment first."));
    }

    public Connection getConnection(Long environmentId) throws SQLException {
        ManagedShadowRuntime runtime = runtimes.get(environmentId);
        if (runtime == null || runtime.dataSource == null || runtime.dataSource.isClosed()) {
            ShadowEnvironment env = findEntity(environmentId);
            if (env.getStatus() != EnvironmentStatus.RUNNING) {
                throw new ShadowEnvironmentException("Shadow Environment '" + env.getName() + "' is not running.");
            }
            startEnvironment(environmentId);
            runtime = runtimes.get(environmentId);
        }
        return runtime.dataSource.getConnection();
    }

    public boolean isDockerAvailable() {
        try {
            return DockerClientFactory.instance().isDockerAvailable();
        } catch (Throwable ex) {
            return false;
        }
    }

    public EnvironmentResponse toResponseWithHealth(ShadowEnvironment env) {
        boolean connected = false;
        long latencyMs = -1;
        List<TableMetadata> tables = List.of();

        ManagedShadowRuntime runtime = runtimes.get(env.getId());
        if (env.getStatus() == EnvironmentStatus.RUNNING && runtime != null && runtime.dataSource != null && !runtime.dataSource.isClosed()) {
            long start = System.nanoTime();
            try (Connection conn = runtime.dataSource.getConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute("SELECT 1");
                latencyMs = Math.max(1L, (System.nanoTime() - start) / 1_000_000L);
                connected = true;
                tables = schemaHelper.inspectSchema(conn);
                if (tables.size() != env.getTableCount()) {
                    env.setTableCount(tables.size());
                    env.setLastCheckedAt(Instant.now());
                    repository.save(env);
                }
            } catch (SQLException ex) {
                connected = false;
            }
        }

        return new EnvironmentResponse(
                env.getId(),
                env.getName(),
                env.getContainerId(),
                env.getDockerImage(),
                env.getJdbcUrl(),
                env.getUsername(),
                env.getDatabaseName(),
                env.getMappedPort(),
                env.getStatus(),
                env.getEngineMode(),
                env.getModeNote(),
                env.getSourceDbKey(),
                env.getBranchName(),
                env.isActiveTarget(),
                connected,
                latencyMs,
                tables.size(),
                tables,
                env.getCreatedAt(),
                env.getUpdatedAt(),
                env.getLastCheckedAt()
        );
    }

    private ShadowEnvironment findEntity(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Shadow environment not found with id: " + id));
    }

    private void deactivateOtherTargets() {
        repository.findAll().stream()
                .filter(ShadowEnvironment::isActiveTarget)
                .forEach(e -> {
                    e.setActiveTarget(false);
                    repository.save(e);
                });
    }

    private HikariDataSource createPostgresDataSource(String jdbcUrl, String username, String password) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(6);
        config.setConnectionTimeout(5000);
        return new HikariDataSource(config);
    }

    private HikariDataSource createEmbeddedDataSource(String jdbcUrl) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setDriverClassName("org.h2.Driver");
        config.setUsername("sa");
        config.setPassword("");
        config.setMinimumIdle(1);
        config.setMaximumPoolSize(4);
        return new HikariDataSource(config);
    }

    private String shortId(String id) {
        if (id == null) {
            return null;
        }
        return id.length() > 12 ? id.substring(0, 12) : id;
    }

    private record ManagedShadowRuntime(
            PostgreSQLContainer<?> container,
            HikariDataSource dataSource,
            String jdbcUrl,
            String username,
            String password
    ) {
        void closeAll() {
            if (dataSource != null && !dataSource.isClosed()) {
                try {
                    dataSource.close();
                } catch (Exception ignored) {
                }
            }
            if (container != null) {
                try {
                    container.stop();
                } catch (Exception ignored) {
                }
            }
        }
    }
}
