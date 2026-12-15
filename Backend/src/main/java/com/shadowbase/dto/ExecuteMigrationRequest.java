package com.shadowbase.dto;

import jakarta.validation.constraints.NotBlank;

public record ExecuteMigrationRequest(
        Long scriptId,
        String scriptName,
        @NotBlank(message = "SQL migration script must not be blank")
        String sqlContent,
        Long environmentId,
        Boolean forceExecute
) {
}
