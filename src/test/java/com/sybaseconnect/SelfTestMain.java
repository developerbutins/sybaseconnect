package com.sybaseconnect;

import com.sybaseconnect.cli.CliInput;
import com.sybaseconnect.cli.CliParser;
import com.sybaseconnect.config.AppConfig;
import com.sybaseconnect.config.ConfigLoader;
import com.sybaseconnect.db.ConnectionResolver;
import com.sybaseconnect.db.QueryResult;
import com.sybaseconnect.export.ExportFormat;
import com.sybaseconnect.export.ResultExporter;
import com.sybaseconnect.util.TextTokenizer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SelfTestMain {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private SelfTestMain() {
    }

    public static void main(String[] args) throws Exception {
        testConfigLoading();
        testPasswordResolutionPriority();
        testProcedureOptionOrder();
        testViewSql();
        testExporters();
        testTokenizer();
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
        assertEquals(3, ToolSupport.buildProcedureCall(input).getParameters().size(), "parameter count");
        assertEquals("job_id", ToolSupport.buildProcedureCall(input).getParameters().get(0).getName(), "first parameter");
        assertEquals("status", ToolSupport.buildProcedureCall(input).getParameters().get(1).getName(), "second parameter");
        assertEquals("mode", ToolSupport.buildProcedureCall(input).getParameters().get(2).getName(), "third parameter");
    }

    private static void testViewSql() {
        assertEquals("select top 10 * from dbo.my_view",
                ToolSupport.buildViewSql("dbo.my_view", "10"),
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
}
