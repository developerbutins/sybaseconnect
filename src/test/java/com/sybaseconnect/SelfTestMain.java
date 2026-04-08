package com.sybaseconnect;

import com.sybaseconnect.cli.CliInput;
import com.sybaseconnect.cli.CliParser;
import com.sybaseconnect.config.AppConfig;
import com.sybaseconnect.config.ConfigLoader;
import com.sybaseconnect.config.ConnectionProfile;
import com.sybaseconnect.db.ConnectionResolver;
import com.sybaseconnect.db.QueryResult;
import com.sybaseconnect.domain.ProcedureDetails;
import com.sybaseconnect.export.ExportFormat;
import com.sybaseconnect.export.ResultExporter;
import com.sybaseconnect.mcp.json.JsonParser;
import com.sybaseconnect.mcp.json.JsonWriter;
import com.sybaseconnect.sybase.SqlFileParser;
import com.sybaseconnect.sybase.SybaseService;
import com.sybaseconnect.sybase.SybaseSqlSupport;
import com.sybaseconnect.util.TextTokenizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SelfTestMain {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private SelfTestMain() {
    }

    public static void main(String[] args) throws Exception {
        testConfigLoading();
        testConfigMetadataLoading();
        testPasswordResolutionPriority();
        testProcedureOptionOrder();
        testViewSql();
        testExporters();
        testTokenizer();
        testJsonRoundTrip();
        testSqlModeValidation();
        testObjectNameValidation();
        testAlterValidation();
        testProcedureDetailsDefaults();
        testSqlFileParsing();
        testSqlFileParsingNoTrailingGo();
        testSqlFileParsingEmpty();
        testExportFormatDefault();
        System.out.println("Self-tests passed.");
    }

    private static void testConfigLoading() throws Exception {
        File dir = Files.createTempDirectory("sybaseconnect-config").toFile();
        File app = new File(dir, "app.properties");
        File secrets = new File(dir, "secrets.properties");

        write(app,
                "runtime.javaHome=/opt/java\n"
                        + "runtime.jconnectJar=/opt/jconn4.jar\n"
                        + "runtime.jtdsJar=/opt/jtds.jar\n"
                        + "app.defaultConnection=prod_fin_read\n"
                        + "conn.prod_fin_read.driver=jconnect\n"
                        + "conn.prod_fin_read.host=127.0.0.1\n"
                        + "conn.prod_fin_read.port=5000\n"
                        + "conn.prod_fin_read.database=finance\n"
                        + "conn.prod_fin_read.user=report_user\n"
                        + "conn.prod_fin_write.driver=jtds\n"
                        + "conn.prod_fin_write.host=127.0.0.1\n"
                        + "conn.prod_fin_write.port=5001\n"
                        + "conn.prod_fin_write.database=finance\n"
                        + "conn.prod_fin_write.user=batch_user\n");
        write(secrets,
                "secret.prod_fin_read.password=secret1\n"
                        + "secret.prod_fin_write.password=secret2\n");

        AppConfig config = new ConfigLoader().load(app.getAbsolutePath(), secrets.getAbsolutePath());
        assertEquals("prod_fin_read", config.getDefaultConnection(), "default connection");
        assertEquals(2, config.getConnections().size(), "connection count");
        assertEquals("secret1", config.getSecrets().getProperty("secret.prod_fin_read.password"), "secret file");
    }

    private static void testConfigMetadataLoading() throws Exception {
        File dir = Files.createTempDirectory("sybaseconnect-config-meta").toFile();
        File app = new File(dir, "app.properties");
        write(app,
                "runtime.javaHome=C:\\Java\\jdk-11\n"
                        + "runtime.jconnectJar=C:\\drivers\\jconn4.jar\n"
                        + "runtime.jtdsJar=C:\\drivers\\jtds.jar\n"
                        + "app.defaultConnection=prod_fin_read\n"
                        + "conn.prod_fin_read.label=Finance Read\n"
                        + "conn.prod_fin_read.environment=prod\n"
                        + "conn.prod_fin_read.driver=jconnect\n"
                        + "conn.prod_fin_read.host=127.0.0.1\n"
                        + "conn.prod_fin_read.port=5000\n"
                        + "conn.prod_fin_read.database=finance\n"
                        + "conn.prod_fin_read.allowedDatabases=finance,finance_reporting\n"
                        + "conn.prod_fin_read.user=report_user\n");

        AppConfig config = new ConfigLoader().load(app.getAbsolutePath(), new File(dir, "missing.properties").getAbsolutePath());
        ConnectionProfile profile = config.getConnection("prod_fin_read");
        assertEquals("Finance Read", profile.getLabel(), "connection label");
        assertEquals("prod", profile.getEnvironment(), "connection environment");
        assertEquals(2, profile.getAllowedDatabases().size(), "allowed database count");
        assertEquals("finance_reporting", profile.getAllowedDatabases().get(1), "allowed database value");
    }

    private static void testPasswordResolutionPriority() throws Exception {
        File dir = Files.createTempDirectory("sybaseconnect-password").toFile();
        File app = new File(dir, "app.properties");
        File secrets = new File(dir, "secrets.properties");
        write(app,
                "runtime.jconnectJar=/opt/jconn4.jar\n"
                        + "runtime.jtdsJar=/opt/jtds.jar\n"
                        + "app.defaultConnection=prod_fin_read\n"
                        + "conn.prod_fin_read.driver=jconnect\n"
                        + "conn.prod_fin_read.host=127.0.0.1\n"
                        + "conn.prod_fin_read.port=5000\n"
                        + "conn.prod_fin_read.database=finance\n"
                        + "conn.prod_fin_read.user=report_user\n");
        write(secrets, "secret.prod_fin_read.password=from_secret\n");

        AppConfig config = new ConfigLoader().load(app.getAbsolutePath(), secrets.getAbsolutePath());
        ConnectionResolver resolver = new ConnectionResolver(config);
        Map<String, String> env = new HashMap<String, String>();
        env.put(ConnectionResolver.aliasPasswordKey("prod_fin_read"), "from_env");

        assertEquals("from_cli",
                resolver.resolve("prod_fin_read", "from_cli", env).getPassword(),
                "cli password priority");
        assertEquals("from_env",
                resolver.resolve("prod_fin_read", null, env).getPassword(),
                "env password priority");

        env.clear();
        assertEquals("from_secret",
                resolver.resolve("prod_fin_read", null, env).getPassword(),
                "secret password fallback");
    }

    private static void testProcedureOptionOrder() {
        CliInput input = CliParser.parse(new String[]{
                "proc",
                "--name", "dbo.run_job",
                "--in", "job_id=1001",
                "--out", "status=INTEGER",
                "--in", "mode=FULL"
        });
        assertEquals(3, SybaseSqlSupport.buildProcedureCall(input).getParameters().size(), "parameter count");
        assertEquals("job_id", SybaseSqlSupport.buildProcedureCall(input).getParameters().get(0).getName(), "first parameter");
        assertEquals("status", SybaseSqlSupport.buildProcedureCall(input).getParameters().get(1).getName(), "second parameter");
        assertEquals("mode", SybaseSqlSupport.buildProcedureCall(input).getParameters().get(2).getName(), "third parameter");
    }

    private static void testViewSql() {
        assertEquals("select top 10 * from dbo.my_view",
                SybaseSqlSupport.buildViewSql("dbo.my_view", "10"),
                "view sql");
    }

    private static void testExporters() throws Exception {
        List<String> columns = new ArrayList<String>();
        columns.add("id");
        columns.add("name");
        List<List<Object>> rows = new ArrayList<List<Object>>();
        List<Object> row = new ArrayList<Object>();
        row.add(Integer.valueOf(1));
        row.add("alpha");
        rows.add(row);
        QueryResult result = new QueryResult(columns, rows);

        File dir = Files.createTempDirectory("sybaseconnect-export").toFile();
        File csv = new File(dir, "sample.csv");
        File json = new File(dir, "sample.json");
        ResultExporter exporter = new ResultExporter();
        exporter.export(result, ExportFormat.CSV, csv);
        exporter.export(result, ExportFormat.JSON, json);

        assertTrue(read(csv).contains("id,name"), "csv header");
        assertTrue(read(json).contains("\"name\": \"alpha\""), "json content");
    }

    private static void testTokenizer() {
        String[] tokens = TextTokenizer.tokenize("query --sql \"select * from dbo.t\"");
        assertEquals(3, tokens.length, "token count");
        assertEquals("select * from dbo.t", tokens[2], "quoted token");
    }

    private static void testJsonRoundTrip() {
        Map<String, Object> payload = new LinkedHashMap<String, Object>();
        payload.put("name", "alpha");
        payload.put("count", Integer.valueOf(2));
        payload.put("active", Boolean.TRUE);
        payload.put("items", listOf("x", "y"));
        String json = JsonWriter.write(payload);
        Map parsed = (Map) JsonParser.parse(json);
        assertEquals("alpha", parsed.get("name"), "json name");
        assertEquals(Integer.valueOf(2), parsed.get("count"), "json count");
        assertEquals(Boolean.TRUE, parsed.get("active"), "json boolean");
    }

    private static void testSqlModeValidation() {
        SybaseService.ensureReadOnlySql("select * from dbo.t");
        SybaseService.ensureReadOnlySql("with x as (select 1) select * from x");
        SybaseService.ensureStatementSql("update dbo.jobs set status='DONE'");

        assertThrows("read only guard", new ThrowingRunnable() {
            public void run() {
                SybaseService.ensureReadOnlySql("delete from dbo.jobs");
            }
        });
        assertThrows("statement guard", new ThrowingRunnable() {
            public void run() {
                SybaseService.ensureStatementSql("select * from dbo.jobs");
            }
        });
        assertThrows("multiple statement guard", new ThrowingRunnable() {
            public void run() {
                SybaseService.ensureStatementSql("update dbo.jobs set status='DONE'; delete from dbo.jobs");
            }
        });
    }

    private static void testObjectNameValidation() {
        assertThrows("invalid object name", new ThrowingRunnable() {
            public void run() throws Exception {
                File dir = Files.createTempDirectory("sybaseconnect-invalid-object").toFile();
                File app = new File(dir, "app.properties");
                write(app,
                        "runtime.jconnectJar=/opt/jconn4.jar\n"
                                + "runtime.jtdsJar=/opt/jtds.jar\n"
                                + "app.defaultConnection=prod_fin_read\n"
                                + "conn.prod_fin_read.driver=jconnect\n"
                                + "conn.prod_fin_read.host=127.0.0.1\n"
                                + "conn.prod_fin_read.port=5000\n"
                                + "conn.prod_fin_read.database=finance\n"
                                + "conn.prod_fin_read.user=report_user\n");
                AppConfig config = new ConfigLoader().load(app.getAbsolutePath(), new File(dir, "missing.properties").getAbsolutePath());
                SybaseService service = new SybaseService(config);
                service.createTable("prod_fin_read", "pw", null, "dbo.bad-name;drop", listOfStrings("id int"));
            }
        });
    }

    private static void testAlterValidation() {
        assertThrows("missing alter clauses", new ThrowingRunnable() {
            public void run() throws Exception {
                File dir = Files.createTempDirectory("sybaseconnect-alter-validation").toFile();
                File app = new File(dir, "app.properties");
                write(app,
                        "runtime.jconnectJar=/opt/jconn4.jar\n"
                                + "runtime.jtdsJar=/opt/jtds.jar\n"
                                + "app.defaultConnection=prod_fin_read\n"
                                + "conn.prod_fin_read.driver=jconnect\n"
                                + "conn.prod_fin_read.host=127.0.0.1\n"
                                + "conn.prod_fin_read.port=5000\n"
                                + "conn.prod_fin_read.database=finance\n"
                                + "conn.prod_fin_read.user=report_user\n");
                AppConfig config = new ConfigLoader().load(app.getAbsolutePath(), new File(dir, "missing.properties").getAbsolutePath());
                SybaseService service = new SybaseService(config);
                service.alterTable("prod_fin_read", "pw", null, "dbo.jobs", new ArrayList<String>());
            }
        });
    }

    private static void testProcedureDetailsDefaults() {
        ProcedureDetails details = new ProcedureDetails("finance", "dbo", "run_job", "sample");
        assertEquals(0, details.getParameters().size(), "default procedure parameters");
    }

    private static void testSqlFileParsing() throws Exception {
        File dir = Files.createTempDirectory("sybaseconnect-sqlfile").toFile();
        File sqlFile = new File(dir, "test.sql");
        write(sqlFile,
                "insert into dbo.t values (1, 'a')\n"
                        + "go\n"
                        + "insert into dbo.t values (2, 'b')\n"
                        + "go\n"
                        + "update dbo.t set name = 'c' where id = 1\n"
                        + "go\n");
        List<String> batches = SqlFileParser.parse(sqlFile);
        assertEquals(3, batches.size(), "sql file batch count");
        assertTrue(batches.get(0).startsWith("insert"), "first batch is insert");
        assertTrue(batches.get(2).startsWith("update"), "third batch is update");
    }

    private static void testSqlFileParsingNoTrailingGo() throws Exception {
        File dir = Files.createTempDirectory("sybaseconnect-sqlfile-notrail").toFile();
        File sqlFile = new File(dir, "test.sql");
        write(sqlFile,
                "insert into dbo.t values (1, 'a')\n"
                        + "go\n"
                        + "insert into dbo.t values (2, 'b')\n");
        List<String> batches = SqlFileParser.parse(sqlFile);
        assertEquals(2, batches.size(), "sql file batch count without trailing go");
    }

    private static void testSqlFileParsingEmpty() throws Exception {
        File dir = Files.createTempDirectory("sybaseconnect-sqlfile-empty").toFile();
        final File sqlFile = new File(dir, "empty.sql");
        write(sqlFile, "  \n\n  \n");
        assertThrows("empty sql file", new ThrowingRunnable() {
            public void run() throws Exception {
                SqlFileParser.parse(sqlFile);
            }
        });
    }

    private static void testExportFormatDefault() {
        assertEquals(ExportFormat.CSV, ExportFormat.fromValue(null), "default format is csv");
        assertEquals(ExportFormat.JSON, ExportFormat.fromValue("json"), "json format");
    }

    private static void write(File file, String content) throws Exception {
        Writer writer = new OutputStreamWriter(new FileOutputStream(file), UTF8);
        try {
            writer.write(content);
        } finally {
            writer.close();
        }
    }

    private static String read(File file) throws Exception {
        return new String(Files.readAllBytes(file.toPath()), UTF8);
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(label + " expected [" + expected + "] but found [" + actual + "]");
        }
    }

    private static void assertTrue(boolean condition, String label) {
        if (!condition) {
            throw new AssertionError("Assertion failed: " + label);
        }
    }

    private static void assertThrows(String label, ThrowingRunnable runnable) {
        try {
            runnable.run();
        } catch (RuntimeException e) {
            return;
        } catch (Exception e) {
            return;
        }
        throw new AssertionError("Expected failure: " + label);
    }

    private static List<Object> listOf(Object first, Object second) {
        List<Object> list = new ArrayList<Object>();
        list.add(first);
        list.add(second);
        return list;
    }

    private static List<String> listOfStrings(String first) {
        List<String> list = new ArrayList<String>();
        list.add(first);
        return list;
    }

    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
