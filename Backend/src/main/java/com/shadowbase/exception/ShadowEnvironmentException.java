package com.shadowbase.exception;

public class ShadowEnvironmentException extends RuntimeException {
    public ShadowEnvironmentException(String message) {
        super(message);
    }

    public ShadowEnvironmentException(String message, Throwable cause) {
        super(message, cause);
    }
}
