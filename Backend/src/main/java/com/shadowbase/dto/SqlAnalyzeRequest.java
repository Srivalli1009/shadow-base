package com.shadowbase.dto;

import jakarta.validation.constraints.NotBlank;

public record SqlAnalyzeRequest(
        @NotBlank(message = "SQL content must not be blank")
        String sqlContent
) {
}
