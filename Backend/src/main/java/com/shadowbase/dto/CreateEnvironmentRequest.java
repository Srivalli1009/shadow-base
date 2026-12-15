package com.shadowbase.dto;

public record CreateEnvironmentRequest(
        String name,
        Boolean seedBaseline,
        String postgresImage,
        Boolean forceEmbeddedFallback
) {
}
