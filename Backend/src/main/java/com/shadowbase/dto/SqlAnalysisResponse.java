package com.shadowbase.dto;

import com.shadowbase.model.enums.RiskLevel;

import java.util.List;

public record SqlAnalysisResponse(
        boolean valid,
        String syntaxError,
        RiskLevel overallRiskLevel,
        int riskScore,
        int statementCount,
        List<StatementInfo> statements,
        List<RiskWarning> warnings,
        String summary
) {
    public record StatementInfo(
            int index,
            String statementType,
            String targetObject,
            String previewSql,
            RiskLevel riskLevel
    ) {
    }

    public record RiskWarning(
            int statementIndex,
            String ruleCode,
            RiskLevel riskLevel,
            String targetObject,
            String message,
            String recommendation
    ) {
    }
}
