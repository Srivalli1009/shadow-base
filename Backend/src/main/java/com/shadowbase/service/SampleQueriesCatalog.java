package com.shadowbase.service;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
public class SampleQueriesCatalog {

    public Map<String, List<SampleQuery>> getSamplesByDatabase() {
        return Map.of(
                "ecommerce_db", List.of(
                        new SampleQuery("e1", "Drop shipping_address (Affects Main Table)", "RISKY", "HIGH",
                                "ALTER TABLE orders DROP COLUMN shipping_address;",
                                "Breaks production CDC INSERT/UPDATE payloads on main 'orders' table."),
                        new SampleQuery("e2", "Drop main orders table", "RISKY", "CRITICAL",
                                "DROP TABLE orders;",
                                "Destroys main 'orders' table and breaks active foreign keys & CDC replay."),
                        new SampleQuery("e3", "Add NOT NULL tax_id without DEFAULT", "RISKY", "HIGH",
                                "ALTER TABLE customers ADD COLUMN tax_id VARCHAR(32) NOT NULL;",
                                "Rejects incoming CDC inserts on 'customers' lacking tax_id."),
                        new SampleQuery("e4", "Unbounded DELETE on orders", "RISKY", "HIGH",
                                "DELETE FROM orders;",
                                "Deletes all rows from main 'orders' table without WHERE clause."),
                        new SampleQuery("e5", "Add loyalty_points with DEFAULT 0", "SAFE", "SAFE",
                                "ALTER TABLE customers ADD COLUMN IF NOT EXISTS loyalty_points INT DEFAULT 0;",
                                "Zero-downtime backwards-compatible column addition."),
                        new SampleQuery("e6", "Create index on orders(status)", "SAFE", "LOW",
                                "CREATE INDEX IF NOT EXISTS idx_orders_status ON orders (status);",
                                "Improves status lookup performance safely."),
                        new SampleQuery("e7", "Inspect customers & orders join", "SAFE", "SAFE",
                                "SELECT c.id, c.name, c.tier, o.status, o.amount FROM customers c JOIN orders o ON o.customer_id = c.id;",
                                "Read-only query across main tables."),
                        new SampleQuery("e8", "Create order_notes extension table", "SAFE", "SAFE",
                                "CREATE TABLE IF NOT EXISTS order_notes (id BIGSERIAL PRIMARY KEY, order_id BIGINT REFERENCES orders(id), note VARCHAR(255));",
                                "Safe additive table migration.")
                ),
                "banking_db", List.of(
                        new SampleQuery("b1", "Drop balance column on accounts", "RISKY", "HIGH",
                                "ALTER TABLE accounts DROP COLUMN balance;",
                                "Breaks main 'accounts' ledger updates and CDC replay."),
                        new SampleQuery("b2", "Drop main transactions table", "RISKY", "CRITICAL",
                                "DROP TABLE transactions;",
                                "Destroys ledger 'transactions' table."),
                        new SampleQuery("b3", "Add NOT NULL kyc_code without DEFAULT", "RISKY", "HIGH",
                                "ALTER TABLE accounts ADD COLUMN kyc_code VARCHAR(20) NOT NULL;",
                                "Rejects existing CDC writes missing kyc_code."),
                        new SampleQuery("b4", "Add account_status with DEFAULT ACTIVE", "SAFE", "SAFE",
                                "ALTER TABLE accounts ADD COLUMN IF NOT EXISTS account_status VARCHAR(20) DEFAULT 'ACTIVE';",
                                "Safe additive schema evolution."),
                        new SampleQuery("b5", "Create index on transactions(account_id)", "SAFE", "LOW",
                                "CREATE INDEX IF NOT EXISTS idx_tx_account ON transactions (account_id);",
                                "Speeds up ledger account history queries."),
                        new SampleQuery("b6", "Query account balances & transactions", "SAFE", "SAFE",
                                "SELECT a.account_no, a.holder_name, a.balance, t.tx_type, t.amount FROM accounts a JOIN transactions t ON t.account_id = a.id;",
                                "Read-only verification query.")
                ),
                "healthcare_db", List.of(
                        new SampleQuery("h1", "Drop blood_group on patients", "RISKY", "HIGH",
                                "ALTER TABLE patients DROP COLUMN blood_group;",
                                "Drops critical clinical column and breaks CDC replay on 'patients'."),
                        new SampleQuery("h2", "Drop appointments table", "RISKY", "CRITICAL",
                                "DROP TABLE appointments;",
                                "Removes main 'appointments' table."),
                        new SampleQuery("h3", "Add insurance_tier with DEFAULT GENERAL", "SAFE", "SAFE",
                                "ALTER TABLE patients ADD COLUMN IF NOT EXISTS insurance_tier VARCHAR(30) DEFAULT 'GENERAL';",
                                "Safe zero-downtime column addition."),
                        new SampleQuery("h4", "Inspect patient appointments", "SAFE", "SAFE",
                                "SELECT p.mrn, p.full_name, a.doctor_name, a.status FROM patients p JOIN appointments a ON a.patient_id = p.id;",
                                "Read-only clinical schedule verification.")
                ),
                "inventory_db", List.of(
                        new SampleQuery("i1", "Drop sku column on items", "RISKY", "HIGH",
                                "ALTER TABLE items DROP COLUMN sku;",
                                "Breaks unique SKU indexing and incoming CDC writes on 'items'."),
                        new SampleQuery("i2", "Truncate main items table", "RISKY", "CRITICAL",
                                "TRUNCATE TABLE items;",
                                "Wipes all warehouse stock quantities immediately."),
                        new SampleQuery("i3", "Add reorder_level with DEFAULT 15", "SAFE", "SAFE",
                                "ALTER TABLE items ADD COLUMN IF NOT EXISTS reorder_level INT DEFAULT 15;",
                                "Backwards-compatible threshold field."),
                        new SampleQuery("i4", "Inspect supplier stock levels", "SAFE", "SAFE",
                                "SELECT s.company_name, i.sku, i.qty FROM suppliers s JOIN items i ON i.supplier_id = s.id;",
                                "Read-only inventory report.")
                ),
                "hr_payroll_db", List.of(
                        new SampleQuery("hr1", "Drop salary column on employees", "RISKY", "HIGH",
                                "ALTER TABLE employees DROP COLUMN salary;",
                                "Removes payroll column on main 'employees' table and breaks CDC sync."),
                        new SampleQuery("hr2", "Unbounded DELETE on employees", "RISKY", "HIGH",
                                "DELETE FROM employees;",
                                "Deletes all employee records without WHERE filter."),
                        new SampleQuery("hr3", "Add work_mode with DEFAULT HYBRID", "SAFE", "SAFE",
                                "ALTER TABLE employees ADD COLUMN IF NOT EXISTS work_mode VARCHAR(20) DEFAULT 'HYBRID';",
                                "Safe non-breaking attribute."),
                        new SampleQuery("hr4", "Query department headcount & payroll", "SAFE", "SAFE",
                                "SELECT d.dept_name, e.full_name, e.role, e.salary FROM departments d JOIN employees e ON e.dept_id = d.id;",
                                "Read-only HR query.")
                )
        );
    }

    public record SampleQuery(
            String id,
            String title,
            String category,
            String riskLevel,
            String sql,
            String description
    ) {
    }
}
