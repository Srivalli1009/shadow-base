package com.shadowbase.exception;

import com.shadowbase.dto.SqlAnalysisResponse;

public class MigrationValidationException extends RuntimeException {
    private final SqlAnalysisResponse analysis;

    public MigrationValidationException(String message, SqlAnalysisResponse analysis) {
        super(message);
        this.analysis = analysis;
    }

    public SqlAnalysisResponse getAnalysis() {
        return analysis;
    }
}
