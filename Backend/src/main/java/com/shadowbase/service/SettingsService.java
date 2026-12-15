package com.shadowbase.service;

import com.shadowbase.config.ShadowBaseProperties;
import com.shadowbase.dto.SettingsPayload;
import com.shadowbase.model.AppSetting;
import com.shadowbase.repository.AppSettingRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

@Service
public class SettingsService {

    public static final String KEY_MOCK_MODE = "cdc.mockModeEnabled";
    public static final String KEY_AUTO_STREAM = "cdc.autoStreamEnabled";
    public static final String KEY_BLOCK_HIGH_RISK = "migration.blockHighRiskWithoutConfirmation";
    public static final String KEY_TESTCONTAINERS = "env.testcontainersEnabled";
    public static final String KEY_POSTGRES_IMAGE = "env.postgresImage";

    private final AppSettingRepository repository;
    private final ShadowBaseProperties properties;

    public SettingsService(AppSettingRepository repository, ShadowBaseProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    @PostConstruct
    public void initDefaults() {
        ensureDefault(KEY_MOCK_MODE, String.valueOf(properties.getMockCdc().isEnabled()),
                "Use local mock production CDC stream when Kafka/Debezium is offline");
        ensureDefault(KEY_AUTO_STREAM, "false",
                "Automatically generate continuous mock production traffic every 4 seconds");
        ensureDefault(KEY_BLOCK_HIGH_RISK, "true",
                "Require explicit confirmation before executing HIGH or CRITICAL SQL migrations");
        ensureDefault(KEY_TESTCONTAINERS, String.valueOf(properties.getTestcontainers().isEnabled()),
                "Prefer Docker Testcontainers for temporary Shadow Databases when Docker is available");
        ensureDefault(KEY_POSTGRES_IMAGE, properties.getTestcontainers().getPostgresImage(),
                "Docker PostgreSQL image used by Testcontainers");
    }

    private void ensureDefault(String key, String defaultValue, String description) {
        if (!repository.existsById(key)) {
            repository.save(new AppSetting(key, defaultValue, description));
        }
    }

    public boolean isMockModeEnabled() {
        return Boolean.parseBoolean(getValue(KEY_MOCK_MODE, "true"));
    }

    public boolean isAutoStreamEnabled() {
        return Boolean.parseBoolean(getValue(KEY_AUTO_STREAM, "false"));
    }

    public boolean isBlockHighRiskWithoutConfirmation() {
        return Boolean.parseBoolean(getValue(KEY_BLOCK_HIGH_RISK, "true"));
    }

    public boolean isTestcontainersEnabled() {
        return Boolean.parseBoolean(getValue(KEY_TESTCONTAINERS, "true"));
    }

    public String getPostgresImage() {
        return getValue(KEY_POSTGRES_IMAGE, properties.getTestcontainers().getPostgresImage());
    }

    public SettingsPayload getSettings() {
        boolean mock = isMockModeEnabled();
        boolean tc = isTestcontainersEnabled();
        String summary = (mock ? "Mock CDC Mode Active" : "Live Kafka/Debezium Preferred")
                + " | " + (tc ? "Testcontainers Enabled (with embedded fallback)" : "Embedded PostgreSQL-Mode Engine");
        return new SettingsPayload(
                mock,
                isAutoStreamEnabled(),
                isBlockHighRiskWithoutConfirmation(),
                tc,
                getPostgresImage(),
                properties.getKafka().getBootstrapServers(),
                properties.getDebezium().getConnectUrl(),
                properties.getMockProd().getUrl(),
                summary
        );
    }

    public SettingsPayload updateSettings(SettingsPayload payload) {
        save(KEY_MOCK_MODE, String.valueOf(payload.mockModeEnabled()));
        save(KEY_AUTO_STREAM, String.valueOf(payload.autoStreamEnabled()));
        save(KEY_BLOCK_HIGH_RISK, String.valueOf(payload.blockHighRiskWithoutConfirmation()));
        save(KEY_TESTCONTAINERS, String.valueOf(payload.testcontainersEnabled()));
        if (payload.postgresImage() != null && !payload.postgresImage().isBlank()) {
            save(KEY_POSTGRES_IMAGE, payload.postgresImage().trim());
        }
        return getSettings();
    }

    public void setAutoStreamEnabled(boolean enabled) {
        save(KEY_AUTO_STREAM, String.valueOf(enabled));
    }

    private String getValue(String key, String fallback) {
        return repository.findById(key)
                .map(AppSetting::getSettingValue)
                .orElse(fallback);
    }

    private void save(String key, String value) {
        AppSetting setting = repository.findById(key)
                .orElse(new AppSetting(key, value, ""));
        setting.setSettingValue(value);
        repository.save(setting);
    }
}
