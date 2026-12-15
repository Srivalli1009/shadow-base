package com.shadowbase.controller;

import com.shadowbase.dto.SqlAnalysisResponse;
import com.shadowbase.dto.SqlAnalyzeRequest;
import com.shadowbase.parser.SqlAnalysisService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/sql")
public class SqlAnalysisController {

    private final SqlAnalysisService sqlAnalysisService;

    public SqlAnalysisController(SqlAnalysisService sqlAnalysisService) {
        this.sqlAnalysisService = sqlAnalysisService;
    }

    @PostMapping("/analyze")
    public SqlAnalysisResponse analyzeSql(@Valid @RequestBody SqlAnalyzeRequest request) {
        return sqlAnalysisService.analyze(request.sqlContent());
    }
}
