package com.shadowbase.dto;

public record SettingsPayload(
        boolean mockModeEnabled,
        boolean autoStreamEnabled,
        boolean blockHighRiskWithoutConfirmation,
        boolean testcontainersEnabled,
        String postgresImage,
        String kafkaBootstrapServers,
        String debeziumConnectUrl,
        String mockProdJdbcUrl,
        String activeModeSummary
) {
}
