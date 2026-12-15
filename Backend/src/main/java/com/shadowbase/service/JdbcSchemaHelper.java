package com.shadowbase.service;

import com.shadowbase.dto.EnvironmentResponse.ColumnMetadata;
import com.shadowbase.dto.EnvironmentResponse.TableMetadata;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class JdbcSchemaHelper {

    public String loadClasspathSql(String path) {
        ClassPathResource resource = new ClassPathResource(path);
        try {
            return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load SQL resource: " + path, ex);
        }
    }

    public void executeScriptStatements(Connection conn, String sqlScript) throws SQLException {
        List<String> statements = splitSqlStatements(sqlScript);
        try (Statement stmt = conn.createStatement()) {
            for (String sql : statements) {
                stmt.execute(sql);
            }
        }
    }

    public List<String> splitSqlStatements(String sqlScript) {
        List<String> result = new ArrayList<>();
        if (sqlScript == null || sqlScript.isBlank()) {
            return result;
        }
        StringBuilder current = new StringBuilder();
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        boolean inLineComment = false;
        boolean inBlockComment = false;

        for (int i = 0; i < sqlScript.length(); i++) {
            char c = sqlScript.charAt(i);
            char next = (i + 1 < sqlScript.length()) ? sqlScript.charAt(i + 1) : '\0';

            if (inLineComment) {
                if (c == '\n') {
                    inLineComment = false;
                    current.append(c);
                }
                continue;
            }
            if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    i++;
                }
                continue;
            }
            if (!inSingleQuote && !inDoubleQuote) {
                if (c == '-' && next == '-') {
                    inLineComment = true;
                    i++;
                    continue;
                }
                if (c == '/' && next == '*') {
                    inBlockComment = true;
                    i++;
                    continue;
                }
            }

            if (c == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote;
                current.append(c);
            } else if (c == '"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote;
                current.append(c);
            } else if (c == ';' && !inSingleQuote && !inDoubleQuote) {
                String trimmed = current.toString().trim();
                if (!trimmed.isEmpty()) {
                    result.add(trimmed);
                }
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        String trailing = current.toString().trim();
        if (!trailing.isEmpty()) {
            result.add(trailing);
        }
        return result;
    }

    public List<TableMetadata> inspectSchema(Connection conn) throws SQLException {
        List<TableMetadata> tables = new ArrayList<>();
        DatabaseMetaData meta = conn.getMetaData();

        List<String> tableNames = new ArrayList<>();
        try (ResultSet rs = meta.getTables(null, null, "%", new String[]{"TABLE"})) {
            while (rs.next()) {
                String tableSchem = rs.getString("TABLE_SCHEM");
                String tableName = rs.getString("TABLE_NAME");
                if (tableName != null
                        && (tableSchem == null || "public".equalsIgnoreCase(tableSchem))
                        && !tableName.startsWith("pg_")
                        && !tableName.startsWith("sql_")) {
                    tableNames.add(tableName);
                }
            }
        }

        for (String tableName : tableNames) {
            List<ColumnMetadata> columns = new ArrayList<>();
            try (ResultSet cols = meta.getColumns(null, null, tableName, "%")) {
                while (cols.next()) {
                    String colSchem = cols.getString("TABLE_SCHEM");
                    if (colSchem != null && !"public".equalsIgnoreCase(colSchem)) {
                        continue;
                    }
                    String colName = cols.getString("COLUMN_NAME");
                    String typeName = cols.getString("TYPE_NAME");
                    int size = cols.getInt("COLUMN_SIZE");
                    boolean nullable = cols.getInt("NULLABLE") == DatabaseMetaData.columnNullable;
                    String formattedType = (size > 0 && needsSize(typeName))
                            ? typeName + "(" + size + ")"
                            : typeName;
                    columns.add(new ColumnMetadata(colName.toLowerCase(Locale.ROOT), formattedType, nullable));
                }
            }
            long rowCount = countRows(conn, tableName);
            tables.add(new TableMetadata(tableName.toLowerCase(Locale.ROOT), rowCount, columns));
        }
        return tables;
    }

    public Map<String, String> getColumnSqlTypes(Connection conn, String tableName) throws SQLException {
        Map<String, String> map = new LinkedHashMap<>();
        DatabaseMetaData meta = conn.getMetaData();

        try (ResultSet cols = meta.getColumns(null, null, "%", "%")) {
            while (cols.next()) {
                String colSchem = cols.getString("TABLE_SCHEM");
                String tbl = cols.getString("TABLE_NAME");
                if ((colSchem == null || "public".equalsIgnoreCase(colSchem))
                        && tbl != null
                        && tbl.equalsIgnoreCase(tableName)) {
                    String col = cols.getString("COLUMN_NAME").toLowerCase(Locale.ROOT);
                    String type = cols.getString("TYPE_NAME").toUpperCase(Locale.ROOT);
                    map.put(col, type);
                }
            }
        }
        return map;
    }

    private long countRows(Connection conn, String tableName) {
        String safeIdent = tableName.replace("\"", "\"\"");
        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM \"" + safeIdent + "\"")) {
            if (rs.next()) {
                return rs.getLong(1);
            }
        } catch (SQLException ignored) {
            try (Statement stmt = conn.createStatement();
                 ResultSet rs = stmt.executeQuery("SELECT COUNT(*) FROM " + tableName)) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            } catch (SQLException ignoredAgain) {
                return 0L;
            }
        }
        return 0L;
    }

    public List<ForeignKeyInfo> inspectForeignKeys(Connection conn, List<String> tableNames) throws SQLException {
        List<ForeignKeyInfo> fks = new ArrayList<>();
        DatabaseMetaData meta = conn.getMetaData();
        for (String table : tableNames) {
            try (ResultSet rs = meta.getImportedKeys(null, null, table)) {
                while (rs.next()) {
                    String pkSchem = rs.getString("PKTABLE_SCHEM");
                    if (pkSchem != null && !"public".equalsIgnoreCase(pkSchem)) {
                        continue;
                    }
                    fks.add(new ForeignKeyInfo(
                            rs.getString("FKTABLE_NAME").toLowerCase(Locale.ROOT),
                            rs.getString("FKCOLUMN_NAME").toLowerCase(Locale.ROOT),
                            rs.getString("PKTABLE_NAME").toLowerCase(Locale.ROOT),
                            rs.getString("PKCOLUMN_NAME").toLowerCase(Locale.ROOT),
                            rs.getString("FK_NAME")
                    ));
                }
            }
            if (fks.stream().noneMatch(f -> f.tableName().equalsIgnoreCase(table))) {
                try (ResultSet rs = meta.getImportedKeys(null, null, table.toUpperCase(Locale.ROOT))) {
                    while (rs.next()) {
                        String pkSchem = rs.getString("PKTABLE_SCHEM");
                        if (pkSchem != null && !"public".equalsIgnoreCase(pkSchem)) {
                            continue;
                        }
                        fks.add(new ForeignKeyInfo(
                                rs.getString("FKTABLE_NAME").toLowerCase(Locale.ROOT),
                                rs.getString("FKCOLUMN_NAME").toLowerCase(Locale.ROOT),
                                rs.getString("PKTABLE_NAME").toLowerCase(Locale.ROOT),
                                rs.getString("PKCOLUMN_NAME").toLowerCase(Locale.ROOT),
                                rs.getString("FK_NAME")
                        ));
                    }
                }
            }
        }
        return fks;
    }

    public Map<String, List<String>> inspectPrimaryKeys(Connection conn, List<String> tableNames) throws SQLException {
        Map<String, List<String>> pkMap = new LinkedHashMap<>();
        DatabaseMetaData meta = conn.getMetaData();
        for (String table : tableNames) {
            List<String> cols = new ArrayList<>();
            try (ResultSet rs = meta.getPrimaryKeys(null, null, table)) {
                while (rs.next()) {
                    String schem = rs.getString("TABLE_SCHEM");
                    if (schem == null || "public".equalsIgnoreCase(schem)) {
                        cols.add(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                    }
                }
            }
            if (cols.isEmpty()) {
                try (ResultSet rs = meta.getPrimaryKeys(null, null, table.toUpperCase(Locale.ROOT))) {
                    while (rs.next()) {
                        String schem = rs.getString("TABLE_SCHEM");
                        if (schem == null || "public".equalsIgnoreCase(schem)) {
                            cols.add(rs.getString("COLUMN_NAME").toLowerCase(Locale.ROOT));
                        }
                    }
                }
            }
            pkMap.put(table.toLowerCase(Locale.ROOT), cols);
        }
        return pkMap;
    }

    public List<Map<String, Object>> fetchSampleRows(Connection conn, String tableName, int limit) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        String sql = "SELECT * FROM " + tableName + " ORDER BY 1 ASC LIMIT " + Math.max(1, limit);
        try (Statement stmt = conn.createStatement(); ResultSet rs = stmt.executeQuery(sql)) {
            ResultSetMetaData rsm = rs.getMetaData();
            int colCount = rsm.getColumnCount();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= colCount; i++) {
                    String col = rsm.getColumnLabel(i).toLowerCase(Locale.ROOT);
                    Object val = rs.getObject(i);
                    if (val instanceof Timestamp ts) {
                        val = ts.toInstant().toString();
                    }
                    row.put(col, val);
                }
                rows.add(row);
            }
        }
        return rows;
    }

    public List<String> sortTablesTopologically(List<String> tables, List<ForeignKeyInfo> foreignKeys) {
        Map<String, Set<String>> dependencies = new HashMap<>();
        for (String t : tables) {
            dependencies.put(t.toLowerCase(Locale.ROOT), new LinkedHashSet<>());
        }
        for (ForeignKeyInfo fk : foreignKeys) {
            String child = fk.tableName().toLowerCase(Locale.ROOT);
            String parent = fk.referencedTable().toLowerCase(Locale.ROOT);
            if (!child.equals(parent) && dependencies.containsKey(child) && dependencies.containsKey(parent)) {
                dependencies.get(child).add(parent);
            }
        }
        List<String> ordered = new ArrayList<>();
        Set<String> visited = new LinkedHashSet<>();
        for (String t : tables) {
            visitTable(t.toLowerCase(Locale.ROOT), dependencies, visited, ordered, new LinkedHashSet<>());
        }
        return ordered;
    }

    private void visitTable(String table,
                            Map<String, Set<String>> deps,
                            Set<String> visited,
                            List<String> ordered,
                            Set<String> visiting) {
        if (visited.contains(table) || visiting.contains(table)) {
            return;
        }
        visiting.add(table);
        for (String parent : deps.getOrDefault(table, Set.of())) {
            visitTable(parent, deps, visited, ordered, visiting);
        }
        visiting.remove(table);
        visited.add(table);
        ordered.add(table);
    }

    public record ForeignKeyInfo(
            String tableName,
            String columnName,
            String referencedTable,
            String referencedColumn,
            String constraintName
    ) {
    }

    private boolean needsSize(String typeName) {
        if (typeName == null) {
            return false;
        }
        String upper = typeName.toUpperCase(Locale.ROOT);
        return upper.contains("VARCHAR") || upper.contains("CHAR") || upper.contains("NUMERIC") || upper.contains("DECIMAL");
    }
}
