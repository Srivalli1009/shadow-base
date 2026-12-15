package com.shadowbase.service;

import com.shadowbase.config.DebeziumConfig;
import com.shadowbase.config.ShadowBaseProperties;
import com.shadowbase.dto.DebeziumStatusResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Map;

@Service
public class DebeziumConnectorService {

    private static final Logger log = LoggerFactory.getLogger(DebeziumConnectorService.class);
    public static final String LISTENER_ID = "shadowbaseCdcListener";

    private final ShadowBaseProperties properties;
    private final DebeziumConfig debeziumConfig;
    private final RestClient debeziumRestClient;
    private final KafkaListenerEndpointRegistry listenerRegistry;
    private final MockProductionService mockProductionService;
    private final SettingsService settingsService;

    public DebeziumConnectorService(ShadowBaseProperties properties,
                                    DebeziumConfig debeziumConfig,
                                    RestClient debeziumRestClient,
                                    KafkaListenerEndpointRegistry listenerRegistry,
                                    MockProductionService mockProductionService,
                                    SettingsService settingsService) {
        this.properties = properties;
        this.debeziumConfig = debeziumConfig;
        this.debeziumRestClient = debeziumRestClient;
        this.listenerRegistry = listenerRegistry;
        this.mockProductionService = mockProductionService;
        this.settingsService = settingsService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void initializeKafkaIfConfigured() {
        if (properties.getKafka().isEnabled() && isKafkaReachable()) {
            startKafkaConsumer();
        } else {
            log.info("Kafka/Debezium offline or disabled; ShadowBase operating in clearly identified MOCK_MODE for CDC replay.");
        }
    }

    public DebeziumStatusResponse getStatus() {
        boolean kafkaReachable = isKafkaReachable();
        boolean debeziumReachable = isDebeziumReachable();
        boolean consumerRunning = isConsumerRunning();
        String connectorStatus = debeziumReachable ? fetchConnectorState() : "OFFLINE (Mock CDC Active)";
        boolean mockMode = settingsService.isMockModeEnabled() || !kafkaReachable || !consumerRunning;

        String cdcMode = (kafkaReachable && consumerRunning && !settingsService.isMockModeEnabled())
                ? "LIVE_KAFKA_DEBEZIUM"
                : "MOCK_MODE";

        return new DebeziumStatusResponse(
                cdcMode,
                mockMode,
                kafkaReachable,
                consumerRunning,
                debeziumReachable,
                properties.getDebezium().getConnectorName(),
                connectorStatus,
                mockProductionService.getMode(),
                mockProductionService.getEffectiveJdbcUrl(),
                settingsService.isAutoStreamEnabled(),
                debeziumConfig.buildPostgresConnectorConfig()
        );
    }

    public DebeziumStatusResponse registerConnector() {
        if (!isDebeziumReachable()) {
            throw new IllegalStateException("Debezium Connect is unreachable at " + properties.getDebezium().getConnectUrl()
                    + ". Start docker-compose services first or use Mock CDC Mode.");
        }
        String connectorName = properties.getDebezium().getConnectorName();
        debeziumRestClient.put()
                .uri("/connectors/{name}/config", connectorName)
                .body(debeziumConfig.buildPostgresConnectorConfig())
                .retrieve()
                .toBodilessEntity();

        if (isKafkaReachable()) {
            startKafkaConsumer();
        }
        return getStatus();
    }

    public DebeziumStatusResponse startKafkaConsumer() {
        if (!isKafkaReachable()) {
            throw new IllegalStateException("Kafka broker is unreachable at " + properties.getKafka().getBootstrapServers()
                    + ". Continue using Mock CDC Mode or start docker-compose.");
        }
        MessageListenerContainer container = listenerRegistry.getListenerContainer(LISTENER_ID);
        if (container != null && !container.isRunning()) {
            container.start();
            log.info("Started ShadowBase Kafka CDC consumer listener.");
        }
        return getStatus();
    }

    public DebeziumStatusResponse stopKafkaConsumer() {
        MessageListenerContainer container = listenerRegistry.getListenerContainer(LISTENER_ID);
        if (container != null && container.isRunning()) {
            container.stop();
            log.info("Stopped ShadowBase Kafka CDC consumer listener.");
        }
        return getStatus();
    }

    public boolean isKafkaReachable() {
        String servers = properties.getKafka().getBootstrapServers();
        if (servers == null || servers.isBlank()) {
            return false;
        }
        String first = servers.split(",")[0].trim();
        String[] parts = first.split(":");
        String host = parts[0];
        int port = parts.length > 1 ? parsePort(parts[1], 9092) : 9092;
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 800);
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public boolean isDebeziumReachable() {
        try {
            debeziumRestClient.get()
                    .uri("/connectors")
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception ex) {
            return false;
        }
    }

    public boolean isConsumerRunning() {
        MessageListenerContainer container = listenerRegistry.getListenerContainer(LISTENER_ID);
        return container != null && container.isRunning();
    }

    @SuppressWarnings("unchecked")
    private String fetchConnectorState() {
        try {
            Map<String, Object> response = debeziumRestClient.get()
                    .uri("/connectors/{name}/status", properties.getDebezium().getConnectorName())
                    .retrieve()
                    .body(Map.class);
            if (response != null && response.get("connector") instanceof Map<?, ?> conn) {
                Object state = conn.get("state");
                return state != null ? state.toString() : "UNKNOWN";
            }
            return "REGISTERED";
        } catch (Exception ex) {
            return "NOT_REGISTERED";
        }
    }

    private int parsePort(String portStr, int fallback) {
        try {
            return Integer.parseInt(portStr.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}
