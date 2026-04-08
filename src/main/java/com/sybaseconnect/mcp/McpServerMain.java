package com.sybaseconnect.mcp;

import com.sybaseconnect.cli.CliInput;
import com.sybaseconnect.config.AppConfig;
import com.sybaseconnect.config.ConfigLoader;
import com.sybaseconnect.config.ConnectionProfile;
import com.sybaseconnect.db.ProcedureCall;
import com.sybaseconnect.db.ProcedureParam;
import com.sybaseconnect.db.ProcedureResult;
import com.sybaseconnect.db.QueryResult;
import com.sybaseconnect.domain.DatabaseObjectSummary;
import com.sybaseconnect.domain.MutationResult;
import com.sybaseconnect.domain.ProcedureDetails;
import com.sybaseconnect.domain.SelectToFileResult;
import com.sybaseconnect.domain.SqlFileResult;
import com.sybaseconnect.export.ExportFormat;
import com.sybaseconnect.domain.ProcedureParameterDetails;
import com.sybaseconnect.domain.TableColumn;
import com.sybaseconnect.domain.TableDetails;
import com.sybaseconnect.mcp.json.JsonParser;
import com.sybaseconnect.mcp.json.JsonWriter;
import com.sybaseconnect.mcp.protocol.McpMessage;
import com.sybaseconnect.mcp.protocol.McpMessages;
import com.sybaseconnect.sybase.SybaseService;
import com.sybaseconnect.util.SqlTypeNames;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class McpServerMain {
    private static final Charset UTF8 = Charset.forName("UTF-8");
    private static final String PROTOCOL_VERSION = "2025-06-18";
    private int outgoingRequestId = 1000;

    private final SybaseService sybaseService;
    private final BufferedReader reader;
    private final BufferedWriter writer;
    private boolean initialized;
    private boolean elicitationSupported;

    public McpServerMain(SybaseService sybaseService, InputStream inputStream, OutputStream outputStream) {
        this.sybaseService = sybaseService;
        this.reader = new BufferedReader(new InputStreamReader(inputStream, UTF8));
        this.writer = new BufferedWriter(new OutputStreamWriter(outputStream, UTF8));
    }

    public static void main(String[] args) throws Exception {
        CliInput input = com.sybaseconnect.cli.CliParser.parse(args);
        ConfigLoader loader = new ConfigLoader();
        AppConfig config = loader.load(input.getOption("config"), input.getOption("secrets"));
        new McpServerMain(new SybaseService(config), System.in, System.out).run();
    }

    public void run() throws Exception {
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.trim().isEmpty()) {
                continue;
            }
            McpMessage message;
            try {
                message = McpMessages.parse(line);
            } catch (RuntimeException e) {
                write(McpMessages.error(null, -32700, e.getMessage()));
                continue;
            }
            if (message.isNotification()) {
                handleNotification(message);
                continue;
            }
            try {
                Object result = handleRequest(message);
                write(McpMessages.success(message.getId(), result));
            } catch (IllegalArgumentException e) {
                write(McpMessages.error(message.getId(), -32602, e.getMessage()));
            } catch (Exception e) {
                write(McpMessages.error(message.getId(), -32000, e.getMessage()));
            }
        }
    }

    private void handleNotification(McpMessage message) {
        if ("notifications/initialized".equals(message.getMethod())) {
            initialized = true;
        }
    }

    private Object handleRequest(McpMessage message) throws Exception {
        String method = message.getMethod();
        if ("initialize".equals(method)) {
            return initialize(message.getParams());
        }
        if (!initialized) {
            throw new IllegalArgumentException("Server has not received notifications/initialized yet");
        }
        if ("tools/list".equals(method)) {
            return toolsList();
        }
        if ("tools/call".equals(method)) {
            return toolsCall(message.getParams());
        }
        if ("resources/list".equals(method)) {
            return resourcesList();
        }
        if ("resources/read".equals(method)) {
            return resourcesRead(message.getParams());
        }
        if ("prompts/list".equals(method)) {
            return promptsList();
        }
        if ("prompts/get".equals(method)) {
            return promptsGet(message.getParams());
        }
        throw new IllegalArgumentException("Unsupported MCP method: " + method);
    }

    private Object initialize(Map<String, Object> params) {
        Map<String, Object> clientCapabilities = asMap(params.get("capabilities"));
        elicitationSupported = clientCapabilities.containsKey("elicitation");

        Map<String, Object> capabilities = new LinkedHashMap<String, Object>();
        capabilities.put("tools", singletonMap("listChanged", Boolean.FALSE));
        capabilities.put("resources", mapOf("subscribe", Boolean.FALSE, "listChanged", Boolean.FALSE));
        capabilities.put("prompts", singletonMap("listChanged", Boolean.FALSE));

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("protocolVersion", PROTOCOL_VERSION);
        result.put("capabilities", capabilities);
        result.put("serverInfo", mapOf("name", "sybaseconnect-mcp", "version", "0.1.0", "title", "Sybase ASE MCP"));
        result.put("instructions", "Use tools for operations and prompts/resources for discovery. If the client supports elicitation, the server can actively request instance and database selection.");
        return result;
    }

    private Object toolsList() {
        List<Object> tools = new ArrayList<Object>();
        tools.add(tool("list_instances", "List configured Sybase instances", emptySchema()));
        tools.add(tool("list_databases", "List configured or discoverable databases for an instance. If instance is omitted and the client supports elicitation, the server will ask for one.", schema(optionalString("instance"), optionalString("password"))));
        tools.add(tool("test_connection", "Test connectivity for an instance. If instance is omitted and the client supports elicitation, the server will ask for one.", schema(optionalString("instance"), optionalString("password"))));
        tools.add(tool("run_select", "Run read-only SELECT SQL. If instance is omitted and the client supports elicitation, the server will ask for one.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("sql"))));
        tools.add(tool("run_statement", "Run a non-SELECT SQL statement. If instance is omitted and the client supports elicitation, the server will ask for one.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("sql"))));
        tools.add(tool("list_db_objects", "List tables, views, or procedures. If instance is omitted and the client supports elicitation, the server will ask for one.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), optionalString("type"))));
        tools.add(tool("describe_table", "Describe a table. If instance is omitted and the client supports elicitation, the server will ask for one.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), optionalString("schema"), requiredString("table"))));
        tools.add(tool("describe_view", "Describe a view. If instance is omitted and the client supports elicitation, the server will ask for one.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), optionalString("schema"), requiredString("view"))));
        tools.add(tool("describe_procedure", "Describe a stored procedure. If instance is omitted and the client supports elicitation, the server will ask for one.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), optionalString("schema"), requiredString("procedure"))));
        tools.add(tool("call_procedure", "Call a stored procedure with ordered IN/OUT params. If instance is omitted and the client supports elicitation, the server will ask for one.", procedureCallSchema()));
        tools.add(tool("create_table", "Create a table from raw column definitions. Each column definition is a SQL fragment, e.g. 'emp_id int not null'. Column definitions must not include trailing semicolons.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("table"), requiredArray("columns"))));
        tools.add(tool("alter_table", "Alter a table with one or more SQL clauses, e.g. 'add z int null'. Sybase ASE requires NULL or a DEFAULT clause when adding a column to a table that already contains rows.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("table"), requiredArray("clauses"))));
        tools.add(tool("drop_table", "Drop a table.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("table"))));
        tools.add(tool("create_view", "Create a view from a SELECT definition.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("view"), requiredString("selectSql"))));
        tools.add(tool("alter_view", "Alter a view from a SELECT definition.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("view"), requiredString("selectSql"))));
        tools.add(tool("drop_view", "Drop a view.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("view"))));
        tools.add(tool("create_procedure", "Create a stored procedure. bodySql must include the full parameter list and AS clause, e.g. '@p_id int as select * from t where id = @p_id'.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("procedure"), requiredString("bodySql"))));
        tools.add(tool("alter_procedure", "Alter a stored procedure. bodySql must include the full parameter list and AS clause.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("procedure"), requiredString("bodySql"))));
        tools.add(tool("drop_procedure", "Drop a stored procedure.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("procedure"))));
        tools.add(tool("run_sql_file", "Execute SQL statements from a .sql file on disk. Statements are delimited by 'go' on its own line (Sybase convention). Returns a summary with statement count and total affected rows instead of inline data. Use this instead of run_statement for multi-statement scripts or bulk operations. If the source data is not SQL (e.g. a CSV file for bulk insert), first generate a .sql file with the appropriate INSERT statements, then call this tool with that file path.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("filePath"))));
        tools.add(tool("run_select_to_file", "Execute a SELECT query and write results to a file (CSV or JSON) instead of returning inline. Returns a summary with row count, output path, and format. Use this instead of run_select when the result set would be large.", schema(optionalString("instance"), optionalString("password"), optionalString("database"), requiredString("sql"), requiredString("outputPath"), optionalString("format"))));
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("tools", tools);
        return result;
    }

    private Object toolsCall(Map<String, Object> params) throws Exception {
        String name = requiredString(params, "name");
        Map<String, Object> arguments = asMap(params.get("arguments"));
        if ("list_instances".equals(name)) {
            List<Map<String, Object>> instances = instancePayload();
            return toolResult(instances, "Listed " + instances.size() + " instance(s).");
        }
        if ("list_databases".equals(name)) {
            String instance = ensureInstance(arguments, name);
            List<String> databases = sybaseService.listDatabases(instance, optionalString(arguments, "password"));
            return toolResult(databases, "Listed " + databases.size() + " database(s).");
        }
        if ("test_connection".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String text = sybaseService.testConnection(instance, optionalString(arguments, "password"));
            return textResult(text, singletonMap("status", "ok"));
        }
        if ("run_select".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            QueryResult result = sybaseService.runSelect(instance, optionalString(arguments, "password"), database, requiredString(arguments, "sql"));
            return queryResult(result);
        }
        if ("run_statement".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            int count = sybaseService.runStatement(instance, optionalString(arguments, "password"), database, requiredString(arguments, "sql"));
            return textResult("Affected rows: " + count, singletonMap("affectedRows", Integer.valueOf(count)));
        }
        if ("list_db_objects".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            List<DatabaseObjectSummary> objects = sybaseService.listObjects(instance, optionalString(arguments, "password"), database, optionalString(arguments, "type"));
            return toolResult(objectPayload(objects), "Listed " + objects.size() + " object(s).");
        }
        if ("describe_table".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            TableDetails table = sybaseService.describeTable(instance, optionalString(arguments, "password"), database, optionalString(arguments, "schema"), requiredString(arguments, "table"));
            return toolResult(mapOf(
                    "catalog", table.getCatalog(),
                    "schema", table.getSchema(),
                    "name", table.getName(),
                    "primaryKeyColumns", table.getPrimaryKeyColumns(),
                    "columns", tableColumnsPayload(table.getColumns())
            ), "Described table " + table.getName() + ".");
        }
        if ("describe_view".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            DatabaseObjectSummary view = sybaseService.describeView(instance, optionalString(arguments, "password"), database, optionalString(arguments, "schema"), requiredString(arguments, "view"));
            return toolResult(mapOf("catalog", view.getCatalog(), "schema", view.getSchema(), "name", view.getName(), "type", view.getType(), "remarks", view.getRemarks()), "Described view " + view.getName() + ".");
        }
        if ("describe_procedure".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            ProcedureDetails procedure = sybaseService.describeProcedure(instance, optionalString(arguments, "password"), database, optionalString(arguments, "schema"), requiredString(arguments, "procedure"));
            List<Map<String, Object>> parameters = new ArrayList<Map<String, Object>>();
            for (int i = 0; i < procedure.getParameters().size(); i++) {
                ProcedureParameterDetails item = procedure.getParameters().get(i);
                parameters.add(mapOf(
                        "name", item.getName(),
                        "columnType", Short.valueOf(item.getColumnType()),
                        "dataType", Integer.valueOf(item.getDataType()),
                        "typeName", item.getTypeName(),
                        "precision", Integer.valueOf(item.getPrecision()),
                        "scale", Integer.valueOf(item.getScale()),
                        "nullable", Boolean.valueOf(item.isNullable())
                ));
            }
            return toolResult(mapOf("catalog", procedure.getCatalog(), "schema", procedure.getSchema(), "name", procedure.getName(), "remarks", procedure.getRemarks(), "parameters", parameters), "Described procedure " + procedure.getName() + ".");
        }
        if ("call_procedure".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            ProcedureResult result = sybaseService.callProcedure(instance, optionalString(arguments, "password"), database, buildProcedureCall(arguments));
            List<Map<String, Object>> resultSets = new ArrayList<Map<String, Object>>();
            for (int i = 0; i < result.getResultSets().size(); i++) {
                QueryResult item = result.getResultSets().get(i);
                resultSets.add(queryPayload(item));
            }
            return toolResult(mapOf(
                    "returnStatus", result.getReturnStatus(),
                    "outValues", result.getOutValues(),
                    "resultSets", resultSets
            ), "Procedure executed.");
        }
        if ("create_table".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            return mutationResult(sybaseService.createTable(instance, optionalString(arguments, "password"), database, requiredString(arguments, "table"), requiredStringList(arguments, "columns")));
        }
        if ("alter_table".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            return mutationResult(sybaseService.alterTable(instance, optionalString(arguments, "password"), database, requiredString(arguments, "table"), requiredStringList(arguments, "clauses")));
        }
        if ("drop_table".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            confirmDangerousMutation("Drop table " + requiredString(arguments, "table") + " in database " + database + " on instance " + instance + "?");
            return mutationResult(sybaseService.dropTable(instance, optionalString(arguments, "password"), database, requiredString(arguments, "table")));
        }
        if ("create_view".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            return mutationResult(sybaseService.createView(instance, optionalString(arguments, "password"), database, requiredString(arguments, "view"), requiredString(arguments, "selectSql")));
        }
        if ("alter_view".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            return mutationResult(sybaseService.alterView(instance, optionalString(arguments, "password"), database, requiredString(arguments, "view"), requiredString(arguments, "selectSql")));
        }
        if ("drop_view".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            confirmDangerousMutation("Drop view " + requiredString(arguments, "view") + " in database " + database + " on instance " + instance + "?");
            return mutationResult(sybaseService.dropView(instance, optionalString(arguments, "password"), database, requiredString(arguments, "view")));
        }
        if ("create_procedure".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            return mutationResult(sybaseService.createProcedure(instance, optionalString(arguments, "password"), database, requiredString(arguments, "procedure"), requiredString(arguments, "bodySql")));
        }
        if ("alter_procedure".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            return mutationResult(sybaseService.alterProcedure(instance, optionalString(arguments, "password"), database, requiredString(arguments, "procedure"), requiredString(arguments, "bodySql")));
        }
        if ("drop_procedure".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            confirmDangerousMutation("Drop procedure " + requiredString(arguments, "procedure") + " in database " + database + " on instance " + instance + "?");
            return mutationResult(sybaseService.dropProcedure(instance, optionalString(arguments, "password"), database, requiredString(arguments, "procedure")));
        }
        if ("run_sql_file".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            String filePath = requiredString(arguments, "filePath");
            SqlFileResult result = sybaseService.runSqlFile(instance, optionalString(arguments, "password"), database, new File(filePath));
            return toolResult(
                    mapOf("filePath", result.getFilePath(),
                            "statementCount", Integer.valueOf(result.getStatementCount()),
                            "totalAffectedRows", Integer.valueOf(result.getTotalAffectedRows())),
                    "Executed " + result.getStatementCount() + " statement(s) from " + result.getFilePath() + ". Total affected rows: " + result.getTotalAffectedRows() + ".");
        }
        if ("run_select_to_file".equals(name)) {
            String instance = ensureInstance(arguments, name);
            String database = ensureDatabase(arguments, instance, name);
            String sql = requiredString(arguments, "sql");
            String outputPath = requiredString(arguments, "outputPath");
            ExportFormat format = ExportFormat.fromValue(optionalString(arguments, "format"));
            SelectToFileResult result = sybaseService.runSelectToFile(instance, optionalString(arguments, "password"), database, sql, new File(outputPath), format);
            return toolResult(
                    mapOf("outputPath", result.getOutputPath(),
                            "format", result.getFormat(),
                            "rowCount", Integer.valueOf(result.getRowCount())),
                    "Exported " + result.getRowCount() + " row(s) to " + result.getOutputPath() + " (" + result.getFormat() + ").");
        }
        throw new IllegalArgumentException("Unknown tool: " + name);
    }

    private Object resourcesList() {
        List<Object> resources = new ArrayList<Object>();
        resources.add(mapOf("uri", "sybase://instances", "name", "Configured instances", "description", "Configured Sybase instances and their labels", "mimeType", "application/json"));
        List<ConnectionProfile> connections = sybaseService.listInstances();
        for (int i = 0; i < connections.size(); i++) {
            ConnectionProfile profile = connections.get(i);
            resources.add(mapOf("uri", "sybase://instances/" + profile.getAlias(), "name", profile.getLabel(), "description", "Instance metadata for " + profile.getAlias(), "mimeType", "application/json"));
            resources.add(mapOf("uri", "sybase://instances/" + profile.getAlias() + "/databases", "name", profile.getAlias() + " databases", "description", "Configured and discoverable databases", "mimeType", "application/json"));
            for (int j = 0; j < profile.getAllowedDatabases().size(); j++) {
                String database = profile.getAllowedDatabases().get(j);
                resources.add(mapOf("uri", "sybase://instances/" + profile.getAlias() + "/databases/" + database + "/objects", "name", database + " objects", "description", "Object catalog summary", "mimeType", "application/json"));
                resources.add(mapOf("uri", "sybase://instances/" + profile.getAlias() + "/databases/" + database + "/tables", "name", database + " tables", "description", "Table collection", "mimeType", "application/json"));
                resources.add(mapOf("uri", "sybase://instances/" + profile.getAlias() + "/databases/" + database + "/views", "name", database + " views", "description", "View collection", "mimeType", "application/json"));
                resources.add(mapOf("uri", "sybase://instances/" + profile.getAlias() + "/databases/" + database + "/procedures", "name", database + " procedures", "description", "Procedure collection", "mimeType", "application/json"));
            }
        }
        return singletonMap("resources", resources);
    }

    private Object resourcesRead(Map<String, Object> params) throws Exception {
        String uri = requiredString(params, "uri");
        if ("sybase://instances".equals(uri)) {
            return resourceContents(uri, instancePayload());
        }
        if (uri.startsWith("sybase://instances/") && uri.endsWith("/databases")) {
            String alias = uri.substring("sybase://instances/".length(), uri.length() - "/databases".length());
            return resourceContents(uri, sybaseService.listDatabases(alias, null));
        }
        if (uri.startsWith("sybase://instances/") && uri.contains("/databases/") && uri.contains("/tables/")) {
            String remainder = uri.substring("sybase://instances/".length());
            int dbSplit = remainder.indexOf("/databases/");
            int tableSplit = remainder.indexOf("/tables/");
            String alias = remainder.substring(0, dbSplit);
            String database = remainder.substring(dbSplit + "/databases/".length(), tableSplit);
            String table = remainder.substring(tableSplit + "/tables/".length());
            TableDetails details = sybaseService.describeTable(alias, null, database, null, table);
            return resourceContents(uri, mapOf(
                    "catalog", details.getCatalog(),
                    "schema", details.getSchema(),
                    "name", details.getName(),
                    "primaryKeyColumns", details.getPrimaryKeyColumns(),
                    "columns", tableColumnsPayload(details.getColumns())
            ));
        }
        if (uri.startsWith("sybase://instances/") && uri.contains("/databases/") && uri.contains("/views/")) {
            String remainder = uri.substring("sybase://instances/".length());
            int dbSplit = remainder.indexOf("/databases/");
            int viewSplit = remainder.indexOf("/views/");
            String alias = remainder.substring(0, dbSplit);
            String database = remainder.substring(dbSplit + "/databases/".length(), viewSplit);
            String view = remainder.substring(viewSplit + "/views/".length());
            DatabaseObjectSummary details = sybaseService.describeView(alias, null, database, null, view);
            return resourceContents(uri, mapOf("catalog", details.getCatalog(), "schema", details.getSchema(), "name", details.getName(), "type", details.getType(), "remarks", details.getRemarks()));
        }
        if (uri.startsWith("sybase://instances/") && uri.contains("/databases/") && uri.contains("/procedures/")) {
            String remainder = uri.substring("sybase://instances/".length());
            int dbSplit = remainder.indexOf("/databases/");
            int procSplit = remainder.indexOf("/procedures/");
            String alias = remainder.substring(0, dbSplit);
            String database = remainder.substring(dbSplit + "/databases/".length(), procSplit);
            String procedure = remainder.substring(procSplit + "/procedures/".length());
            ProcedureDetails details = sybaseService.describeProcedure(alias, null, database, null, procedure);
            List<Map<String, Object>> parameters = new ArrayList<Map<String, Object>>();
            for (int i = 0; i < details.getParameters().size(); i++) {
                ProcedureParameterDetails item = details.getParameters().get(i);
                parameters.add(mapOf(
                        "name", item.getName(),
                        "columnType", Short.valueOf(item.getColumnType()),
                        "dataType", Integer.valueOf(item.getDataType()),
                        "typeName", item.getTypeName(),
                        "precision", Integer.valueOf(item.getPrecision()),
                        "scale", Integer.valueOf(item.getScale()),
                        "nullable", Boolean.valueOf(item.isNullable())
                ));
            }
            return resourceContents(uri, mapOf("catalog", details.getCatalog(), "schema", details.getSchema(), "name", details.getName(), "remarks", details.getRemarks(), "parameters", parameters));
        }
        if (uri.startsWith("sybase://instances/") && uri.contains("/databases/") && uri.endsWith("/objects")) {
            String remainder = uri.substring("sybase://instances/".length());
            int split = remainder.indexOf("/databases/");
            String alias = remainder.substring(0, split);
            String database = remainder.substring(split + "/databases/".length(), remainder.length() - "/objects".length());
            List<DatabaseObjectSummary> objects = sybaseService.listObjects(alias, null, database, null);
            return resourceContents(uri, objectPayload(objects));
        }
        if (uri.startsWith("sybase://instances/")) {
            String alias = uri.substring("sybase://instances/".length());
            if (alias.indexOf('/') < 0) {
                ConnectionProfile profile = sybaseService.getConfig().getConnection(alias);
                if (profile == null) {
                    throw new IllegalArgumentException("Unknown instance resource: " + uri);
                }
                return resourceContents(uri, mapOf(
                        "alias", profile.getAlias(),
                        "label", profile.getLabel(),
                        "environment", profile.getEnvironment(),
                        "driver", profile.getDriverType().getValue(),
                        "host", profile.getHost(),
                        "port", Integer.valueOf(profile.getPort()),
                        "defaultDatabase", profile.getDatabase(),
                        "allowedDatabases", profile.getAllowedDatabases(),
                        "user", profile.getUser()
                ));
            }
        }
        throw new IllegalArgumentException("Unsupported resource URI: " + uri);
    }

    private Object promptsList() {
        List<Object> prompts = new ArrayList<Object>();
        prompts.add(prompt("select_instance_and_database", "Choose instance and database", listOf(argument("operation", false))));
        prompts.add(prompt("explore_database_objects", "Explore tables, views, or procedures", listOf(argument("instance", false), argument("database", false))));
        prompts.add(prompt("generate_select_query", "Build a read-only query", listOf(argument("instance", false), argument("database", false), argument("goal", true))));
        prompts.add(prompt("prepare_procedure_call", "Prepare a stored procedure call", listOf(argument("instance", false), argument("database", false), argument("procedure", true))));
        prompts.add(prompt("prepare_bulk_import", "Import data from a file into a Sybase table", listOf(argument("instance", false), argument("database", false), argument("table", true), argument("sourceFile", true))));
        prompts.add(prompt("export_query_results", "Export query results to a file instead of inline", listOf(argument("instance", false), argument("database", false), argument("goal", true), argument("outputPath", false), argument("format", false))));
        return singletonMap("prompts", prompts);
    }

    private Object promptsGet(Map<String, Object> params) {
        String name = requiredString(params, "name");
        Map<String, Object> arguments = asMap(params.get("arguments"));
        List<Object> messages = new ArrayList<Object>();
        if ("select_instance_and_database".equals(name)) {
            messages.add(promptMessage("user", "Choose a Sybase instance first, then choose a database. Prefer configured aliases over free-form connection details."));
        } else if ("explore_database_objects".equals(name)) {
            messages.add(promptMessage("user", "Help the user choose whether they want tables, views, or stored procedures, then narrow to the target object."));
        } else if ("generate_select_query".equals(name)) {
            messages.add(promptMessage("user", "Create a read-only SELECT query for the stated goal: " + requiredString(arguments, "goal") + ". Do not produce INSERT/UPDATE/DELETE."));
        } else if ("prepare_procedure_call".equals(name)) {
            messages.add(promptMessage("user", "Gather ordered IN and OUT parameters for procedure " + requiredString(arguments, "procedure") + ". Preserve parameter order exactly."));
        } else if ("prepare_bulk_import".equals(name)) {
            String table = requiredString(arguments, "table");
            String sourceFile = requiredString(arguments, "sourceFile");
            messages.add(promptMessage("user",
                    "The user wants to import data from file " + sourceFile + " into table " + table + ". "
                    + "Steps: 1) Use describe_table to get the target table schema. "
                    + "2) Read the source file to understand its format (CSV, TSV, JSON, etc.) and column mapping. "
                    + "3) Generate a .sql file containing INSERT statements with 'go' delimiters between batches. "
                    + "For large files, batch inserts in groups (e.g. 100 rows per batch) to avoid transaction log issues. "
                    + "4) Call run_sql_file with the generated .sql file path. "
                    + "Do NOT put INSERT SQL directly in run_statement tool arguments — always write to a .sql file first to avoid context bloat and repeated execution on conversation replay."));
        } else if ("export_query_results".equals(name)) {
            String goal = requiredString(arguments, "goal");
            String outputPath = optionalString(arguments, "outputPath");
            String format = optionalString(arguments, "format");
            String pathHint = outputPath != null ? " Output to " + outputPath + "." : " Choose an appropriate output file path.";
            String formatHint = format != null ? " Use " + format + " format." : " Default to CSV unless the user requests otherwise.";
            messages.add(promptMessage("user",
                    "The user wants to export query results to a file for: " + goal + "."
                    + pathHint + formatHint
                    + " Steps: 1) Build an appropriate SELECT query for the goal. "
                    + "2) Call run_select_to_file with the SQL, output path, and format. "
                    + "Do NOT use run_select for large result sets — always use run_select_to_file to avoid context bloat."));
        } else {
            throw new IllegalArgumentException("Unknown prompt: " + name);
        }
        if (elicitationSupported) {
            messages.add(promptMessage("assistant", "This client supports elicitation. Prefer staged selection for instance, database, and operation-specific fields."));
        }
        return mapOf("description", "Prompt " + name, "messages", messages);
    }

    private List<Map<String, Object>> instancePayload() {
        List<Map<String, Object>> instances = new ArrayList<Map<String, Object>>();
        List<ConnectionProfile> connections = sybaseService.listInstances();
        for (int i = 0; i < connections.size(); i++) {
            ConnectionProfile profile = connections.get(i);
            instances.add(mapOf(
                    "alias", profile.getAlias(),
                    "label", profile.getLabel(),
                    "environment", profile.getEnvironment(),
                    "driver", profile.getDriverType().getValue(),
                    "host", profile.getHost(),
                    "port", Integer.valueOf(profile.getPort()),
                    "defaultDatabase", profile.getDatabase(),
                    "allowedDatabases", profile.getAllowedDatabases(),
                    "user", profile.getUser()
            ));
        }
        return instances;
    }

    private List<Map<String, Object>> objectPayload(List<DatabaseObjectSummary> objects) {
        List<Map<String, Object>> payload = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < objects.size(); i++) {
            DatabaseObjectSummary item = objects.get(i);
            payload.add(mapOf("catalog", item.getCatalog(), "schema", item.getSchema(), "name", item.getName(), "type", item.getType(), "remarks", item.getRemarks()));
        }
        return payload;
    }

    private List<Map<String, Object>> tableColumnsPayload(List<TableColumn> columns) {
        List<Map<String, Object>> payload = new ArrayList<Map<String, Object>>();
        for (int i = 0; i < columns.size(); i++) {
            TableColumn column = columns.get(i);
            payload.add(mapOf(
                    "name", column.getName(),
                    "typeName", column.getTypeName(),
                    "jdbcType", Integer.valueOf(column.getJdbcType()),
                    "size", Integer.valueOf(column.getSize()),
                    "decimalDigits", Integer.valueOf(column.getDecimalDigits()),
                    "nullable", Boolean.valueOf(column.isNullable()),
                    "defaultValue", column.getDefaultValue()
            ));
        }
        return payload;
    }

    private String ensureInstance(Map<String, Object> arguments, String operation) throws Exception {
        String instance = optionalString(arguments, "instance");
        if (instance != null) {
            return instance;
        }
        if (!elicitationSupported) {
            throw new IllegalArgumentException("Missing required field: instance");
        }
        Map<String, Object> content = requestElicitation(
                "Choose a Sybase instance for operation " + operation + ".",
                mapOf(
                        "type", "object",
                        "properties", mapOf(
                                "instance", mapOf("type", "string", "description", instanceChoiceDescription())
                        ),
                        "required", listOf("instance")
                )
        );
        String selected = optionalString(content, "instance");
        if (selected == null) {
            throw new IllegalArgumentException("Instance selection was cancelled");
        }
        arguments.put("instance", selected);
        return selected;
    }

    private String ensureDatabase(Map<String, Object> arguments, String instance, String operation) throws Exception {
        String database = optionalString(arguments, "database");
        if (database != null) {
            return database;
        }
        ConnectionProfile profile = sybaseService.getConfig().getConnection(instance);
        if (profile != null && profile.getDatabase() != null && profile.getDatabase().trim().length() > 0) {
            return profile.getDatabase();
        }
        if (!elicitationSupported) {
            return null;
        }
        List<String> databases = sybaseService.listDatabases(instance, optionalString(arguments, "password"));
        Map<String, Object> content = requestElicitation(
                "Choose a database for instance " + instance + " before operation " + operation + ".",
                mapOf(
                        "type", "object",
                        "properties", mapOf(
                                "database", mapOf("type", "string", "description", joinChoices(databases))
                        ),
                        "required", listOf("database")
                )
        );
        String selected = optionalString(content, "database");
        if (selected == null) {
            throw new IllegalArgumentException("Database selection was cancelled");
        }
        arguments.put("database", selected);
        return selected;
    }

    private Map<String, Object> requestElicitation(String message, Map<String, Object> requestedSchema) throws Exception {
        Map<String, Object> request = new LinkedHashMap<String, Object>();
        request.put("jsonrpc", "2.0");
        request.put("id", Integer.valueOf(outgoingRequestId++));
        request.put("method", "elicitation/create");
        request.put("params", mapOf("message", message, "requestedSchema", requestedSchema));
        write(request);

        String line;
        while ((line = reader.readLine()) != null) {
            if (line.trim().isEmpty()) {
                continue;
            }
            McpMessage response = McpMessages.parse(line);
            if (response.isNotification()) {
                handleNotification(response);
                continue;
            }
            Map<String, Object> payload = asMap(JsonParser.parse(line));
            if (!request.get("id").equals(payload.get("id"))) {
                continue;
            }
            Map<String, Object> result = asMap(payload.get("result"));
            String action = optionalString(result, "action");
            if (!"accept".equals(action)) {
                return new LinkedHashMap<String, Object>();
            }
            return asMap(result.get("content"));
        }
        return new LinkedHashMap<String, Object>();
    }

    private void confirmDangerousMutation(String prompt) throws Exception {
        if (!elicitationSupported) {
            return;
        }
        Map<String, Object> content = requestElicitation(
                prompt + " Type YES to continue.",
                mapOf(
                        "type", "object",
                        "properties", mapOf(
                                "confirm", mapOf("type", "string", "description", "Enter YES to confirm this destructive action")
                        ),
                        "required", listOf("confirm")
                )
        );
        String confirm = optionalString(content, "confirm");
        if (!"YES".equals(confirm)) {
            throw new IllegalArgumentException("Dangerous mutation was not confirmed");
        }
    }


    private String instanceChoiceDescription() {
        List<ConnectionProfile> profiles = sybaseService.listInstances();
        List<String> choices = new ArrayList<String>();
        for (int i = 0; i < profiles.size(); i++) {
            ConnectionProfile profile = profiles.get(i);
            choices.add(profile.getAlias() + " (" + profile.getLabel() + ")");
        }
        return joinChoices(choices);
    }

    private String joinChoices(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "No configured choices available.";
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(values.get(i));
        }
        return builder.toString();
    }

    private ProcedureCall buildProcedureCall(Map<String, Object> arguments) {
        String name = requiredString(arguments, "procedure");
        List<ProcedureParam> parameters = new ArrayList<ProcedureParam>();
        Object rawParams = arguments.get("parameters");
        if (rawParams instanceof List) {
            List items = (List) rawParams;
            for (int i = 0; i < items.size(); i++) {
                Map item = asMap(items.get(i));
                String mode = requiredString(item, "mode").toUpperCase(Locale.ENGLISH);
                if ("IN".equals(mode)) {
                    parameters.add(ProcedureParam.in(new String[]{requiredString(item, "name"), requiredString(item, "value")}));
                } else if ("OUT".equals(mode)) {
                    parameters.add(ProcedureParam.out(requiredString(item, "name"), SqlTypeNames.toSqlType(requiredString(item, "sqlType"))));
                } else {
                    throw new IllegalArgumentException("Unsupported procedure parameter mode: " + mode);
                }
            }
        }
        return new ProcedureCall(name, parameters);
    }

    private Map<String, Object> queryResult(QueryResult result) {
        return toolResult(queryPayload(result), result.getRows().size() + " row(s) returned.");
    }

    private Map<String, Object> queryPayload(QueryResult result) {
        List<Object> rows = new ArrayList<Object>();
        for (int rowIndex = 0; rowIndex < result.getRows().size(); rowIndex++) {
            List row = result.getRows().get(rowIndex);
            Map<String, Object> mapped = new LinkedHashMap<String, Object>();
            for (int columnIndex = 0; columnIndex < result.getColumns().size(); columnIndex++) {
                String key = result.getColumns().get(columnIndex);
                Object value = columnIndex < row.size() ? row.get(columnIndex) : null;
                mapped.put(key, value == null ? null : String.valueOf(value));
            }
            rows.add(mapped);
        }
        return mapOf("columns", result.getColumns(), "rows", rows, "rowCount", Integer.valueOf(result.getRows().size()));
    }

    private Map<String, Object> mutationResult(MutationResult result) {
        return toolResult(mapOf(
                "operation", result.getOperation(),
                "objectType", result.getObjectType(),
                "objectName", result.getObjectName(),
                "affectedRows", Integer.valueOf(result.getAffectedRows())
        ), result.getOperation() + " " + result.getObjectType() + " " + result.getObjectName() + ".");
    }

    private Map<String, Object> toolResult(Object structuredContent, String text) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("content", listOf(textContent(text)));
        result.put("structuredContent", structuredContent);
        result.put("isError", Boolean.FALSE);
        return result;
    }

    private Map<String, Object> textResult(String text, Object structuredContent) {
        return toolResult(structuredContent, text);
    }

    private Map<String, Object> resourceContents(String uri, Object payload) {
        return singletonMap("contents", listOf(mapOf("uri", uri, "mimeType", "application/json", "text", JsonWriter.write(payload))));
    }

    private Map<String, Object> tool(String name, String description, Map<String, Object> inputSchema) {
        return mapOf("name", name, "description", description, "inputSchema", inputSchema);
    }

    private Map<String, Object> prompt(String name, String description, List<Object> arguments) {
        return mapOf("name", name, "description", description, "arguments", arguments);
    }

    private Map<String, Object> argument(String name, boolean required) {
        return mapOf("name", name, "required", Boolean.valueOf(required));
    }

    private Map<String, Object> promptMessage(String role, String text) {
        return mapOf("role", role, "content", mapOf("type", "text", "text", text));
    }

    private Map<String, Object> textContent(String text) {
        return mapOf("type", "text", "text", text);
    }

    private Map<String, Object> emptySchema() {
        return mapOf("type", "object", "properties", new LinkedHashMap<String, Object>(), "required", new ArrayList<Object>());
    }

    private Map<String, Object> procedureCallSchema() {
        Map<String, Object> parameterSchema = mapOf(
                "type", "object",
                "properties", mapOf(
                        "mode", mapOf("type", "string"),
                        "name", mapOf("type", "string"),
                        "value", mapOf("type", "string"),
                        "sqlType", mapOf("type", "string")
                ),
                "required", listOf("mode", "name")
        );
        return mapOf(
                "type", "object",
                "properties", mapOf(
                        "instance", mapOf("type", "string"),
                        "password", mapOf("type", "string"),
                        "database", mapOf("type", "string"),
                        "procedure", mapOf("type", "string"),
                        "parameters", mapOf("type", "array", "items", parameterSchema)
                ),
                "required", listOf("procedure")
        );
    }

    private Map<String, Object> schema(Map<String, Object>... properties) {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        Map<String, Object> propertyMap = new LinkedHashMap<String, Object>();
        List<Object> required = new ArrayList<Object>();
        for (int i = 0; i < properties.length; i++) {
            Map<String, Object> property = properties[i];
            String name = String.valueOf(property.remove("__name"));
            Boolean isRequired = (Boolean) property.remove("__required");
            propertyMap.put(name, property);
            if (Boolean.TRUE.equals(isRequired)) {
                required.add(name);
            }
        }
        result.put("type", "object");
        result.put("properties", propertyMap);
        result.put("required", required);
        return result;
    }

    private Map<String, Object> requiredString(String name) {
        Map<String, Object> property = new LinkedHashMap<String, Object>();
        property.put("__name", name);
        property.put("__required", Boolean.TRUE);
        property.put("type", "string");
        return property;
    }

    private Map<String, Object> optionalString(String name) {
        Map<String, Object> property = new LinkedHashMap<String, Object>();
        property.put("__name", name);
        property.put("__required", Boolean.FALSE);
        property.put("type", "string");
        return property;
    }

    private Map<String, Object> requiredArray(String name) {
        Map<String, Object> property = new LinkedHashMap<String, Object>();
        property.put("__name", name);
        property.put("__required", Boolean.TRUE);
        property.put("type", "array");
        property.put("items", mapOf("type", "string"));
        return property;
    }

    private static String requiredString(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof String) || ((String) value).trim().isEmpty()) {
            throw new IllegalArgumentException("Missing required field: " + key);
        }
        return ((String) value).trim();
    }

    private static String optionalString(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof String)) {
            return null;
        }
        String text = ((String) value).trim();
        return text.isEmpty() ? null : text;
    }

    private static List<String> requiredStringList(Map<String, Object> map, String key) {
        Object value = map.get(key);
        if (!(value instanceof List) || ((List) value).isEmpty()) {
            throw new IllegalArgumentException("Missing required field: " + key);
        }
        List items = (List) value;
        List<String> result = new ArrayList<String>();
        for (int i = 0; i < items.size(); i++) {
            Object item = items.get(i);
            if (!(item instanceof String) || ((String) item).trim().isEmpty()) {
                throw new IllegalArgumentException("Expected non-empty string items for field: " + key);
            }
            result.add(((String) item).trim());
        }
        return result;
    }

    private static Map<String, Object> asMap(Object value) {
        if (value == null) {
            return new LinkedHashMap<String, Object>();
        }
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException("Expected object value");
        }
        return new LinkedHashMap<String, Object>((Map<String, Object>) value);
    }

    private static Map<String, Object> singletonMap(String key, Object value) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        map.put(key, value);
        return map;
    }

    private static Map<String, Object> mapOf(Object... items) {
        Map<String, Object> map = new LinkedHashMap<String, Object>();
        for (int i = 0; i < items.length; i += 2) {
            map.put(String.valueOf(items[i]), items[i + 1]);
        }
        return map;
    }

    private static List<Object> listOf(Object... items) {
        List<Object> list = new ArrayList<Object>();
        for (int i = 0; i < items.length; i++) {
            list.add(items[i]);
        }
        return list;
    }

    private void write(Map<String, Object> payload) throws Exception {
        writer.write(JsonWriter.write(payload));
        writer.write('\n');
        writer.flush();
    }
}
