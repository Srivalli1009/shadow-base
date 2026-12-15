package com.shadowbase.parser;

import com.shadowbase.dto.SqlAnalysisResponse;
import com.shadowbase.dto.SqlAnalysisResponse.RiskWarning;
import com.shadowbase.dto.SqlAnalysisResponse.StatementInfo;
import com.shadowbase.model.enums.RiskLevel;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.Statements;
import net.sf.jsqlparser.statement.UnsupportedStatement;
import net.sf.jsqlparser.statement.alter.Alter;
import net.sf.jsqlparser.statement.alter.AlterExpression;
import net.sf.jsqlparser.statement.alter.AlterOperation;
import net.sf.jsqlparser.statement.create.index.CreateIndex;
import net.sf.jsqlparser.statement.create.table.CreateTable;
import net.sf.jsqlparser.statement.delete.Delete;
import net.sf.jsqlparser.statement.drop.Drop;
import net.sf.jsqlparser.statement.insert.Insert;
import net.sf.jsqlparser.statement.select.Select;
import net.sf.jsqlparser.statement.truncate.Truncate;
import net.sf.jsqlparser.statement.update.Update;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
public class SqlAnalysisService {

    public SqlAnalysisResponse analyze(String sqlContent) {
        if (sqlContent == null || sqlContent.isBlank()) {
            return new SqlAnalysisResponse(
                    false,
                    "SQL script cannot be empty.",
                    RiskLevel.SAFE,
                    0,
                    0,
                    List.of(),
                    List.of(),
                    "No SQL statements provided."
            );
        }

        Statements parsedStatements;
        try {
            parsedStatements = CCJSqlParserUtil.parseStatements(sqlContent);
        } catch (JSQLParserException ex) {
            String cleanMsg = ex.getCause() != null ? ex.getCause().getMessage() : ex.getMessage();
            return new SqlAnalysisResponse(
                    false,
                    cleanMsg != null ? cleanMsg : "Invalid SQL syntax.",
                    RiskLevel.HIGH,
                    70,
                    0,
                    List.of(),
                    List.of(new RiskWarning(
                            1,
                            "SYNTAX_ERROR",
                            RiskLevel.HIGH,
                            "SCRIPT",
                            "JSqlParser failed to parse SQL: " + (cleanMsg != null ? cleanMsg : "Syntax error"),
                            "Fix SQL syntax errors before executing against the Shadow Database."
                    )),
                    "Validation failed due to SQL syntax errors."
            );
        }

        List<Statement> statements = parsedStatements;
        if (statements == null || statements.isEmpty()) {
            return new SqlAnalysisResponse(
                    false,
                    "No executable SQL statements found (only comments or whitespace).",
                    RiskLevel.SAFE,
                    0,
                    0,
                    List.of(),
                    List.of(),
                    "No executable statements found."
            );
        }

        for (int i = 0; i < statements.size(); i++) {
            Statement stmt = statements.get(i);
            if (stmt instanceof UnsupportedStatement) {
                String errText = "Unsupported or invalid SQL syntax at statement #" + (i + 1) + ": " + shortenSql(stmt.toString());
                return new SqlAnalysisResponse(
                        false,
                        errText,
                        RiskLevel.HIGH,
                        70,
                        statements.size(),
                        List.of(),
                        List.of(new RiskWarning(
                                i + 1,
                                "SYNTAX_ERROR",
                                RiskLevel.HIGH,
                                "SCRIPT",
                                errText,
                                "Fix SQL syntax errors before executing against the Shadow Database."
                        )),
                        "Validation failed due to SQL syntax errors."
                );
            }
        }

        List<StatementInfo> statementInfos = new ArrayList<>();
        List<RiskWarning> warnings = new ArrayList<>();

        for (int i = 0; i < statements.size(); i++) {
            Statement stmt = statements.get(i);
            int idx = i + 1;
            inspectStatement(idx, stmt, statementInfos, warnings);
        }

        RiskLevel overallRisk = warnings.stream()
                .map(RiskWarning::riskLevel)
                .max(Comparator.comparingInt(Enum::ordinal))
                .orElse(RiskLevel.SAFE);

        int riskScore = calculateRiskScore(warnings, overallRisk);
        String summary = buildSummary(statements.size(), warnings, overallRisk);

        return new SqlAnalysisResponse(
                true,
                null,
                overallRisk,
                riskScore,
                statements.size(),
                statementInfos,
                warnings,
                summary
        );
    }

    private void inspectStatement(int index,
                                  Statement stmt,
                                  List<StatementInfo> statementInfos,
                                  List<RiskWarning> warnings) {
        String preview = shortenSql(stmt.toString());

        if (stmt instanceof Drop drop) {
            String dropType = drop.getType() != null ? drop.getType().toUpperCase(Locale.ROOT) : "OBJECT";
            String target = drop.getName() != null ? drop.getName().getFullyQualifiedName() : "UNKNOWN";
            RiskLevel level = "TABLE".equals(dropType) ? RiskLevel.CRITICAL : RiskLevel.HIGH;
            String ruleCode = "DROP_" + dropType;

            statementInfos.add(new StatementInfo(index, "DROP " + dropType, target, preview, level));
            warnings.add(new RiskWarning(
                    index,
                    ruleCode,
                    level,
                    target,
                    "Destructive operation: DROP " + dropType + " '" + target + "' removes the database object permanently and breaks active CDC traffic.",
                    "Avoid dropping active tables/columns directly in zero-downtime migrations. Deprecate application reads/writes first before dropping."
            ));
            return;
        }

        if (stmt instanceof Truncate truncate) {
            String target = truncate.getTable() != null ? truncate.getTable().getFullyQualifiedName() : "UNKNOWN";
            statementInfos.add(new StatementInfo(index, "TRUNCATE TABLE", target, preview, RiskLevel.CRITICAL));
            warnings.add(new RiskWarning(
                    index,
                    "TRUNCATE_TABLE",
                    RiskLevel.CRITICAL,
                    target,
                    "TRUNCATE TABLE '" + target + "' immediately deletes all records and may cause foreign key / replay inconsistency.",
                    "Verify whether full table wipe is intended; never run TRUNCATE on live production tables without isolation."
            ));
            return;
        }

        if (stmt instanceof Alter alter) {
            String table = alter.getTable() != null ? alter.getTable().getFullyQualifiedName() : "UNKNOWN";
            List<RiskWarning> alterWarnings = new ArrayList<>();
            List<AlterExpression> expressions = alter.getAlterExpressions();

            if (expressions != null) {
                for (AlterExpression expr : expressions) {
                    AlterOperation op = expr.getOperation();
                    if (op == AlterOperation.DROP) {
                        String col = expr.getColumnName() != null ? expr.getColumnName() : expr.toString();
                        alterWarnings.add(new RiskWarning(
                                index,
                                "DROP_COLUMN",
                                RiskLevel.HIGH,
                                table + "." + col,
                                "DROP COLUMN '" + col + "' on table '" + table + "' breaks incoming Debezium CDC INSERT/UPDATE payloads referencing this column.",
                                "Use an expand-and-contract pattern: stop writing to '" + col + "' in production before dropping it."
                        ));
                    } else if (op == AlterOperation.MODIFY || op == AlterOperation.CHANGE || op == AlterOperation.ALTER) {
                        String col = expr.getColumnName() != null ? expr.getColumnName() : table;
                        alterWarnings.add(new RiskWarning(
                                index,
                                "MODIFY_COLUMN",
                                RiskLevel.MEDIUM,
                                table + "." + col,
                                "Altering column definition on '" + table + "' can acquire table locks or trigger data conversion errors during replay.",
                                "Validate existing data fits the new type/constraint and prefer non-blocking widening changes."
                        ));
                    } else if (op == AlterOperation.RENAME || op == AlterOperation.RENAME_TABLE) {
                        alterWarnings.add(new RiskWarning(
                                index,
                                "RENAME_SCHEMA_OBJECT",
                                RiskLevel.HIGH,
                                table,
                                "Renaming columns or tables on '" + table + "' breaks existing queries and Debezium column mappings.",
                                "Add the new column/table, dual-write during transition, and backfill before removing the old name."
                        ));
                    } else if (op == AlterOperation.ADD && expr.getColDataTypeList() != null) {
                        for (AlterExpression.ColumnDataType colType : expr.getColDataTypeList()) {
                            List<String> specs = colType.getColumnSpecs();
                            String specStr = specs == null ? "" : specs.stream()
                                    .map(s -> s.toUpperCase(Locale.ROOT))
                                    .collect(Collectors.joining(" "));
                            boolean isNotNull = specStr.contains("NOT NULL");
                            boolean hasDefault = specStr.contains("DEFAULT");
                            if (isNotNull && !hasDefault) {
                                alterWarnings.add(new RiskWarning(
                                        index,
                                        "NOT_NULL_WITHOUT_DEFAULT",
                                        RiskLevel.HIGH,
                                        table + "." + colType.getColumnName(),
                                        "Adding NOT NULL column '" + colType.getColumnName() + "' to '" + table + "' without a DEFAULT value will reject existing CDC INSERT events.",
                                        "Add the column as nullable (or with a DEFAULT), backfill existing rows, and enforce NOT NULL in a follow-up step."
                                ));
                            }
                        }
                    }
                }
            }

            RiskLevel stmtRisk = alterWarnings.stream()
                    .map(RiskWarning::riskLevel)
                    .max(Comparator.comparingInt(Enum::ordinal))
                    .orElse(RiskLevel.SAFE);

            statementInfos.add(new StatementInfo(index, "ALTER TABLE", table, preview, stmtRisk));
            warnings.addAll(alterWarnings);
            return;
        }

        if (stmt instanceof Delete delete) {
            String target = delete.getTable() != null ? delete.getTable().getFullyQualifiedName() : "UNKNOWN";
            if (delete.getWhere() == null) {
                statementInfos.add(new StatementInfo(index, "DELETE (UNBOUNDED)", target, preview, RiskLevel.HIGH));
                warnings.add(new RiskWarning(
                        index,
                        "UNBOUNDED_DELETE",
                        RiskLevel.HIGH,
                        target,
                        "DELETE FROM '" + target + "' has no WHERE clause and will remove every row in the table.",
                        "Add a selective WHERE clause before executing data cleanup scripts."
                ));
            } else {
                statementInfos.add(new StatementInfo(index, "DELETE", target, preview, RiskLevel.LOW));
            }
            return;
        }

        if (stmt instanceof Update update) {
            String target = update.getTable() != null ? update.getTable().getFullyQualifiedName() : "UNKNOWN";
            if (update.getWhere() == null) {
                statementInfos.add(new StatementInfo(index, "UPDATE (UNBOUNDED)", target, preview, RiskLevel.HIGH));
                warnings.add(new RiskWarning(
                        index,
                        "UNBOUNDED_UPDATE",
                        RiskLevel.HIGH,
                        target,
                        "UPDATE '" + target + "' has no WHERE clause and will rewrite every row, causing heavy row locks.",
                        "Batch large backfills with a WHERE condition to preserve zero-downtime responsiveness."
                ));
            } else {
                statementInfos.add(new StatementInfo(index, "UPDATE", target, preview, RiskLevel.LOW));
            }
            return;
        }

        if (stmt instanceof CreateTable createTable) {
            String target = createTable.getTable() != null ? createTable.getTable().getFullyQualifiedName() : "UNKNOWN";
            statementInfos.add(new StatementInfo(index, "CREATE TABLE", target, preview, RiskLevel.SAFE));
            return;
        }

        if (stmt instanceof CreateIndex createIndex) {
            String target = createIndex.getTable() != null ? createIndex.getTable().getFullyQualifiedName() : "UNKNOWN";
            statementInfos.add(new StatementInfo(index, "CREATE INDEX", target, preview, RiskLevel.LOW));
            warnings.add(new RiskWarning(
                    index,
                    "INDEX_LOCK_ADVISORY",
                    RiskLevel.LOW,
                    target,
                    "Creating index on '" + target + "' may lock writes briefly in PostgreSQL unless CONCURRENTLY is used in production.",
                    "Safe to validate on Shadow DB; consider CREATE INDEX CONCURRENTLY during production rollout."
            ));
            return;
        }

        if (stmt instanceof Insert insert) {
            String target = insert.getTable() != null ? insert.getTable().getFullyQualifiedName() : "UNKNOWN";
            statementInfos.add(new StatementInfo(index, "INSERT", target, preview, RiskLevel.SAFE));
            return;
        }

        if (stmt instanceof Select) {
            statementInfos.add(new StatementInfo(index, "SELECT", "QUERY", preview, RiskLevel.SAFE));
            return;
        }

        statementInfos.add(new StatementInfo(index, stmt.getClass().getSimpleName().toUpperCase(Locale.ROOT), "OBJECT", preview, RiskLevel.LOW));
    }

    private int calculateRiskScore(List<RiskWarning> warnings, RiskLevel overall) {
        if (warnings.isEmpty()) {
            return 0;
        }
        int sum = warnings.stream()
                .mapToInt(w -> switch (w.riskLevel()) {
                    case CRITICAL -> 45;
                    case HIGH -> 30;
                    case MEDIUM -> 18;
                    case LOW -> 8;
                    case SAFE -> 0;
                })
                .sum();
        int minFloor = switch (overall) {
            case CRITICAL -> 85;
            case HIGH -> 65;
            case MEDIUM -> 35;
            case LOW -> 10;
            case SAFE -> 0;
        };
        return Math.min(100, Math.max(minFloor, sum));
    }

    private String buildSummary(int count, List<RiskWarning> warnings, RiskLevel overall) {
        if (warnings.isEmpty()) {
            return "Parsed " + count + " SQL statement(s). No risky operations detected; migration appears zero-downtime safe.";
        }
        long highOrCritical = warnings.stream()
                .filter(w -> w.riskLevel() == RiskLevel.HIGH || w.riskLevel() == RiskLevel.CRITICAL)
                .count();
        return String.format("Parsed %d statement(s) with %d warning(s) (%d high/critical). Overall risk: %s.",
                count, warnings.size(), highOrCritical, overall.name());
    }

    private String shortenSql(String sql) {
        String compact = sql.replaceAll("\\s+", " ").trim();
        return compact.length() > 140 ? compact.substring(0, 137) + "..." : compact;
    }
}
