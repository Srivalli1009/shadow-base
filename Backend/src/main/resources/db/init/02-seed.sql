-- ShadowBase Seed Data for Mock Production & Shadow Databases

INSERT INTO customers (email, full_name, tier, phone) VALUES
    ('alice.mercer@fintech.io', 'Alice Mercer', 'ENTERPRISE', '+1-415-555-0101'),
    ('marcus.chen@cloudops.dev', 'Marcus Chen', 'PRO', '+1-206-555-0142'),
    ('priya.nair@retailcore.com', 'Priya Nair', 'STANDARD', '+1-646-555-0188'),
    ('diego.silva@logix.net', 'Diego Silva', 'ENTERPRISE', '+1-512-555-0194');

INSERT INTO products (sku, name, category, unit_price, stock_qty, active) VALUES
    ('SKU-DB-001', 'Zero-Downtime Connector License', 'SOFTWARE', 499.00, 120, TRUE),
    ('SKU-CLD-002', 'Dedicated Kafka Partition Pack', 'INFRASTRUCTURE', 249.50, 75, TRUE),
    ('SKU-SEC-003', 'Schema Guard Enterprise Audit', 'SECURITY', 899.00, 40, TRUE),
    ('SKU-MON-004', 'Real-Time Replay Telemetry Addon', 'OBSERVABILITY', 149.00, 200, TRUE);

INSERT INTO orders (customer_id, status, total_amount, shipping_address, notes) VALUES
    ((SELECT id FROM customers WHERE email = 'alice.mercer@fintech.io'), 'CONFIRMED', 499.00, '100 Market St, San Francisco, CA', 'Priority onboarding'),
    ((SELECT id FROM customers WHERE email = 'marcus.chen@cloudops.dev'), 'PROCESSING', 398.50, '400 Pine St, Seattle, WA', 'Include SLA docs'),
    ((SELECT id FROM customers WHERE email = 'priya.nair@retailcore.com'), 'SHIPPED', 899.00, '350 5th Ave, New York, NY', 'Standard billing cycle');

INSERT INTO payments (order_id, method, amount, status) VALUES
    (1, 'WIRE_TRANSFER', 499.00, 'SETTLED'),
    (2, 'CORPORATE_CARD', 398.50, 'AUTHORIZED'),
    (3, 'ACH', 899.00, 'SETTLED');

INSERT INTO audit_logs (entity_name, action, payload_summary) VALUES
    ('SYSTEM', 'BOOTSTRAP', 'Initialized ShadowBase baseline schema and mock production seed data');
