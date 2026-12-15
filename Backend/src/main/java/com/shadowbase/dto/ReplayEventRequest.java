package com.shadowbase.dto;

import jakarta.validation.constraints.NotBlank;

public record ReplayEventRequest(
        @NotBlank(message = "Debezium CDC JSON payload is required")
        String rawPayloadJson,
        String topic,
        Long environmentId
) {
}
