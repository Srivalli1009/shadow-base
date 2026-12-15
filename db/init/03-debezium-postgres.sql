-- PostgreSQL Logical Replication Setup for Debezium CDC
-- Executed automatically by mock-prod-db container on first boot

ALTER TABLE customers REPLICA IDENTITY FULL;
ALTER TABLE products REPLICA IDENTITY FULL;
ALTER TABLE orders REPLICA IDENTITY FULL;
ALTER TABLE payments REPLICA IDENTITY FULL;
ALTER TABLE audit_logs REPLICA IDENTITY FULL;

DROP PUBLICATION IF EXISTS shadowbase_pub;
CREATE PUBLICATION shadowbase_pub FOR ALL TABLES;
