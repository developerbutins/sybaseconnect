package com.sybaseconnect;

import com.sybaseconnect.cli.CliInput;
import com.sybaseconnect.config.AppConfig;
import com.sybaseconnect.config.ConfigException;
import com.sybaseconnect.config.ConnectionProfile;
import com.sybaseconnect.db.ConnectionResolver;
import com.sybaseconnect.db.DatabaseClient;
import com.sybaseconnect.db.ProcedureCall;
import com.sybaseconnect.db.ProcedureParam;
import com.sybaseconnect.db.ProcedureResult;
import com.sybaseconnect.db.QueryResult;
import com.sybaseconnect.db.ResolvedConnection;
import com.sybaseconnect.export.ExportFormat;
import com.sybaseconnect.export.ResultExporter;
import com.sybaseconnect.util.ConsoleTable;
import com.sybaseconnect.util.SqlTypeNames;

import java.io.File;
import java.io.PrintStream;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ToolSupport {
    private final AppConfig config;
    private final ConnectionResolver resolver;
    private final DatabaseClient databaseClient;
    private final ResultExporter exporter;

    public ToolSupport(AppConfig config, ConnectionResolver resolver, DatabaseClient databaseClient) {
        this.config = config;
        this.resolver = resolver;
        this.databaseClient = databaseClient;
        this.exporter = new ResultExporter();
    }

    public String getDefaultAlias() {
        return config.getDefaultConnection();
    }

    public boolean isKnownAlias(String alias) {
        return config.getConnections().containsKey(alias);
    }

    public Connection openManagedConnection(String alias, String cliPassword) throws Exception {
        ResolvedConnection resolved = resolver.resolve(alias, cliPassword);
        return databaseClient.openConnection(resolved);
    }

    public int runCommand(CliInput input, PrintStream out, PrintStream err) throws Exception {
        if ("connections".equals(input.getCommand())) {
            printConnections(out);
            return 0;
        }
        return runDataCommand(input, getDefaultAlias(), input.getOption("password"), null, out, err);
    }

    public int runDataCommand(CliInput input, String defaultAlias, String cliPassword, Connection managedConnection,
                              PrintStream out, PrintStream err) throws Exception {
        String command = input.getCommand();
        if (command == null) {
            throw new IllegalArgumentException("Missing command");
        }

        if ("connections".equals(command)) {
            printConnections(out);
            return 0;
        }
        if ("help".equals(command)) {
            out.print(Usage.helpText());
            return 0;
        }

        String alias = resolveAlias(input, defaultAlias);
        if ("test".equals(command)) {
            test(alias, cliPassword, managedConnection, out);
            return 0;
        }
        if ("query".equals(command)) {
            String sql = requireOption(input, "sql");
            ensureQuerySql(sql);
            QueryResult result = query(alias, cliPassword, sql, managedConnection);
            printResult(result, out);
            out.println(result.getRows().size() + " row(s)");
            return 0;
        }
        if ("view".equals(command)) {
            String sql = buildViewSql(requireOption(input, "name"), input.getOption("limit"));
            QueryResult result = query(alias, cliPassword, sql, managedConnection);
            printResult(result, out);
            out.println(result.getRows().size() + " row(s)");
            return 0;
        }
        if ("exec".equals(command)) {
            String sql = requireOption(input, "sql");
            int count = execute(alias, cliPassword, sql, managedConnection);
            out.println("Affected rows: " + count);
            return 0;
        }
        if ("export".equals(command)) {
            String sql = requireOption(input, "sql");
            ensureQuerySql(sql);
            ExportFormat format = ExportFormat.fromValue(input.getOption("format"));
            File file = new File(requireOption(input, "file"));
            QueryResult result = query(alias, cliPassword, sql, managedConnection);
            exporter.export(result, format, file);
            out.println("Exported " + result.getRows().size() + " row(s) to " + file.getPath());
            return 0;
        }
        if ("proc".equals(command)) {
            ProcedureCall call = buildProcedureCall(input);
            ProcedureResult result = callProcedure(alias, cliPassword, call, managedConnection);
            printProcedureResult(result, out);
            String fileOption = input.getOption("file");
            if (fileOption != null) {
                ExportFormat format = ExportFormat.fromValue(input.getOption("format"));
                exporter.exportProcedureResultSets(result, format, new File(fileOption));
                out.println("Exported " + result.getResultSets().size() + " result set(s) to " + fileOption);
            }
            return 0;
        }

        throw new IllegalArgumentException("Unsupported command: " + command);
    }

    public void printConnections(PrintStream out) {
        List<String> headers = new ArrayList<String>();
        headers.add("default");
        headers.add("alias");
        headers.add("host");
        headers.add("port");
        headers.add("database");
        headers.add("user");
        headers.add("driver");

        List<List<String>> rows = new ArrayList<List<String>>();
        for (Map.Entry<String, ConnectionProfile> entry : config.getConnections().entrySet()) {
            ConnectionProfile profile = entry.getValue();
            List<String> row = new ArrayList<String>();
            row.add(config.getDefaultConnection().equals(profile.getAlias()) ? "*" : "");
            row.add(profile.getAlias());
            row.add(nullToEmpty(profile.getHost()));
            row.add(profile.getPort() > 0 ? String.valueOf(profile.getPort()) : "");
            row.add(nullToEmpty(profile.getDatabase()));
            row.add(profile.getUser());
            row.add(profile.getDriverType().getValue());
            rows.add(row);
        }
        out.print(ConsoleTable.render(headers, rows));
    }

    public void test(String alias, String cliPassword, Connection managedConnection, PrintStream out) throws Exception {
        if (managedConnection != null) {
            out.println(databaseClient.describeConnection(managedConnection, alias));
            return;
        }
        Connection connection = openManagedConnection(alias, cliPassword);
        try {
            out.println(databaseClient.describeConnection(connection, alias));
        } finally {
            connection.close();
        }
    }

    public QueryResult query(String alias, String cliPassword, String sql, Connection managedConnection) throws Exception {
        if (managedConnection != null) {
            return databaseClient.executeQuery(managedConnection, sql);
        }
        Connection connection = openManagedConnection(alias, cliPassword);
        try {
            return databaseClient.executeQuery(connection, sql);
        } finally {
            connection.close();
        }
    }

    public int execute(String alias, String cliPassword, String sql, Connection managedConnection) throws Exception {
        if (managedConnection != null) {
            return databaseClient.executeStatement(managedConnection, sql);
        }
        Connection connection = openManagedConnection(alias, cliPassword);
        try {
            return databaseClient.executeStatement(connection, sql);
        } finally {
            connection.close();
        }
    }

    public ProcedureResult callProcedure(String alias, String cliPassword, ProcedureCall call,
                                         Connection managedConnection) throws Exception {
        if (managedConnection != null) {
            return databaseClient.callProcedure(managedConnection, call);
        }
        Connection connection = openManagedConnection(alias, cliPassword);
        try {
            return databaseClient.callProcedure(connection, call);
        } finally {
            connection.close();
        }
    }

    public void printResult(QueryResult result, PrintStream out) {
        out.print(ConsoleTable.render(result));
    }

    public void printProcedureResult(ProcedureResult result, PrintStream out) {
        out.println("Return status: " + result.getReturnStatus());
        if (!result.getOutValues().isEmpty()) {
            out.println("OUT parameters:");
            for (Map.Entry<String, Object> entry : result.getOutValues().entrySet()) {
                out.println("  " + entry.getKey() + " = " + com.sybaseconnect.util.ValueFormatter.forDisplay(entry.getValue()));
            }
        }
        if (result.getResultSets().isEmpty()) {
            out.println("No result sets.");
            return;
        }
        for (int i = 0; i < result.getResultSets().size(); i++) {
            QueryResult item = result.getResultSets().get(i);
            out.println("Result set #" + (i + 1) + ":");
            printResult(item, out);
            out.println(item.getRows().size() + " row(s)");
        }
    }

    public String resolveAlias(CliInput input, String defaultAlias) {
        String alias = input.getOption("conn");
        if (alias == null || alias.trim().isEmpty()) {
            alias = defaultAlias;
        }
        if (alias == null || alias.trim().isEmpty()) {
            throw new ConfigException("No connection alias provided and no default connection configured");
        }
        if (!isKnownAlias(alias)) {
            throw new ConfigException("Unknown connection alias: " + alias);
        }
        return alias;
    }

    public static String buildViewSql(String viewName, String limitValue) {
        if (viewName == null || viewName.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing --name for view command");
        }
        String trimmed = viewName.trim();
        if (!trimmed.matches("[A-Za-z0-9_.$#]+")) {
            throw new IllegalArgumentException("Unsupported view name: " + viewName);
        }
        Integer limit = null;
        if (limitValue != null && !limitValue.trim().isEmpty()) {
            try {
                limit = Integer.valueOf(limitValue.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Invalid --limit value: " + limitValue);
            }
            if (limit.intValue() <= 0) {
                throw new IllegalArgumentException("--limit must be greater than 0");
            }
        }
        if (limit == null) {
            return "select * from " + trimmed;
        }
        return "select top " + limit + " * from " + trimmed;
    }

    public static ProcedureCall buildProcedureCall(CliInput input) {
        String name = requireOption(input, "name");
        List<ProcedureParam> parameters = new ArrayList<ProcedureParam>();
        for (CliInput.OptionOccurrence occurrence : input.getOccurrences()) {
            if ("in".equals(occurrence.getName())) {
                parameters.add(ProcedureParam.in(parseNameValue(occurrence.getValue(), "IN parameter")));
            } else if ("out".equals(occurrence.getName())) {
                String[] pair = parseNameValue(occurrence.getValue(), "OUT parameter");
                parameters.add(ProcedureParam.out(pair[0], SqlTypeNames.toSqlType(pair[1])));
            }
        }
        return new ProcedureCall(name, parameters);
    }

    private static String[] parseNameValue(String value, String label) {
        int equalsIndex = value.indexOf('=');
        if (equalsIndex <= 0 || equalsIndex == value.length() - 1) {
            throw new IllegalArgumentException(label + " must use name=value syntax");
        }
        return new String[]{value.substring(0, equalsIndex).trim(), value.substring(equalsIndex + 1).trim()};
    }

    private static void ensureQuerySql(String sql) {
        String normalized = sql.trim().toLowerCase();
        if (!(normalized.startsWith("select") || normalized.startsWith("with"))) {
            throw new IllegalArgumentException("This command only accepts SELECT-style SQL");
        }
    }

    private static String requireOption(CliInput input, String name) {
        String value = input.getOption(name);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required option --" + name);
        }
        return value;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
