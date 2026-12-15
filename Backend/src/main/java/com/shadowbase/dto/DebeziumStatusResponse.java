package com.shadowbase.dto;

import java.util.Map;

public record DebeziumStatusResponse(
        String cdcMode,
        boolean mockMode,
        boolean kafkaReachable,
        boolean kafkaConsumerRunning,
        boolean debeziumReachable,
        String connectorName,
        String connectorStatus,
        String mockProdMode,
        String mockProdJdbcUrl,
        boolean autoTrafficRunning,
        Map<String, Object> connectorConfig
) {
}
