package com.shadowbase.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
public class DebeziumConfig {

    private final ShadowBaseProperties properties;

    public DebeziumConfig(ShadowBaseProperties properties) {
        this.properties = properties;
    }

    @Bean
    public RestClient debeziumRestClient() {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(2000);
        requestFactory.setReadTimeout(3000);
        return RestClient.builder()
                .baseUrl(properties.getDebezium().getConnectUrl())
                .requestFactory(requestFactory)
                .build();
    }

    /**
     * Builds the canonical Debezium PostgreSQL connector configuration
     * aligned with docker-compose.yml and debezium/postgres-connector.json.
     */
    public Map<String, Object> buildPostgresConnectorConfig() {
        Map<String, Object> config = new LinkedHashMap<>();
        config.put("connector.class", "io.debezium.connector.postgresql.PostgresConnector");
        config.put("tasks.max", "1");
        config.put("database.hostname", "mock-prod-db");
        config.put("database.port", "5432");
        config.put("database.user", properties.getMockProd().getUsername());
        config.put("database.password", properties.getMockProd().getPassword());
        config.put("database.dbname", "mock_production");
        config.put("topic.prefix", "shadowbase");
        config.put("schema.include.list", "public");
        config.put("table.include.list", "public.customers,public.products,public.orders,public.payments,public.audit_logs");
        config.put("plugin.name", "pgoutput");
        config.put("publication.name", "shadowbase_pub");
        config.put("slot.name", "shadowbase_slot");
        config.put("decimal.handling.mode", "double");
        config.put("time.precision.mode", "connect");
        config.put("tombstones.on.delete", "false");
        return config;
    }
}
