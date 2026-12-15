package com.shadowbase.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

@ConfigurationProperties(prefix = "shadowbase")
public class ShadowBaseProperties {

    private final Cors cors = new Cors();
    private final MockProd mockProd = new MockProd();
    private final Testcontainers testcontainers = new Testcontainers();
    private final Kafka kafka = new Kafka();
    private final Debezium debezium = new Debezium();
    private final MockCdc mockCdc = new MockCdc();

    public Cors getCors() {
        return cors;
    }

    public MockProd getMockProd() {
        return mockProd;
    }

    public Testcontainers getTestcontainers() {
        return testcontainers;
    }

    public Kafka getKafka() {
        return kafka;
    }

    public Debezium getDebezium() {
        return debezium;
    }

    public MockCdc getMockCdc() {
        return mockCdc;
    }

    public static class Cors {
        private List<String> allowedOrigins = new ArrayList<>(List.of("http://localhost:5173", "http://localhost:3000"));

        public List<String> getAllowedOrigins() {
            return allowedOrigins;
        }

        public void setAllowedOrigins(List<String> allowedOrigins) {
            this.allowedOrigins = allowedOrigins;
        }
    }

    public static class MockProd {
        private String url = "jdbc:postgresql://localhost:5433/mock_production";
        private String username = "shadowbase";
        private String password = "shadowbase_secret";
        private boolean useEmbeddedFallback = true;

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public boolean isUseEmbeddedFallback() {
            return useEmbeddedFallback;
        }

        public void setUseEmbeddedFallback(boolean useEmbeddedFallback) {
            this.useEmbeddedFallback = useEmbeddedFallback;
        }
    }

    public static class Testcontainers {
        private boolean enabled = true;
        private String postgresImage = "postgres:16-alpine";
        private String dbName = "shadowbase_shadow";
        private String username = "shadowbase";
        private String password = "shadowbase_secret";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getPostgresImage() {
            return postgresImage;
        }

        public void setPostgresImage(String postgresImage) {
            this.postgresImage = postgresImage;
        }

        public String getDbName() {
            return dbName;
        }

        public void setDbName(String dbName) {
            this.dbName = dbName;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }
    }

    public static class Kafka {
        private boolean enabled = false;
        private String bootstrapServers = "localhost:9092";
        private String topicPattern = "shadowbase\\.public\\..*";
        private String groupId = "shadowbase-replay-consumer";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getBootstrapServers() {
            return bootstrapServers;
        }

        public void setBootstrapServers(String bootstrapServers) {
            this.bootstrapServers = bootstrapServers;
        }

        public String getTopicPattern() {
            return topicPattern;
        }

        public void setTopicPattern(String topicPattern) {
            this.topicPattern = topicPattern;
        }

        public String getGroupId() {
            return groupId;
        }

        public void setGroupId(String groupId) {
            this.groupId = groupId;
        }
    }

    public static class Debezium {
        private String connectUrl = "http://localhost:8083";
        private String connectorName = "shadowbase-mock-prod-connector";

        public String getConnectUrl() {
            return connectUrl;
        }

        public void setConnectUrl(String connectUrl) {
            this.connectUrl = connectUrl;
        }

        public String getConnectorName() {
            return connectorName;
        }

        public void setConnectorName(String connectorName) {
            this.connectorName = connectorName;
        }
    }

    public static class MockCdc {
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
