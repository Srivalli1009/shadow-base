package com.shadowbase.model.enums;

public enum ErrorCategory {
    MISSING_COLUMN,
    MISSING_TABLE,
    TYPE_MISMATCH,
    NOT_NULL_VIOLATION,
    FOREIGN_KEY_VIOLATION,
    UNIQUE_VIOLATION,
    SYNTAX_ERROR,
    CONNECTION_ERROR,
    UNKNOWN
}
