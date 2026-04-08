package com.sybaseconnect.sybase;

import com.sybaseconnect.config.AppConfig;
import com.sybaseconnect.config.ConfigException;
import com.sybaseconnect.config.ConnectionProfile;
import com.sybaseconnect.db.ConnectionResolver;
import com.sybaseconnect.db.DatabaseClient;
import com.sybaseconnect.db.DynamicDriverRegistry;
import com.sybaseconnect.db.ProcedureCall;
import com.sybaseconnect.db.ProcedureResult;
import com.sybaseconnect.db.QueryResult;
import com.sybaseconnect.db.ResolvedConnection;
import com.sybaseconnect.domain.DatabaseObjectSummary;
import com.sybaseconnect.domain.MutationResult;
import com.sybaseconnect.domain.ProcedureDetails;
import com.sybaseconnect.domain.ProcedureParameterDetails;
import com.sybaseconnect.domain.TableColumn;
import com.sybaseconnect.domain.TableDetails;

import com.sybaseconnect.domain.SelectToFileResult;
import com.sybaseconnect.domain.SqlFileResult;
import com.sybaseconnect.export.ExportFormat;
import com.sybaseconnect.export.ResultExporter;

import java.io.File;
import java.io.IOException;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class SybaseService {
    private final AppConfig config;
    private final ConnectionResolver resolver;
    private final DatabaseClient databaseClient;

    public SybaseService(AppConfig config) {
        this(config, new ConnectionResolver(config), new DatabaseClient(new DynamicDriverRegistry(), config.getRuntimeSettings()));
    }

    public SybaseService(AppConfig config, ConnectionResolver resolver, DatabaseClient databaseClient) {
        this.config = config;
        this.resolver = resolver;
        this.databaseClient = databaseClient;
    }

    public AppConfig getConfig() {
        return config;
    }

    public List<ConnectionProfile> listInstances() {
        return config.getConnectionList();
    }

    public List<String> listDatabases(String alias, String cliPassword) throws Exception {
        ConnectionProfile profile = requireProfile(alias);
        Set<String> databases = new LinkedHashSet<String>(profile.getAllowedDatabases());
        Connection connection = openConnection(alias, cliPassword);
        try {
            DatabaseMetaData metaData = connection.getMetaData();
            ResultSet catalogs = metaData.getCatalogs();
            try {
                while (catalogs.next()) {
                    String catalog = trim(catalogs.getString(1));
                    if (catalog != null && !catalog.isEmpty()) {
                        databases.add(catalog);
                    }
                }
            } finally {
                catalogs.close();
            }
        } catch (SQLException ignore) {
        } finally {
            connection.close();
        }
        return Collections.unmodifiableList(new ArrayList<String>(databases));
    }

    public String testConnection(String alias, String cliPassword) throws Exception {
        Connection connection = openConnection(alias, cliPassword);
        try {
            return databaseClient.describeConnection(connection, alias);
        } finally {
            connection.close();
        }
    }

    public QueryResult runSelect(String alias, String cliPassword, String database, String sql) throws Exception {
        ensureReadOnlySql(sql);
        Connection connection = openConnection(alias, cliPassword);
        try {
            if (database != null && database.trim().length() > 0) {
                safeSetCatalog(connection, database.trim());
            }
            return databaseClient.executeQuery(connection, sql);
        } finally {
            connection.close();
        }
    }

    public int runStatement(String alias, String cliPassword, String database, String sql) throws Exception {
        ensureStatementSql(sql);
        Connection connection = openConnection(alias, cliPassword);
        try {
            if (database != null && database.trim().length() > 0) {
                safeSetCatalog(connection, database.trim());
            }
            return databaseClient.executeStatement(connection, sql);
        } finally {
            connection.close();
        }
    }

    public SqlFileResult runSqlFile(String alias, String cliPassword, String database, File sqlFile) throws Exception {
        List<String> batches;
        try {
            batches = SqlFileParser.parse(sqlFile);
        } catch (IOException e) {
            throw new IllegalArgumentException("Failed to read SQL file: " + e.getMessage());
        }
        Connection connection = openConnection(alias, cliPassword);
        try {
            if (database != null && database.trim().length() > 0) {
                safeSetCatalog(connection, database.trim());
            }
            int totalAffected = 0;
            int executed = 0;
            for (int i = 0; i < batches.size(); i++) {
                totalAffected += databaseClient.executeStatement(connection, batches.get(i));
                executed++;
            }
            return new SqlFileResult(sqlFile.getAbsolutePath(), executed, totalAffected);
        } finally {
            connection.close();
        }
    }

    public SelectToFileResult runSelectToFile(String alias, String cliPassword, String database, String sql, File outputFile, ExportFormat format) throws Exception {
        ensureReadOnlySql(sql);
        Connection connection = openConnection(alias, cliPassword);
        try {
            if (database != null && database.trim().length() > 0) {
                safeSetCatalog(connection, database.trim());
            }
            QueryResult result = databaseClient.executeQuery(connection, sql);
            new ResultExporter().export(result, format, outputFile);
            return new SelectToFileResult(outputFile.getAbsolutePath(), format.extension(), result.getRows().size());
        } finally {
            connection.close();
        }
    }

    public ProcedureResult callProcedure(String alias, String cliPassword, String database, ProcedureCall call) throws Exception {
        Connection connection = openConnection(alias, cliPassword);
        try {
            if (database != null && database.trim().length() > 0) {
                safeSetCatalog(connection, database.trim());
            }
            return databaseClient.callProcedure(connection, call);
        } finally {
            connection.close();
        }
    }

    public List<DatabaseObjectSummary> listObjects(String alias, String cliPassword, String database, String typeFilter) throws Exception {
        Connection connection = openConnection(alias, cliPassword);
        try {
            if (database != null && database.trim().length() > 0) {
                safeSetCatalog(connection, database.trim());
            }
            DatabaseMetaData metaData = connection.getMetaData();
            String normalizedType = normalizeObjectType(typeFilter);
            if ("PROCEDURE".equals(normalizedType)) {
                return listProcedures(connection, metaData);
            }
            String[] types = normalizedType == null ? null : new String[]{normalizedType};
            ResultSet tables = metaData.getTables(connection.getCatalog(), null, "%", types);
            try {
                List<DatabaseObjectSummary> objects = new ArrayList<DatabaseObjectSummary>();
                while (tables.next()) {
                    objects.add(new DatabaseObjectSummary(
                            trim(tables.getString("TABLE_CAT")),
                            trim(tables.getString("TABLE_SCHEM")),
                            trim(tables.getString("TABLE_NAME")),
                            trim(tables.getString("TABLE_TYPE")),
                            trim(tables.getString("REMARKS"))
                    ));
                }
                return objects;
            } finally {
                tables.close();
            }
        } finally {
            connection.close();
        }
    }

    public TableDetails describeTable(String alias, String cliPassword, String database, String schema, String tableName) throws Exception {
        Connection connection = openConnection(alias, cliPassword);
        try {
            if (database != null && database.trim().length() > 0) {
                safeSetCatalog(connection, database.trim());
            }
            DatabaseMetaData metaData = connection.getMetaData();
            List<TableColumn> columns = new ArrayList<TableColumn>();
            ResultSet resultSet = metaData.getColumns(connection.getCatalog(), emptyToNull(schema), tableName, "%");
            try {
                while (resultSet.next()) {
                    columns.add(new TableColumn(
                            trim(resultSet.getString("COLUMN_NAME")),
                            trim(resultSet.getString("TYPE_NAME")),
                            resultSet.getInt("DATA_TYPE"),
                            resultSet.getInt("COLUMN_SIZE"),
                            resultSet.getInt("DECIMAL_DIGITS"),
                            resultSet.getInt("NULLABLE") != DatabaseMetaData.columnNoNulls,
                            trim(resultSet.getString("COLUMN_DEF"))
                    ));
                }
            } finally {
                resultSet.close();
            }
            if (columns.isEmpty()) {
                throw new ConfigException("Table not found: " + tableName);
            }
            List<String> primaryKeys = new ArrayList<String>();
            ResultSet primaryKeySet = metaData.getPrimaryKeys(connection.getCatalog(), emptyToNull(schema), tableName);
            try {
                while (primaryKeySet.next()) {
                    String column = trim(primaryKeySet.getString("COLUMN_NAME"));
                    if (column != null) {
                        primaryKeys.add(column);
                    }
                }
            } finally {
                primaryKeySet.close();
            }
            return new TableDetails(connection.getCatalog(), schema, tableName, columns, primaryKeys);
        } finally {
            connection.close();
        }
    }

    public DatabaseObjectSummary describeView(String alias, String cliPassword, String database, String schema, String viewName) throws Exception {
        return describeSingleObject(alias, cliPassword, database, schema, viewName, "VIEW");
    }

    public ProcedureDetails describeProcedure(String alias, String cliPassword, String database, String schema, String procedureName) throws Exception {
        Connection connection = openConnection(alias, cliPassword);
        try {
            if (database != null && database.trim().length() > 0) {
                safeSetCatalog(connection, database.trim());
            }
            DatabaseMetaData metaData = connection.getMetaData();
            ResultSet procedures = metaData.getProcedures(connection.getCatalog(), emptyToNull(schema), procedureName);
            try {
                if (!procedures.next()) {
                    throw new ConfigException("Procedure not found: " + procedureName);
                }
                List<ProcedureParameterDetails> parameters = new ArrayList<ProcedureParameterDetails>();
                ResultSet columns = metaData.getProcedureColumns(connection.getCatalog(), emptyToNull(schema), procedureName, "%");
                try {
                    while (columns.next()) {
                        String columnName = trim(columns.getString("COLUMN_NAME"));
                        if (columnName == null || columnName.length() == 0) {
                            continue;
                        }
                        parameters.add(new ProcedureParameterDetails(
                                columnName,
                                columns.getShort("COLUMN_TYPE"),
                                columns.getInt("DATA_TYPE"),
                                trim(columns.getString("TYPE_NAME")),
                                columns.getInt("PRECISION"),
                                columns.getInt("SCALE"),
                                columns.getShort("NULLABLE") != DatabaseMetaData.procedureNoNulls
                        ));
                    }
                } finally {
                    columns.close();
                }
                return new ProcedureDetails(
                        trim(procedures.getString("PROCEDURE_CAT")),
                        trim(procedures.getString("PROCEDURE_SCHEM")),
                        trim(procedures.getString("PROCEDURE_NAME")),
                        trim(procedures.getString("REMARKS")),
                        parameters
                );
            } finally {
                procedures.close();
            }
        } finally {
            connection.close();
        }
    }

    public MutationResult createTable(String alias, String cliPassword, String database, String tableName, List<String> columnDefinitions) throws Exception {
        if (columnDefinitions == null || columnDefinitions.isEmpty()) {
            throw new IllegalArgumentException("At least one column definition is required");
        }
        String sql = "create table " + requireObjectName(tableName) + " (" + join(columnDefinitions) + ")";
        return executeObjectMutation(alias, cliPassword, database, sql, "create", "table", tableName);
    }

    public MutationResult alterTable(String alias, String cliPassword, String database, String tableName, List<String> clauses) throws Exception {
        if (clauses == null || clauses.isEmpty()) {
            throw new IllegalArgumentException("At least one ALTER TABLE clause is required");
        }
        String sql = "alter table " + requireObjectName(tableName) + " " + join(clauses);
        return executeObjectMutation(alias, cliPassword, database, sql, "alter", "table", tableName);
    }

    public MutationResult dropTable(String alias, String cliPassword, String database, String tableName) throws Exception {
        String sql = "drop table " + requireObjectName(tableName);
        return executeObjectMutation(alias, cliPassword, database, sql, "drop", "table", tableName);
    }

    public MutationResult createView(String alias, String cliPassword, String database, String viewName, String selectSql) throws Exception {
        ensureReadOnlySql(selectSql);
        String sql = "create view " + requireObjectName(viewName) + " as " + selectSql;
        return executeObjectMutation(alias, cliPassword, database, sql, "create", "view", viewName);
    }

    public MutationResult alterView(String alias, String cliPassword, String database, String viewName, String selectSql) throws Exception {
        ensureReadOnlySql(selectSql);
        String sql = "alter view " + requireObjectName(viewName) + " as " + selectSql;
        return executeObjectMutation(alias, cliPassword, database, sql, "alter", "view", viewName);
    }

    public MutationResult dropView(String alias, String cliPassword, String database, String viewName) throws Exception {
        String sql = "drop view " + requireObjectName(viewName);
        return executeObjectMutation(alias, cliPassword, database, sql, "drop", "view", viewName);
    }

    public MutationResult createProcedure(String alias, String cliPassword, String database, String procedureName, String bodySql) throws Exception {
        String sql = "create procedure " + requireObjectName(procedureName) + " " + requireSqlBody(bodySql);
        return executeObjectMutation(alias, cliPassword, database, sql, "create", "procedure", procedureName);
    }

    public MutationResult alterProcedure(String alias, String cliPassword, String database, String procedureName, String bodySql) throws Exception {
        String sql = "alter procedure " + requireObjectName(procedureName) + " " + requireSqlBody(bodySql);
        return executeObjectMutation(alias, cliPassword, database, sql, "alter", "procedure", procedureName);
    }

    public MutationResult dropProcedure(String alias, String cliPassword, String database, String procedureName) throws Exception {
        String sql = "drop procedure " + requireObjectName(procedureName);
        return executeObjectMutation(alias, cliPassword, database, sql, "drop", "procedure", procedureName);
    }

    public static void ensureReadOnlySql(String sql) {
        String normalized = normalizeSql(sql);
        if (!(normalized.startsWith("select") || normalized.startsWith("with"))) {
            throw new IllegalArgumentException("Only SELECT-style SQL is allowed for this operation");
        }
    }

    public static void ensureStatementSql(String sql) {
        String normalized = normalizeSql(sql);
        if (normalized.startsWith("select") || normalized.startsWith("with")) {
            throw new IllegalArgumentException("Use the read-only query operation for SELECT-style SQL");
        }
        if (normalized.indexOf(';') >= 0) {
            throw new IllegalArgumentException("Multiple SQL statements are not supported");
        }
    }

    private MutationResult executeObjectMutation(String alias, String cliPassword, String database, String sql, String operation, String objectType, String objectName) throws Exception {
        Connection connection = openConnection(alias, cliPassword);
        try {
            if (database != null && database.trim().length() > 0) {
                safeSetCatalog(connection, database.trim());
            }
            int affected = databaseClient.executeStatement(connection, sql);
            return new MutationResult(operation, objectType, objectName, affected);
        } finally {
            connection.close();
        }
    }

    private Connection openConnection(String alias, String cliPassword) throws Exception {
        ResolvedConnection resolved = resolver.resolve(alias, cliPassword);
        return databaseClient.openConnection(resolved);
    }

    private ConnectionProfile requireProfile(String alias) {
        ConnectionProfile profile = config.getConnection(alias);
        if (profile == null) {
            throw new ConfigException("Unknown connection alias: " + alias);
        }
        return profile;
    }

    private DatabaseObjectSummary describeSingleObject(String alias, String cliPassword, String database, String schema, String name, String type) throws Exception {
        List<DatabaseObjectSummary> objects = listObjects(alias, cliPassword, database, type);
        for (int i = 0; i < objects.size(); i++) {
            DatabaseObjectSummary item = objects.get(i);
            if (name.equals(item.getName()) && (schema == null || schema.length() == 0 || schema.equals(item.getSchema()))) {
                return item;
            }
        }
        throw new ConfigException(type + " not found: " + name);
    }

    private List<DatabaseObjectSummary> listProcedures(Connection connection, DatabaseMetaData metaData) throws SQLException {
        ResultSet procedures = metaData.getProcedures(connection.getCatalog(), null, "%");
        try {
            List<DatabaseObjectSummary> objects = new ArrayList<DatabaseObjectSummary>();
            while (procedures.next()) {
                objects.add(new DatabaseObjectSummary(
                        trim(procedures.getString("PROCEDURE_CAT")),
                        trim(procedures.getString("PROCEDURE_SCHEM")),
                        trim(procedures.getString("PROCEDURE_NAME")),
                        "PROCEDURE",
                        trim(procedures.getString("REMARKS"))
                ));
            }
            return objects;
        } finally {
            procedures.close();
        }
    }

    private static String normalizeObjectType(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }
        String normalized = value.trim().toUpperCase();
        if ("TABLE".equals(normalized) || "VIEW".equals(normalized) || "SYSTEM TABLE".equals(normalized)) {
            return normalized;
        }
        if ("PROCEDURE".equals(normalized) || "PROC".equals(normalized) || "STORED PROCEDURE".equals(normalized)) {
            return "PROCEDURE";
        }
        throw new IllegalArgumentException("Unsupported object type: " + value);
    }

    private static String normalizeSql(String sql) {
        if (sql == null) {
            throw new IllegalArgumentException("SQL is required");
        }
        return sql.trim().toLowerCase();
    }

    private static String requireObjectName(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Object name is required");
        }
        String trimmed = value.trim();
        if (!trimmed.matches("[A-Za-z0-9_.$#]+")) {
            throw new IllegalArgumentException("Unsupported object name: " + value);
        }
        return trimmed;
    }

    private static String requireSqlBody(String value) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("SQL body is required");
        }
        return value.trim();
    }

    private static String join(List<String> values) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(values.get(i));
        }
        return builder.toString();
    }

    private static String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }

    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    private static void safeSetCatalog(Connection connection, String catalog) {
        try {
            connection.setCatalog(catalog);
        } catch (SQLException ignore) {
        }
    }
}
