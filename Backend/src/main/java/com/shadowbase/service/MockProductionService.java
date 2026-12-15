package com.shadowbase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.shadowbase.config.ShadowBaseProperties;
import com.shadowbase.dto.EnvironmentResponse.TableMetadata;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class MockProductionService {

    private static final Logger log = LoggerFactory.getLogger(MockProductionService.class);

    private static final List<String> SAMPLE_STREETS = List.of(
            "742 Evergreen Terrace, Austin, TX",
            "221B Baker St, Boston, MA",
            "1600 Amphitheatre Pkwy, Mountain View, CA",
            "88 Colin P Kelly Jr St, San Francisco, CA",
            "301 Congress Ave, Austin, TX"
    );

    private static final List<String> ORDER_STATUSES = List.of(
            "CONFIRMED", "PROCESSING", "PACKED", "SHIPPED", "DELIVERED"
    );

    private final ShadowBaseProperties properties;
    private final JdbcSchemaHelper schemaHelper;
    private final ObjectMapper objectMapper;

    private HikariDataSource dataSource;
    private String mode = "EMBEDDED_MOCK_PROD";
    private String effectiveJdbcUrl;

    public MockProductionService(ShadowBaseProperties properties,
                                 JdbcSchemaHelper schemaHelper,
                                 ObjectMapper objectMapper) {
        this.properties = properties;
        this.schemaHelper = schemaHelper;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void initialize() {
        if (tryConnectExternalPostgres()) {
            log.info("Connected Mock Production DB to external PostgreSQL at {}", effectiveJdbcUrl);
            return;
        }
        if (properties.getMockProd().isUseEmbeddedFallback()) {
            initEmbeddedMockProduction();
            log.info("External Mock Production PostgreSQL unavailable; initialized isolated embedded Mock Production DB at {}", effectiveJdbcUrl);
        }
    }

    private boolean tryConnectExternalPostgres() {
        String url = properties.getMockProd().getUrl();
        try {
            HikariConfig config = new HikariConfig();
            config.setJdbcUrl(url);
            config.setUsername(properties.getMockProd().getUsername());
            config.setPassword(properties.getMockProd().getPassword());
            config.setMaximumPoolSize(5);
            config.setConnectionTimeout(2000);
            config.setInitializationFailTimeout(2000);
            HikariDataSource ds = new HikariDataSource(config);
            try (Connection conn = ds.getConnection(); Statement stmt = conn.createStatement()) {
                stmt.execute("SELECT 1");
            }
            this.dataSource = ds;
            this.mode = "POSTGRES_DOCKER";
            this.effectiveJdbcUrl = url;
            return true;
        } catch (Exception ex) {
            log.debug("External mock-prod-db not reachable at {}: {}", url, ex.getMessage());
            return false;
        }
    }

    private void initEmbeddedMockProduction() {
        String url = "jdbc:h2:mem:shadowbase_mock_prod;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setDriverClassName("org.h2.Driver");
        config.setUsername("sa");
        config.setPassword("");
        config.setMaximumPoolSize(5);
        this.dataSource = new HikariDataSource(config);
        this.mode = "EMBEDDED_MOCK_PROD";
        this.effectiveJdbcUrl = url;

        try (Connection conn = dataSource.getConnection()) {
            schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/01-schema.sql"));
            schemaHelper.executeScriptStatements(conn, schemaHelper.loadClasspathSql("db/init/02-seed.sql"));
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to initialize embedded Mock Production DB", ex);
        }
    }

    @PreDestroy
    public void shutdown() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
        }
    }

    public String getMode() {
        return mode;
    }

    public String getEffectiveJdbcUrl() {
        return effectiveJdbcUrl;
    }

    public List<TableMetadata> inspectTables() {
        if (dataSource == null) {
            return List.of();
        }
        try (Connection conn = dataSource.getConnection()) {
            return schemaHelper.inspectSchema(conn);
        } catch (SQLException ex) {
            log.warn("Failed to inspect Mock Production schema: {}", ex.getMessage());
            return List.of();
        }
    }

    /**
     * Executes a genuine DML mutation on the Mock Production Database
     * and returns an authentic Debezium CDC event envelope JSON string.
     * Note: Test migrations NEVER execute against this database.
     */
    public EmittedCdcEvent executeMockProductionChange(String preferredTable, String preferredOp) {
        String table = normalizeTable(preferredTable);
        String op = normalizeOp(preferredOp);

        try (Connection conn = dataSource.getConnection()) {
            return switch (table) {
                case "customers" -> mutateCustomer(conn, op);
                case "payments" -> mutatePayment(conn, op);
                case "audit_logs" -> mutateAuditLog(conn, op);
                default -> mutateOrder(conn, op);
            };
        } catch (SQLException ex) {
            throw new IllegalStateException("Mock Production mutation failed: " + ex.getMessage(), ex);
        }
    }

    private EmittedCdcEvent mutateOrder(Connection conn, String op) throws SQLException {
        if ("u".equals(op)) {
            Map<String, Object> before = fetchAnyRow(conn, "orders");
            if (before != null) {
                long id = ((Number) before.get("id")).longValue();
                String newStatus = ORDER_STATUSES.get(ThreadLocalRandom.current().nextInt(ORDER_STATUSES.size()));
                String newAddr = SAMPLE_STREETS.get(ThreadLocalRandom.current().nextInt(SAMPLE_STREETS.size()));
                Timestamp now = Timestamp.from(Instant.now());
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE orders SET status = ?, shipping_address = ?, updated_at = ? WHERE id = ?")) {
                    ps.setString(1, newStatus);
                    ps.setString(2, newAddr);
                    ps.setTimestamp(3, now);
                    ps.setLong(4, id);
                    ps.executeUpdate();
                }
                Map<String, Object> after = new LinkedHashMap<>(before);
                after.put("status", newStatus);
                after.put("shipping_address", newAddr);
                after.put("updated_at", now.getTime());
                return wrapDebeziumEnvelope("orders", "u", before, after);
            }
        }

        if ("d".equals(op)) {
            // Pick a recent order without payments or delete audit_logs safely if FK blocks
            Map<String, Object> target = fetchDeletableOrder(conn);
            if (target != null) {
                long id = ((Number) target.get("id")).longValue();
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM orders WHERE id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
                return wrapDebeziumEnvelope("orders", "d", target, null);
            }
        }

        // Default INSERT into orders
        long customerId = pickExistingId(conn, "customers", 1L);
        double amount = Math.round((85.0 + ThreadLocalRandom.current().nextDouble(950.0)) * 100.0) / 100.0;
        String address = SAMPLE_STREETS.get(ThreadLocalRandom.current().nextInt(SAMPLE_STREETS.size()));
        String status = "PENDING";
        String notes = "Simulated prod checkout #" + ThreadLocalRandom.current().nextInt(1000, 9999);
        Timestamp now = Timestamp.from(Instant.now());

        long generatedId;
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO orders (customer_id, status, total_amount, shipping_address, notes, updated_at) VALUES (?, ?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, customerId);
            ps.setString(2, status);
            ps.setBigDecimal(3, java.math.BigDecimal.valueOf(amount));
            ps.setString(4, address);
            ps.setString(5, notes);
            ps.setTimestamp(6, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                generatedId = keys.getLong(1);
            }
        }

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", generatedId);
        after.put("customer_id", customerId);
        after.put("status", status);
        after.put("total_amount", amount);
        after.put("shipping_address", address);
        after.put("notes", notes);
        after.put("updated_at", now.getTime());
        return wrapDebeziumEnvelope("orders", "c", null, after);
    }

    private EmittedCdcEvent mutateCustomer(Connection conn, String op) throws SQLException {
        if ("u".equals(op)) {
            Map<String, Object> before = fetchAnyRow(conn, "customers");
            if (before != null) {
                long id = ((Number) before.get("id")).longValue();
                List<String> tiers = List.of("STANDARD", "PRO", "ENTERPRISE");
                String newTier = tiers.get(ThreadLocalRandom.current().nextInt(tiers.size()));
                String newPhone = "+1-415-555-" + ThreadLocalRandom.current().nextInt(1000, 9999);
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE customers SET tier = ?, phone = ? WHERE id = ?")) {
                    ps.setString(1, newTier);
                    ps.setString(2, newPhone);
                    ps.setLong(3, id);
                    ps.executeUpdate();
                }
                Map<String, Object> after = new LinkedHashMap<>(before);
                after.put("tier", newTier);
                after.put("phone", newPhone);
                return wrapDebeziumEnvelope("customers", "u", before, after);
            }
        }

        int suffix = ThreadLocalRandom.current().nextInt(10000, 99999);
        String email = "dev.user." + suffix + "@shadowtest.io";
        String fullName = "Prod User " + suffix;
        String tier = ThreadLocalRandom.current().nextBoolean() ? "PRO" : "ENTERPRISE";
        String phone = "+1-650-555-" + ThreadLocalRandom.current().nextInt(1000, 9999);
        Timestamp now = Timestamp.from(Instant.now());

        long generatedId;
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO customers (email, full_name, tier, phone, created_at) VALUES (?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, email);
            ps.setString(2, fullName);
            ps.setString(3, tier);
            ps.setString(4, phone);
            ps.setTimestamp(5, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                generatedId = keys.getLong(1);
            }
        }

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", generatedId);
        after.put("email", email);
        after.put("full_name", fullName);
        after.put("tier", tier);
        after.put("phone", phone);
        after.put("created_at", now.getTime());
        return wrapDebeziumEnvelope("customers", "c", null, after);
    }

    private EmittedCdcEvent mutatePayment(Connection conn, String op) throws SQLException {
        if ("u".equals(op)) {
            Map<String, Object> before = fetchAnyRow(conn, "payments");
            if (before != null) {
                long id = ((Number) before.get("id")).longValue();
                String newStatus = "SETTLED";
                Timestamp now = Timestamp.from(Instant.now());
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE payments SET status = ?, processed_at = ? WHERE id = ?")) {
                    ps.setString(1, newStatus);
                    ps.setTimestamp(2, now);
                    ps.setLong(3, id);
                    ps.executeUpdate();
                }
                Map<String, Object> after = new LinkedHashMap<>(before);
                after.put("status", newStatus);
                after.put("processed_at", now.getTime());
                return wrapDebeziumEnvelope("payments", "u", before, after);
            }
        }

        long orderId = pickExistingId(conn, "orders", 1L);
        List<String> methods = List.of("CORPORATE_CARD", "WIRE_TRANSFER", "ACH", "STRIPE_LINK");
        String method = methods.get(ThreadLocalRandom.current().nextInt(methods.size()));
        double amount = Math.round((50.0 + ThreadLocalRandom.current().nextDouble(600.0)) * 100.0) / 100.0;
        String status = ThreadLocalRandom.current().nextBoolean() ? "SETTLED" : "AUTHORIZED";
        Timestamp now = Timestamp.from(Instant.now());

        long generatedId;
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO payments (order_id, method, amount, status, processed_at) VALUES (?, ?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, orderId);
            ps.setString(2, method);
            ps.setBigDecimal(3, java.math.BigDecimal.valueOf(amount));
            ps.setString(4, status);
            ps.setTimestamp(5, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                generatedId = keys.getLong(1);
            }
        }

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", generatedId);
        after.put("order_id", orderId);
        after.put("method", method);
        after.put("amount", amount);
        after.put("status", status);
        after.put("processed_at", now.getTime());
        return wrapDebeziumEnvelope("payments", "c", null, after);
    }

    private EmittedCdcEvent mutateAuditLog(Connection conn, String op) throws SQLException {
        if ("d".equals(op)) {
            Map<String, Object> row = fetchAnyRow(conn, "audit_logs");
            if (row != null && ((Number) row.get("id")).longValue() > 1) {
                long id = ((Number) row.get("id")).longValue();
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM audit_logs WHERE id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
                return wrapDebeziumEnvelope("audit_logs", "d", row, null);
            }
        }

        String entity = List.of("ORDER", "CUSTOMER", "PAYMENT").get(ThreadLocalRandom.current().nextInt(3));
        String action = List.of("CREATED", "UPDATED", "VERIFIED").get(ThreadLocalRandom.current().nextInt(3));
        String summary = "Prod CDC event audit marker #" + ThreadLocalRandom.current().nextInt(1000, 9999);
        Timestamp now = Timestamp.from(Instant.now());

        long generatedId;
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO audit_logs (entity_name, action, payload_summary, created_at) VALUES (?, ?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, entity);
            ps.setString(2, action);
            ps.setString(3, summary);
            ps.setTimestamp(4, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                generatedId = keys.getLong(1);
            }
        }

        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", generatedId);
        after.put("entity_name", entity);
        after.put("action", action);
        after.put("payload_summary", summary);
        after.put("created_at", now.getTime());
        return wrapDebeziumEnvelope("audit_logs", "c", null, after);
    }

    private Map<String, Object> fetchAnyRow(Connection conn, String table) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT * FROM " + table + " ORDER BY id DESC LIMIT 5")) {
            List<Map<String, Object>> rows = new ArrayList<>();
            int colCount = rs.getMetaData().getColumnCount();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= colCount; i++) {
                    String colName = rs.getMetaData().getColumnLabel(i).toLowerCase(Locale.ROOT);
                    Object val = rs.getObject(i);
                    if (val instanceof Timestamp ts) {
                        val = ts.getTime();
                    }
                    row.put(colName, val);
                }
                rows.add(row);
            }
            if (rows.isEmpty()) {
                return null;
            }
            return rows.get(ThreadLocalRandom.current().nextInt(rows.size()));
        }
    }

    private Map<String, Object> fetchDeletableOrder(Connection conn) throws SQLException {
        String sql = "SELECT o.* FROM orders o WHERE NOT EXISTS (SELECT 1 FROM payments p WHERE p.order_id = o.id) ORDER BY o.id DESC LIMIT 1";
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            if (!rs.next()) {
                return null;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            int colCount = rs.getMetaData().getColumnCount();
            for (int i = 1; i <= colCount; i++) {
                String colName = rs.getMetaData().getColumnLabel(i).toLowerCase(Locale.ROOT);
                Object val = rs.getObject(i);
                if (val instanceof Timestamp ts) {
                    val = ts.getTime();
                }
                row.put(colName, val);
            }
            return row;
        }
    }

    private long pickExistingId(Connection conn, String table, long fallback) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT id FROM " + table + " ORDER BY id ASC LIMIT 5")) {
            List<Long> ids = new ArrayList<>();
            while (rs.next()) {
                ids.add(rs.getLong(1));
            }
            if (ids.isEmpty()) {
                return fallback;
            }
            return ids.get(ThreadLocalRandom.current().nextInt(ids.size()));
        }
    }

    private EmittedCdcEvent wrapDebeziumEnvelope(String table,
                                                 String op,
                                                 Map<String, Object> before,
                                                 Map<String, Object> after) {
        try {
            long tsMs = Instant.now().toEpochMilli();
            ObjectNode root = objectMapper.createObjectNode();

            ObjectNode schema = objectMapper.createObjectNode();
            schema.put("type", "struct");
            schema.put("name", "shadowbase.public." + table + ".Envelope");
            schema.put("optional", false);
            root.set("schema", schema);

            ObjectNode payload = objectMapper.createObjectNode();
            payload.set("before", before == null ? objectMapper.nullNode() : objectMapper.valueToTree(before));
            payload.set("after", after == null ? objectMapper.nullNode() : objectMapper.valueToTree(after));

            ObjectNode source = objectMapper.createObjectNode();
            source.put("version", "2.6.2.Final");
            source.put("connector", "postgresql");
            source.put("name", "shadowbase");
            source.put("ts_ms", tsMs);
            source.put("snapshot", "false");
            source.put("db", "mock_production");
            source.put("schema", "public");
            source.put("table", table);
            payload.set("source", source);

            payload.put("op", op);
            payload.put("ts_ms", tsMs);
            root.set("payload", payload);

            String topic = "shadowbase.public." + table;
            return new EmittedCdcEvent(topic, table, op, objectMapper.writeValueAsString(root));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to serialize Debezium CDC event", ex);
        }
    }

    private String normalizeTable(String preferredTable) {
        if (preferredTable == null || preferredTable.isBlank() || "AUTO".equalsIgnoreCase(preferredTable)) {
            List<String> pool = List.of("orders", "orders", "customers", "payments", "audit_logs");
            return pool.get(ThreadLocalRandom.current().nextInt(pool.size()));
        }
        return preferredTable.toLowerCase(Locale.ROOT).trim();
    }

    private String normalizeOp(String preferredOp) {
        if (preferredOp == null || preferredOp.isBlank() || "AUTO".equalsIgnoreCase(preferredOp)) {
            int roll = ThreadLocalRandom.current().nextInt(100);
            if (roll < 55) {
                return "c";
            } else if (roll < 90) {
                return "u";
            } else {
                return "d";
            }
        }
        return switch (preferredOp.toUpperCase(Locale.ROOT).trim()) {
            case "INSERT", "C" -> "c";
            case "UPDATE", "U" -> "u";
            case "DELETE", "D" -> "d";
            default -> "c";
        };
    }

    public record EmittedCdcEvent(
            String topic,
            String tableName,
            String op,
            String rawPayloadJson
    ) {
    }
}
