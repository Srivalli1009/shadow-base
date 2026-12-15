package com.shadowbase.service;

import com.shadowbase.dto.SaveScriptRequest;
import com.shadowbase.dto.SqlAnalysisResponse;
import com.shadowbase.exception.ResourceNotFoundException;
import com.shadowbase.model.MigrationScript;
import com.shadowbase.parser.SqlAnalysisService;
import com.shadowbase.repository.MigrationScriptRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ScriptManagementService implements CommandLineRunner {

    private final MigrationScriptRepository repository;
    private final SqlAnalysisService sqlAnalysisService;

    public ScriptManagementService(MigrationScriptRepository repository,
                                   SqlAnalysisService sqlAnalysisService) {
        this.repository = repository;
        this.sqlAnalysisService = sqlAnalysisService;
    }

    @Override
    public void run(String... args) {
        if (repository.count() == 0) {
            seedStarterScripts();
        }
    }

    public List<MigrationScript> getAllScripts() {
        return repository.findAllByOrderByUpdatedAtDesc();
    }

    public MigrationScript getScript(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Migration script not found with id: " + id));
    }

    public MigrationScript createScript(SaveScriptRequest request) {
        String trimmedName = request.name().trim();
        repository.findByNameIgnoreCase(trimmedName).ifPresent(existing -> {
            throw new IllegalArgumentException("A script named '" + trimmedName + "' already exists.");
        });

        SqlAnalysisResponse analysis = sqlAnalysisService.analyze(request.sqlContent());

        MigrationScript script = new MigrationScript();
        script.setName(trimmedName);
        script.setDescription(request.description());
        script.setSqlContent(request.sqlContent());
        script.setTags(request.tags());
        script.setLastRiskLevel(analysis.overallRiskLevel());
        return repository.save(script);
    }

    public MigrationScript updateScript(Long id, SaveScriptRequest request) {
        MigrationScript script = getScript(id);
        String trimmedName = request.name().trim();
        repository.findByNameIgnoreCase(trimmedName).ifPresent(existing -> {
            if (!existing.getId().equals(id)) {
                throw new IllegalArgumentException("Another script named '" + trimmedName + "' already exists.");
            }
        });

        SqlAnalysisResponse analysis = sqlAnalysisService.analyze(request.sqlContent());

        script.setName(trimmedName);
        script.setDescription(request.description());
        script.setSqlContent(request.sqlContent());
        script.setTags(request.tags());
        script.setLastRiskLevel(analysis.overallRiskLevel());
        return repository.save(script);
    }

    public void deleteScript(Long id) {
        MigrationScript script = getScript(id);
        repository.delete(script);
    }

    public String formatExportFilename(MigrationScript script) {
        String base = script.getName()
                .trim()
                .replaceAll("[^a-zA-Z0-9._-]", "_");
        if (!base.toLowerCase().endsWith(".sql")) {
            base = base + ".sql";
        }
        return base;
    }

    private void seedStarterScripts() {
        createStarter(
                "V1__add_customer_loyalty_points.sql",
                "Zero-downtime additive migration: adds nullable loyalty_points with default 0 and an index on tier.",
                """
                -- Safe Zero-Downtime Additive Migration
                ALTER TABLE customers ADD COLUMN loyalty_points INT DEFAULT 0;
                CREATE INDEX idx_customers_tier ON customers (tier);
                """,
                "safe,additive,customers"
        );
        createStarter(
                "V2__drop_orders_shipping_address_BREAKING.sql",
                "Demonstrates breaking change detection: drops orders.shipping_address while production CDC events still emit it.",
                """
                -- WARNING: Breaking Migration Demo
                -- Dropping shipping_address causes incoming CDC INSERT/UPDATE traffic on orders to fail!
                ALTER TABLE orders DROP COLUMN shipping_address;
                """,
                "breaking,drop-column,orders"
        );
        createStarter(
                "V3__add_not_null_currency_without_default.sql",
                "Demonstrates NOT NULL constraint risk: new required column without DEFAULT breaks existing CDC inserts.",
                """
                -- WARNING: High-Risk Constraint Migration
                ALTER TABLE payments ADD COLUMN currency_code VARCHAR(3) NOT NULL;
                """,
                "risk,constraint,payments"
        );
        createStarter(
                "V4__create_order_shipments_table.sql",
                "Safe new feature table creation with foreign key reference to orders.",
                """
                -- Safe New Table Migration
                CREATE TABLE IF NOT EXISTS order_shipments (
                    id BIGSERIAL PRIMARY KEY,
                    order_id BIGINT NOT NULL REFERENCES orders(id),
                    carrier VARCHAR(80) NOT NULL,
                    tracking_number VARCHAR(120) NOT NULL,
                    shipped_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                );
                """,
                "safe,new-table,orders"
        );
        createStarter(
                "V5__drop_payments_table_CRITICAL.sql",
                "Critical destructive operation demo: dropping an active production table.",
                """
                -- CRITICAL: Destructive Migration Demo
                DROP TABLE payments;
                """,
                "critical,drop-table,payments"
        );
    }

    private void createStarter(String name, String description, String sql, String tags) {
        SqlAnalysisResponse analysis = sqlAnalysisService.analyze(sql);
        MigrationScript script = new MigrationScript();
        script.setName(name);
        script.setDescription(description);
        script.setSqlContent(sql);
        script.setTags(tags);
        script.setLastRiskLevel(analysis.overallRiskLevel());
        repository.save(script);
    }
}
