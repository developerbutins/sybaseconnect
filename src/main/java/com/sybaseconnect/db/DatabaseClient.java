package com.sybaseconnect.db;

import com.sybaseconnect.config.RuntimeSettings;

import java.math.BigDecimal;
import java.sql.CallableStatement;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;

public final class DatabaseClient {
    private final DynamicDriverRegistry driverRegistry;
    private final RuntimeSettings runtimeSettings;

    public DatabaseClient(DynamicDriverRegistry driverRegistry, RuntimeSettings runtimeSettings) {
        this.driverRegistry = driverRegistry;
        this.runtimeSettings = runtimeSettings;
    }

    public Connection openConnection(ResolvedConnection connection) throws SQLException {
        driverRegistry.ensureLoaded(connection, runtimeSettings);
        Properties properties = new Properties();
        properties.setProperty("user", connection.getProfile().getUser());
        properties.setProperty("password", connection.getPassword());
        return DriverManager.getConnection(connection.getJdbcUrl(), properties);
    }

    public String describeConnection(Connection connection, String alias) throws SQLException {
        DatabaseMetaData metaData = connection.getMetaData();
        return ""
                + "Connection OK\n"
                + "  alias: " + alias + "\n"
                + "  product: " + metaData.getDatabaseProductName() + "\n"
                + "  version: " + metaData.getDatabaseProductVersion() + "\n"
                + "  url: " + metaData.getURL() + "\n"
                + "  user: " + metaData.getUserName() + "\n"
                + "  catalog: " + safeCatalog(connection);
    }

    public QueryResult executeQuery(Connection connection, String sql) throws SQLException {
        Statement statement = connection.createStatement();
        try {
            ResultSet resultSet = statement.executeQuery(sql);
            try {
                return readResultSet(resultSet);
            } finally {
                resultSet.close();
            }
        } finally {
            statement.close();
        }
    }

    public int executeStatement(Connection connection, String sql) throws SQLException {
        Statement statement = connection.createStatement();
        try {
            boolean hasResultSet = statement.execute(sql);
            if (hasResultSet) {
                throw new SQLException("Statement returned a result set. Use query or export instead.");
            }
            int totalCount = 0;
            int updateCount = statement.getUpdateCount();
            while (updateCount != -1) {
                if (updateCount > 0) {
                    totalCount += updateCount;
                }
                statement.getMoreResults();
                updateCount = statement.getUpdateCount();
            }
            return totalCount;
        } finally {
            statement.close();
        }
    }

    public ProcedureResult callProcedure(Connection connection, ProcedureCall call) throws SQLException {
        CallableStatement statement = connection.prepareCall(buildCallSyntax(call));
        try {
            statement.registerOutParameter(1, Types.INTEGER);
            int parameterIndex = 2;
            for (ProcedureParam param : call.getParameters()) {
                if (param.getMode() == ProcedureParam.Mode.IN) {
                    statement.setObject(parameterIndex, parseInputValue(param.getValue()));
                } else {
                    statement.registerOutParameter(parameterIndex, param.getSqlType());
                }
                parameterIndex++;
            }

            boolean hasResultSet = statement.execute();
            Map<String, Object> outValues = new LinkedHashMap<String, Object>();
            parameterIndex = 2;
            for (ProcedureParam param : call.getParameters()) {
                if (param.getMode() == ProcedureParam.Mode.OUT) {
                    outValues.put(param.getName(), statement.getObject(parameterIndex));
                }
                parameterIndex++;
            }

            List<QueryResult> resultSets = new ArrayList<QueryResult>();
            while (true) {
                if (hasResultSet) {
                    ResultSet resultSet = statement.getResultSet();
                    try {
                        resultSets.add(readResultSet(resultSet));
                    } finally {
                        resultSet.close();
                    }
                } else if (statement.getUpdateCount() == -1) {
                    break;
                }
                hasResultSet = statement.getMoreResults();
            }

            return new ProcedureResult(statement.getInt(1), outValues, resultSets);
        } finally {
            statement.close();
        }
    }

    private String buildCallSyntax(ProcedureCall call) {
        StringBuilder builder = new StringBuilder();
        builder.append("{? = call ").append(call.getName()).append('(');
        for (int i = 0; i < call.getParameters().size(); i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append('?');
        }
        builder.append(")}");
        return builder.toString();
    }

    private Object parseInputValue(String raw) {
        String value = raw == null ? null : raw.trim();
        if (value == null || value.length() == 0 || "null".equalsIgnoreCase(value)) {
            return null;
        }
        if ("true".equalsIgnoreCase(value)) {
            return Boolean.TRUE;
        }
        if ("false".equalsIgnoreCase(value)) {
            return Boolean.FALSE;
        }
        if (value.matches("-?[0-9]+")) {
            try {
                return Integer.valueOf(value);
            } catch (NumberFormatException ignore) {
                return Long.valueOf(value);
            }
        }
        if (value.matches("-?[0-9]+\\.[0-9]+")) {
            return new BigDecimal(value);
        }
        return raw;
    }

    private QueryResult readResultSet(ResultSet resultSet) throws SQLException {
        ResultSetMetaData metaData = resultSet.getMetaData();
        int columnCount = metaData.getColumnCount();
        List<String> columns = new ArrayList<String>();
        for (int i = 1; i <= columnCount; i++) {
            columns.add(metaData.getColumnLabel(i));
        }

        List<List<Object>> rows = new ArrayList<List<Object>>();
        while (resultSet.next()) {
            List<Object> row = new ArrayList<Object>();
            for (int i = 1; i <= columnCount; i++) {
                row.add(resultSet.getObject(i));
            }
            rows.add(row);
        }
        return new QueryResult(columns, rows);
    }

    private String safeCatalog(Connection connection) {
        try {
            String catalog = connection.getCatalog();
            return catalog == null ? "" : catalog;
        } catch (SQLException e) {
            return "";
        }
    }
}

