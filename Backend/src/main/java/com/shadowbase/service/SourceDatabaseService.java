package com.shadowbase.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.shadowbase.dto.EnvironmentResponse.TableMetadata;
import com.shadowbase.exception.ResourceNotFoundException;
import com.shadowbase.service.JdbcSchemaHelper.ForeignKeyInfo;
import com.shadowbase.service.MockProductionService.EmittedCdcEvent;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class SourceDatabaseService {

    private final JdbcSchemaHelper schemaHelper;
    private final ObjectMapper objectMapper;

    private final Map<String, SourceDatabaseCatalog> catalogs = new LinkedHashMap<>();
    private final Map<String, HikariDataSource> pools = new ConcurrentHashMap<>();

    public SourceDatabaseService(JdbcSchemaHelper schemaHelper, ObjectMapper objectMapper) {
        this.schemaHelper = schemaHelper;
        this.objectMapper = objectMapper;
    }

    @PostConstruct
    public void initializeFiveDatabases() {
        register(new SourceDatabaseCatalog(
                "ecommerce_db",
                "E-Commerce Core DB",
                "Minimal customer & order schema with foreign-key relationship",
                """
                CREATE TABLE customers (
                    id BIGSERIAL PRIMARY KEY,
                    name VARCHAR(100) NOT NULL,
                    email VARCHAR(150) NOT NULL UNIQUE,
                    tier VARCHAR(30) NOT NULL DEFAULT 'STANDARD'
                );
                CREATE TABLE orders (
                    id BIGSERIAL PRIMARY KEY,
                    customer_id BIGINT NOT NULL REFERENCES customers(id),
                    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
                    amount NUMERIC(10, 2) NOT NULL,
                    shipping_address VARCHAR(200) NOT NULL
                );
                """,
                """
                INSERT INTO customers (name, email, tier) VALUES
                    ('Alice Mercer', 'alice@shop.io', 'ENTERPRISE'),
                    ('Marcus Chen', 'marcus@shop.io', 'PRO'),
                    ('Priya Nair', 'priya@shop.io', 'STANDARD'),
                    ('Diego Silva', 'diego@shop.io', 'PRO');
                INSERT INTO orders (customer_id, status, amount, shipping_address) VALUES
                    (1, 'CONFIRMED', 249.00, '100 Market St, San Francisco, CA'),
                    (2, 'PROCESSING', 149.50, '400 Pine St, Seattle, WA'),
                    (3, 'SHIPPED', 89.00, '350 5th Ave, New York, NY'),
                    (4, 'PENDING', 310.00, '301 Congress Ave, Austin, TX');
                """,
                """
                -- Step 2 Updated Schema for ecommerce_db
                ALTER TABLE customers ADD COLUMN loyalty_points INT DEFAULT 0;
                ALTER TABLE orders ADD COLUMN priority VARCHAR(20) DEFAULT 'NORMAL';
                CREATE INDEX idx_orders_status ON orders (status);
                """,
                List.of("customers", "orders")
        ));

        register(new SourceDatabaseCatalog(
                "banking_db",
                "Digital Banking Ledger DB",
                "Minimal accounts & ledger transactions schema",
                """
                CREATE TABLE accounts (
                    id BIGSERIAL PRIMARY KEY,
                    account_no VARCHAR(32) NOT NULL UNIQUE,
                    holder_name VARCHAR(120) NOT NULL,
                    balance NUMERIC(12, 2) NOT NULL
                );
                CREATE TABLE transactions (
                    id BIGSERIAL PRIMARY KEY,
                    account_id BIGINT NOT NULL REFERENCES accounts(id),
                    tx_type VARCHAR(20) NOT NULL,
                    amount NUMERIC(12, 2) NOT NULL
                );
                """,
                """
                INSERT INTO accounts (account_no, holder_name, balance) VALUES
                    ('ACC-1001', 'Elena Rostova', 14500.00),
                    ('ACC-1002', 'David Kim', 8240.50),
                    ('ACC-1003', 'Sara Patel', 22100.00),
                    ('ACC-1004', 'Liam OConnor', 5400.25);
                INSERT INTO transactions (account_id, tx_type, amount) VALUES
                    (1, 'CREDIT', 1200.00),
                    (2, 'DEBIT', 320.50),
                    (3, 'CREDIT', 4500.00),
                    (4, 'DEBIT', 150.00);
                """,
                """
                -- Step 2 Updated Schema for banking_db
                ALTER TABLE accounts ADD COLUMN account_status VARCHAR(20) DEFAULT 'ACTIVE';
                ALTER TABLE transactions ADD COLUMN reference_code VARCHAR(64) DEFAULT 'SYS-AUTO';
                CREATE INDEX idx_tx_account ON transactions (account_id);
                """,
                List.of("accounts", "transactions")
        ));

        register(new SourceDatabaseCatalog(
                "healthcare_db",
                "Clinic & Patient Records DB",
                "Minimal patients & appointments schema",
                """
                CREATE TABLE patients (
                    id BIGSERIAL PRIMARY KEY,
                    mrn VARCHAR(30) NOT NULL UNIQUE,
                    full_name VARCHAR(120) NOT NULL,
                    blood_group VARCHAR(10) NOT NULL
                );
                CREATE TABLE appointments (
                    id BIGSERIAL PRIMARY KEY,
                    patient_id BIGINT NOT NULL REFERENCES patients(id),
                    doctor_name VARCHAR(100) NOT NULL,
                    status VARCHAR(30) NOT NULL
                );
                """,
                """
                INSERT INTO patients (mrn, full_name, blood_group) VALUES
                    ('MRN-501', 'Nora Jenkins', 'O+'),
                    ('MRN-502', 'Arjun Mehta', 'A+'),
                    ('MRN-503', 'Maya Lin', 'B+'),
                    ('MRN-504', 'Lucas Weber', 'AB-');
                INSERT INTO appointments (patient_id, doctor_name, status) VALUES
                    (1, 'Dr. Kapoor', 'SCHEDULED'),
                    (2, 'Dr. Alvarez', 'CHECKED_IN'),
                    (3, 'Dr. Brooks', 'COMPLETED'),
                    (4, 'Dr. Kapoor', 'SCHEDULED');
                """,
                """
                -- Step 2 Updated Schema for healthcare_db
                ALTER TABLE patients ADD COLUMN insurance_tier VARCHAR(30) DEFAULT 'GENERAL';
                ALTER TABLE appointments ADD COLUMN triage_priority VARCHAR(20) DEFAULT 'ROUTINE';
                """,
                List.of("patients", "appointments")
        ));

        register(new SourceDatabaseCatalog(
                "inventory_db",
                "Warehouse & Stock DB",
                "Minimal suppliers & warehouse items schema",
                """
                CREATE TABLE suppliers (
                    id BIGSERIAL PRIMARY KEY,
                    code VARCHAR(24) NOT NULL UNIQUE,
                    company_name VARCHAR(120) NOT NULL,
                    region VARCHAR(50) NOT NULL
                );
                CREATE TABLE items (
                    id BIGSERIAL PRIMARY KEY,
                    supplier_id BIGINT NOT NULL REFERENCES suppliers(id),
                    sku VARCHAR(40) NOT NULL UNIQUE,
                    qty INT NOT NULL
                );
                """,
                """
                INSERT INTO suppliers (code, company_name, region) VALUES
                    ('SUP-01', 'Apex Hardware', 'US-WEST'),
                    ('SUP-02', 'Nordic Optics', 'EU-NORTH'),
                    ('SUP-03', 'Kanto Parts', 'APAC');
                INSERT INTO items (supplier_id, sku, qty) VALUES
                    (1, 'SKU-101', 120),
                    (1, 'SKU-102', 45),
                    (2, 'SKU-201', 80),
                    (3, 'SKU-301', 210);
                """,
                """
                -- Step 2 Updated Schema for inventory_db
                ALTER TABLE items ADD COLUMN reorder_level INT DEFAULT 15;
                ALTER TABLE suppliers ADD COLUMN active BOOLEAN DEFAULT TRUE;
                """,
                List.of("suppliers", "items")
        ));

        register(new SourceDatabaseCatalog(
                "hr_payroll_db",
                "Employee & Payroll DB",
                "Minimal departments & employees salary schema",
                """
                CREATE TABLE departments (
                    id BIGSERIAL PRIMARY KEY,
                    dept_code VARCHAR(20) NOT NULL UNIQUE,
                    dept_name VARCHAR(100) NOT NULL
                );
                CREATE TABLE employees (
                    id BIGSERIAL PRIMARY KEY,
                    dept_id BIGINT NOT NULL REFERENCES departments(id),
                    full_name VARCHAR(120) NOT NULL,
                    role VARCHAR(60) NOT NULL,
                    salary NUMERIC(10, 2) NOT NULL
                );
                """,
                """
                INSERT INTO departments (dept_code, dept_name) VALUES
                    ('ENG', 'Platform Engineering'),
                    ('DATA', 'Data Infrastructure'),
                    ('OPS', 'Cloud Operations');
                INSERT INTO employees (dept_id, full_name, role, salary) VALUES
                    (1, 'Grace Hopper', 'Principal Engineer', 185000.00),
                    (1, 'Alan Turing', 'Staff Architect', 178000.00),
                    (2, 'Ada Lovelace', 'Lead Data Engineer', 172000.00),
                    (3, 'Linus Varma', 'SRE Lead', 162000.00);
                """,
                """
                -- Step 2 Updated Schema for hr_payroll_db
                ALTER TABLE employees ADD COLUMN work_mode VARCHAR(20) DEFAULT 'HYBRID';
                ALTER TABLE departments ADD COLUMN cost_center VARCHAR(30) DEFAULT 'CC-100';
                """,
                List.of("departments", "employees")
        ));
    }

    private void register(SourceDatabaseCatalog catalog) {
        String jdbcUrl = "jdbc:h2:mem:src_" + catalog.key()
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1";
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(jdbcUrl);
        config.setDriverClassName("org.h2.Driver");
        config.setUsername("sa");
        config.setPassword("");
        config.setMinimumIdle(1);
        config.setMaximumPoolSize(4);

        HikariDataSource ds = new HikariDataSource(config);
        try (Connection conn = ds.getConnection()) {
            schemaHelper.executeScriptStatements(conn, catalog.baselineSchemaSql());
            schemaHelper.executeScriptStatements(conn, catalog.seedDataSql());
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed initializing source DB " + catalog.key(), ex);
        }

        catalogs.put(catalog.key(), catalog);
        pools.put(catalog.key(), ds);
    }

    @PreDestroy
    public void shutdown() {
        pools.values().forEach(ds -> {
            if (ds != null && !ds.isClosed()) {
                ds.close();
            }
        });
        pools.clear();
    }

    public List<SourceDatabaseSummary> listSourceDatabases() {
        return catalogs.values().stream()
                .map(this::buildSummary)
                .toList();
    }

    public List<SourceDatabaseDetail> getAllSourceDatabaseDetails() {
        return catalogs.keySet().stream()
                .map(this::getSourceDatabaseDetail)
                .toList();
    }

    public SourceDatabaseDetail getSourceDatabaseDetail(String key) {
        SourceDatabaseCatalog catalog = requireCatalog(key);
        try (Connection conn = getConnection(key)) {
            List<TableMetadata> tables = schemaHelper.inspectSchema(conn);
            List<String> names = tables.stream().map(TableMetadata::tableName).toList();
            List<ForeignKeyInfo> fks = schemaHelper.inspectForeignKeys(conn, names);
            Map<String, List<String>> pks = schemaHelper.inspectPrimaryKeys(conn, names);
            Map<String, List<Map<String, Object>>> sampleData = new LinkedHashMap<>();
            for (String table : names) {
                sampleData.put(table, schemaHelper.fetchSampleRows(conn, table, 10));
            }
            return new SourceDatabaseDetail(
                    catalog.key(),
                    catalog.displayName(),
                    catalog.description(),
                    "jdbc:h2:mem:src_" + catalog.key() + " (PostgreSQL Mode)",
                    tables,
                    fks,
                    pks,
                    sampleData,
                    catalog.defaultMigrationSql()
            );
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed inspecting source database " + key + ": " + ex.getMessage(), ex);
        }
    }

    public SourceDatabaseCatalog requireCatalog(String key) {
        SourceDatabaseCatalog catalog = catalogs.get(key);
        if (catalog == null) {
            throw new ResourceNotFoundException("Unknown source database: " + key);
        }
        return catalog;
    }

    public Connection getConnection(String key) throws SQLException {
        HikariDataSource ds = pools.get(key);
        if (ds == null) {
            throw new ResourceNotFoundException("No connection pool for source database: " + key);
        }
        return ds.getConnection();
    }

    /**
     * Executes a real INSERT/UPDATE/DELETE change on the specified Source Database
     * and returns an authentic Debezium CDC event envelope for Step 4 synchronization.
     */
    public EmittedCdcEvent executeSourceMutation(String dbKey, String requestedOp) {
        requireCatalog(dbKey);
        String op = requestedOp == null ? "AUTO" : requestedOp.toUpperCase(Locale.ROOT);
        if ("AUTO".equals(op)) {
            int r = ThreadLocalRandom.current().nextInt(100);
            op = r < 60 ? "INSERT" : (r < 90 ? "UPDATE" : "DELETE");
        }
        try (Connection conn = getConnection(dbKey)) {
            return switch (dbKey) {
                case "banking_db" -> mutateBanking(conn, op);
                case "healthcare_db" -> mutateHealthcare(conn, op);
                case "inventory_db" -> mutateInventory(conn, op);
                case "hr_payroll_db" -> mutateHr(conn, op);
                default -> mutateEcommerce(conn, op);
            };
        } catch (SQLException ex) {
            throw new IllegalStateException("Source mutation failed on " + dbKey + ": " + ex.getMessage(), ex);
        }
    }

    private EmittedCdcEvent mutateEcommerce(Connection conn, String op) throws SQLException {
        if ("UPDATE".equals(op)) {
            Map<String, Object> before = fetchLastRow(conn, "orders");
            if (before != null) {
                long id = ((Number) before.get("id")).longValue();
                String status = List.of("CONFIRMED", "PACKED", "SHIPPED", "DELIVERED").get(ThreadLocalRandom.current().nextInt(4));
                try (PreparedStatement ps = conn.prepareStatement("UPDATE orders SET status = ? WHERE id = ?")) {
                    ps.setString(1, status);
                    ps.setLong(2, id);
                    ps.executeUpdate();
                }
                Map<String, Object> after = new LinkedHashMap<>(before);
                after.put("status", status);
                return envelope("ecommerce_db", "orders", "u", before, after);
            }
        }
        if ("DELETE".equals(op)) {
            Map<String, Object> row = fetchDeletableRow(conn, "orders", 4L);
            if (row != null) {
                long id = ((Number) row.get("id")).longValue();
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM orders WHERE id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
                return envelope("ecommerce_db", "orders", "d", row, null);
            }
        }
        long custId = pickFirstId(conn, "customers");
        double amt = Math.round((50 + ThreadLocalRandom.current().nextDouble(400)) * 100.0) / 100.0;
        String addr = "742 Evergreen Terrace, Austin, TX";
        long newId = insertReturningId(conn,
                "INSERT INTO orders (customer_id, status, amount, shipping_address) VALUES (?, ?, ?, ?)",
                ps -> {
                    ps.setLong(1, custId);
                    ps.setString(2, "PENDING");
                    ps.setBigDecimal(3, BigDecimal.valueOf(amt));
                    ps.setString(4, addr);
                });
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", newId);
        after.put("customer_id", custId);
        after.put("status", "PENDING");
        after.put("amount", amt);
        after.put("shipping_address", addr);
        return envelope("ecommerce_db", "orders", "c", null, after);
    }

    private EmittedCdcEvent mutateBanking(Connection conn, String op) throws SQLException {
        if ("UPDATE".equals(op)) {
            Map<String, Object> before = fetchLastRow(conn, "accounts");
            if (before != null) {
                long id = ((Number) before.get("id")).longValue();
                double nextBal = Math.round((((Number) before.get("balance")).doubleValue() + 250.0) * 100.0) / 100.0;
                try (PreparedStatement ps = conn.prepareStatement("UPDATE accounts SET balance = ? WHERE id = ?")) {
                    ps.setBigDecimal(1, BigDecimal.valueOf(nextBal));
                    ps.setLong(2, id);
                    ps.executeUpdate();
                }
                Map<String, Object> after = new LinkedHashMap<>(before);
                after.put("balance", nextBal);
                return envelope("banking_db", "accounts", "u", before, after);
            }
        }
        if ("DELETE".equals(op)) {
            Map<String, Object> row = fetchDeletableRow(conn, "transactions", 4L);
            if (row != null) {
                long id = ((Number) row.get("id")).longValue();
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM transactions WHERE id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
                return envelope("banking_db", "transactions", "d", row, null);
            }
        }
        long accId = pickFirstId(conn, "accounts");
        double amt = Math.round((100 + ThreadLocalRandom.current().nextDouble(900)) * 100.0) / 100.0;
        String txType = ThreadLocalRandom.current().nextBoolean() ? "CREDIT" : "DEBIT";
        long newId = insertReturningId(conn,
                "INSERT INTO transactions (account_id, tx_type, amount) VALUES (?, ?, ?)",
                ps -> {
                    ps.setLong(1, accId);
                    ps.setString(2, txType);
                    ps.setBigDecimal(3, BigDecimal.valueOf(amt));
                });
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", newId);
        after.put("account_id", accId);
        after.put("tx_type", txType);
        after.put("amount", amt);
        return envelope("banking_db", "transactions", "c", null, after);
    }

    private EmittedCdcEvent mutateHealthcare(Connection conn, String op) throws SQLException {
        if ("UPDATE".equals(op)) {
            Map<String, Object> before = fetchLastRow(conn, "appointments");
            if (before != null) {
                long id = ((Number) before.get("id")).longValue();
                String status = List.of("CHECKED_IN", "IN_CONSULT", "COMPLETED").get(ThreadLocalRandom.current().nextInt(3));
                try (PreparedStatement ps = conn.prepareStatement("UPDATE appointments SET status = ? WHERE id = ?")) {
                    ps.setString(1, status);
                    ps.setLong(2, id);
                    ps.executeUpdate();
                }
                Map<String, Object> after = new LinkedHashMap<>(before);
                after.put("status", status);
                return envelope("healthcare_db", "appointments", "u", before, after);
            }
        }
        if ("DELETE".equals(op)) {
            Map<String, Object> row = fetchDeletableRow(conn, "appointments", 4L);
            if (row != null) {
                long id = ((Number) row.get("id")).longValue();
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM appointments WHERE id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
                return envelope("healthcare_db", "appointments", "d", row, null);
            }
        }
        long patientId = pickFirstId(conn, "patients");
        String doc = List.of("Dr. Kapoor", "Dr. Alvarez", "Dr. Brooks").get(ThreadLocalRandom.current().nextInt(3));
        long newId = insertReturningId(conn,
                "INSERT INTO appointments (patient_id, doctor_name, status) VALUES (?, ?, ?)",
                ps -> {
                    ps.setLong(1, patientId);
                    ps.setString(2, doc);
                    ps.setString(3, "SCHEDULED");
                });
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", newId);
        after.put("patient_id", patientId);
        after.put("doctor_name", doc);
        after.put("status", "SCHEDULED");
        return envelope("healthcare_db", "appointments", "c", null, after);
    }

    private EmittedCdcEvent mutateInventory(Connection conn, String op) throws SQLException {
        if ("UPDATE".equals(op)) {
            Map<String, Object> before = fetchLastRow(conn, "items");
            if (before != null) {
                long id = ((Number) before.get("id")).longValue();
                int nextQty = ((Number) before.get("qty")).intValue() + 10;
                try (PreparedStatement ps = conn.prepareStatement("UPDATE items SET qty = ? WHERE id = ?")) {
                    ps.setInt(1, nextQty);
                    ps.setLong(2, id);
                    ps.executeUpdate();
                }
                Map<String, Object> after = new LinkedHashMap<>(before);
                after.put("qty", nextQty);
                return envelope("inventory_db", "items", "u", before, after);
            }
        }
        if ("DELETE".equals(op)) {
            Map<String, Object> row = fetchDeletableRow(conn, "items", 4L);
            if (row != null) {
                long id = ((Number) row.get("id")).longValue();
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM items WHERE id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
                return envelope("inventory_db", "items", "d", row, null);
            }
        }
        long supId = pickFirstId(conn, "suppliers");
        String sku = "SKU-" + ThreadLocalRandom.current().nextInt(1000, 9999);
        int qty = ThreadLocalRandom.current().nextInt(10, 150);
        long newId = insertReturningId(conn,
                "INSERT INTO items (supplier_id, sku, qty) VALUES (?, ?, ?)",
                ps -> {
                    ps.setLong(1, supId);
                    ps.setString(2, sku);
                    ps.setInt(3, qty);
                });
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", newId);
        after.put("supplier_id", supId);
        after.put("sku", sku);
        after.put("qty", qty);
        return envelope("inventory_db", "items", "c", null, after);
    }

    private EmittedCdcEvent mutateHr(Connection conn, String op) throws SQLException {
        if ("UPDATE".equals(op)) {
            Map<String, Object> before = fetchLastRow(conn, "employees");
            if (before != null) {
                long id = ((Number) before.get("id")).longValue();
                double nextSalary = ((Number) before.get("salary")).doubleValue() + 2500.0;
                try (PreparedStatement ps = conn.prepareStatement("UPDATE employees SET salary = ? WHERE id = ?")) {
                    ps.setBigDecimal(1, BigDecimal.valueOf(nextSalary));
                    ps.setLong(2, id);
                    ps.executeUpdate();
                }
                Map<String, Object> after = new LinkedHashMap<>(before);
                after.put("salary", nextSalary);
                return envelope("hr_payroll_db", "employees", "u", before, after);
            }
        }
        if ("DELETE".equals(op)) {
            Map<String, Object> row = fetchDeletableRow(conn, "employees", 4L);
            if (row != null) {
                long id = ((Number) row.get("id")).longValue();
                try (PreparedStatement ps = conn.prepareStatement("DELETE FROM employees WHERE id = ?")) {
                    ps.setLong(1, id);
                    ps.executeUpdate();
                }
                return envelope("hr_payroll_db", "employees", "d", row, null);
            }
        }
        long deptId = pickFirstId(conn, "departments");
        int n = ThreadLocalRandom.current().nextInt(100, 999);
        String name = "Engineer #" + n;
        String role = "Cloud Engineer";
        double salary = 145000.00;
        long newId = insertReturningId(conn,
                "INSERT INTO employees (dept_id, full_name, role, salary) VALUES (?, ?, ?, ?)",
                ps -> {
                    ps.setLong(1, deptId);
                    ps.setString(2, name);
                    ps.setString(3, role);
                    ps.setBigDecimal(4, BigDecimal.valueOf(salary));
                });
        Map<String, Object> after = new LinkedHashMap<>();
        after.put("id", newId);
        after.put("dept_id", deptId);
        after.put("full_name", name);
        after.put("role", role);
        after.put("salary", salary);
        return envelope("hr_payroll_db", "employees", "c", null, after);
    }

    private SourceDatabaseSummary buildSummary(SourceDatabaseCatalog catalog) {
        try (Connection conn = getConnection(catalog.key())) {
            List<TableMetadata> tables = schemaHelper.inspectSchema(conn);
            List<String> names = tables.stream().map(TableMetadata::tableName).toList();
            List<ForeignKeyInfo> fks = schemaHelper.inspectForeignKeys(conn, names);
            long totalRows = tables.stream().mapToLong(TableMetadata::rowCount).sum();
            return new SourceDatabaseSummary(
                    catalog.key(),
                    catalog.displayName(),
                    catalog.description(),
                    tables.size(),
                    totalRows,
                    fks.size(),
                    tables,
                    fks,
                    catalog.defaultMigrationSql()
            );
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed summarizing " + catalog.key(), ex);
        }
    }

    private Map<String, Object> fetchLastRow(Connection conn, String table) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT * FROM " + table + " ORDER BY id DESC LIMIT 3")) {
            int cols = rs.getMetaData().getColumnCount();
            while (rs.next()) {
                Map<String, Object> r = new LinkedHashMap<>();
                for (int i = 1; i <= cols; i++) {
                    r.put(rs.getMetaData().getColumnLabel(i).toLowerCase(Locale.ROOT), rs.getObject(i));
                }
                rows.add(r);
            }
        }
        return rows.isEmpty() ? null : rows.get(ThreadLocalRandom.current().nextInt(rows.size()));
    }

    private Map<String, Object> fetchDeletableRow(Connection conn, String table, long minIdExclusive) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT * FROM " + table + " WHERE id > " + minIdExclusive + " ORDER BY id DESC LIMIT 1")) {
            if (!rs.next()) {
                return null;
            }
            Map<String, Object> r = new LinkedHashMap<>();
            int cols = rs.getMetaData().getColumnCount();
            for (int i = 1; i <= cols; i++) {
                r.put(rs.getMetaData().getColumnLabel(i).toLowerCase(Locale.ROOT), rs.getObject(i));
            }
            return r;
        }
    }

    private long pickFirstId(Connection conn, String table) throws SQLException {
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT id FROM " + table + " ORDER BY id ASC LIMIT 1")) {
            return rs.next() ? rs.getLong(1) : 1L;
        }
    }

    private long insertReturningId(Connection conn, String sql, SqlBinder binder) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            binder.bind(ps);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private EmittedCdcEvent envelope(String dbName,
                                   String table,
                                   String op,
                                   Map<String, Object> before,
                                   Map<String, Object> after) {
        try {
            long ts = System.currentTimeMillis();
            ObjectNode root = objectMapper.createObjectNode();
            ObjectNode payload = objectMapper.createObjectNode();
            payload.set("before", before == null ? objectMapper.nullNode() : objectMapper.valueToTree(before));
            payload.set("after", after == null ? objectMapper.nullNode() : objectMapper.valueToTree(after));
            ObjectNode source = objectMapper.createObjectNode();
            source.put("connector", "postgresql");
            source.put("db", dbName);
            source.put("schema", "public");
            source.put("table", table);
            source.put("ts_ms", ts);
            payload.set("source", source);
            payload.put("op", op);
            payload.put("ts_ms", ts);
            root.set("payload", payload);
            return new EmittedCdcEvent("shadowbase." + dbName + "." + table, table, op, objectMapper.writeValueAsString(root));
        } catch (Exception ex) {
            throw new IllegalStateException("Failed building CDC event", ex);
        }
    }

    @FunctionalInterface
    private interface SqlBinder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    public record SourceDatabaseCatalog(
            String key,
            String displayName,
            String description,
            String baselineSchemaSql,
            String seedDataSql,
            String defaultMigrationSql,
            List<String> tableNames
    ) {
    }

    public record SourceDatabaseSummary(
            String key,
            String displayName,
            String description,
            int tableCount,
            long totalRows,
            int foreignKeyCount,
            List<TableMetadata> tables,
            List<ForeignKeyInfo> foreignKeys,
            String defaultMigrationSql
    ) {
    }

    public record SourceDatabaseDetail(
            String key,
            String displayName,
            String description,
            String jdbcUrl,
            List<TableMetadata> tables,
            List<ForeignKeyInfo> foreignKeys,
            Map<String, List<String>> primaryKeys,
            Map<String, List<Map<String, Object>>> sampleRows,
            String defaultMigrationSql
    ) {
    }
}
