package com.shadowbase.dto;

import jakarta.validation.constraints.NotBlank;

public record SaveScriptRequest(
        @NotBlank(message = "Script name is required")
        String name,
        String description,
        @NotBlank(message = "SQL content is required")
        String sqlContent,
        String tags
) {
}
