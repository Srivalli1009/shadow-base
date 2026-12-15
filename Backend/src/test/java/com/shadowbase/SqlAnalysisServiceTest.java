package com.shadowbase;

import com.shadowbase.dto.SqlAnalysisResponse;
import com.shadowbase.model.enums.RiskLevel;
import com.shadowbase.parser.SqlAnalysisService;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SqlAnalysisServiceTest {

    private final SqlAnalysisService service = new SqlAnalysisService();

    @Test
    void detectsDropColumnAsHighRisk() {
        SqlAnalysisResponse res = service.analyze("ALTER TABLE orders DROP COLUMN shipping_address;");
        assertTrue(res.valid());
        assertEquals(RiskLevel.HIGH, res.overallRiskLevel());
        assertTrue(res.warnings().stream().anyMatch(w -> "DROP_COLUMN".equals(w.ruleCode())));
    }

    @Test
    void detectsDropTableAsCriticalRisk() {
        SqlAnalysisResponse res = service.analyze("DROP TABLE payments;");
        assertTrue(res.valid());
        assertEquals(RiskLevel.CRITICAL, res.overallRiskLevel());
        assertTrue(res.warnings().stream().anyMatch(w -> "DROP_TABLE".equals(w.ruleCode())));
    }

    @Test
    void detectsNotNullWithoutDefault() {
        SqlAnalysisResponse res = service.analyze("ALTER TABLE payments ADD COLUMN currency_code VARCHAR(3) NOT NULL;");
        assertTrue(res.valid());
        assertEquals(RiskLevel.HIGH, res.overallRiskLevel());
        assertTrue(res.warnings().stream().anyMatch(w -> "NOT_NULL_WITHOUT_DEFAULT".equals(w.ruleCode())));
    }

    @Test
    void treatsSafeAdditiveMigrationAsSafe() {
        SqlAnalysisResponse res = service.analyze("ALTER TABLE customers ADD COLUMN loyalty_points INT DEFAULT 0;");
        assertTrue(res.valid());
        assertEquals(RiskLevel.SAFE, res.overallRiskLevel());
        assertTrue(res.warnings().isEmpty());
    }

    @Test
    void reportsInvalidSqlSyntaxCleanly() {
        SqlAnalysisResponse res = service.analyze("ALTER TABL orders DROPPPPP;");
        assertFalse(res.valid());
        assertNotNull(res.syntaxError());
    }
}
