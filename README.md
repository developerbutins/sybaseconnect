# sybaseconnect

A Windows-first Java MCP server for Sybase ASE 12.5.

## Current direction

This repository has been refactored from a command-line Sybase utility into a Model Context Protocol (MCP) server that:

- uses preconfigured Sybase instances and databases
- supports MCP prompts, resources, tools, and client-side elicitation
- runs on OpenJDK 11
- targets Windows as the primary runtime environment
- uses external `jConnect` / `jTDS` JDBC driver jars

The old CLI-oriented classes still exist in places as compatibility helpers for tests and reusable parsing logic, but the primary runtime is now `com.sybaseconnect.mcp.McpServerMain`.

## Configuration

Public runtime and instance config lives in `conf/app.properties`.
Secrets live in `conf/secrets.properties`.

Copy the example secret file before running:

```bash
cp conf/secrets.properties.example conf/secrets.properties
```

Example instance metadata supports labels, environments, and selectable databases:

```properties
conn.prod_fin_read.label=Finance Read
conn.prod_fin_read.environment=prod
conn.prod_fin_read.allowedDatabases=finance,finance_reporting
```

Password priority remains:

1. `--password`
2. `SYBASE_PASSWORD_<ALIAS>`
3. `SYBASE_PASSWORD`
4. `secret.<alias>.password`

## Build

```bash
./scripts/build.sh
```

This compiles the Java sources and produces `dist/lib/sybaseconnect-app.jar`.

## Test

```bash
./scripts/test.sh
```

## Windows launch

After building, use either of these entrypoints:

- `windows/run-mcp.bat`
- `windows/run-mcp.ps1`

They launch `com.sybaseconnect.mcp.McpServerMain` with `conf/app.properties` and `conf/secrets.properties`.

## MCP transport

The current MCP server uses newline-delimited JSON-RPC over standard input/output. It implements:

- `initialize`
- `tools/list`
- `tools/call`
- `resources/list`
- `resources/read`
- `prompts/list`
- `prompts/get`

If the client advertises elicitation capability, the server can actively request staged selections such as instance, database, and destructive-action confirmation.

## MCP tools

### Discovery and connectivity

- `list_instances`
- `list_databases`
- `test_connection`

### Query and statement execution

- `run_select`
- `run_statement`

### Object browsing and inspection

- `list_db_objects`
- `describe_table`
- `describe_view`
- `describe_procedure`
- `call_procedure`

### Table operations

- `create_table`
- `alter_table`
- `drop_table`

### View operations

- `create_view`
- `alter_view`
- `drop_view`

### Stored procedure operations

- `create_procedure`
- `alter_procedure`
- `drop_procedure`

Notes:
- Most tools can omit `instance` and `database` when the client supports elicitation.
- Drop tools require an explicit `YES` confirmation through elicitation when supported.
- `create_table` / `alter_table` currently accept raw SQL-like column or clause fragments rather than a fully typed schema model.

## MCP resources

### Root and instance resources

- `sybase://instances`
- `sybase://instances/{instance}`
- `sybase://instances/{instance}/databases`

### Database collection resources

- `sybase://instances/{instance}/databases/{db}/objects`
- `sybase://instances/{instance}/databases/{db}/tables`
- `sybase://instances/{instance}/databases/{db}/views`
- `sybase://instances/{instance}/databases/{db}/procedures`

### Object detail resources

- `sybase://instances/{instance}/databases/{db}/tables/{table}`
- `sybase://instances/{instance}/databases/{db}/views/{view}`
- `sybase://instances/{instance}/databases/{db}/procedures/{proc}`

The detailed resources return JSON payloads shaped from JDBC metadata.

## MCP prompts

- `select_instance_and_database`
- `explore_database_objects`
- `generate_select_query`
- `prepare_procedure_call`

These prompts are lightweight helpers; the main interaction path is through tools and resources.

## Windows deploy process (verified in Parallels)

The following Windows setup flow has already been validated as far as MCP startup and handshake are concerned.

### Verified directory layout

```text
C:\work\sybaseconnect
C:\sybase\drivers\jconn4.jar
C:\sybase\drivers\jtds-1.3.1.jar
```

### Verified Java runtime

Windows Java was installed successfully via MSI and validated with `java -version` on the Windows VM.

`runtime.javaHome` must point to the JDK root directory, not the `bin` directory.

### Verified `conf/app.properties`

```properties
runtime.javaHome=C:\path\to\jdk-11
runtime.jconnectJar=C:\sybase\drivers\jconn4.jar
runtime.jtdsJar=C:\sybase\drivers\jtds-1.3.1.jar

app.defaultConnection=local_test

conn.local_test.label=Local Test
conn.local_test.environment=dev
conn.local_test.driver=jconnect
conn.local_test.host=127.0.0.1
conn.local_test.port=5000
conn.local_test.database=tempdb
conn.local_test.allowedDatabases=tempdb
conn.local_test.user=sa
```

### Verified `conf/secrets.properties`

```properties
secret.local_test.password=change_me
```

### Startup validation sequence

From `C:\work\sybaseconnect`, the following worked:

```powershell
powershell -ExecutionPolicy Bypass -File .\windows\run-mcp.ps1
```

The process starts quietly and waits on stdio; this is expected MCP server behavior.

### Verified MCP smoke test

The following flow was confirmed to work on Windows:

- start the server with `run-mcp.ps1`
- send `initialize`
- send `notifications/initialized`
- send `tools/list`
- receive valid JSON-RPC responses for both `initialize` and `tools/list`

This means the current Windows environment is ready for MCP runtime testing. The remaining gap is a real Sybase ASE instance for end-to-end database validation.

## Distribution notes

The target machine needs:

- Java 11+
- the built application jar
- `conf/app.properties`
- `conf/secrets.properties`
- the configured `jConnect` and/or `jTDS` jars

## Current implementation notes

- `src/main/java/com/sybaseconnect/mcp/McpServerMain.java` is the MCP runtime entrypoint.
- `src/main/java/com/sybaseconnect/sybase/SybaseService.java` is the main service layer over JDBC.
- `src/main/java/com/sybaseconnect/config/` holds config parsing and connection profile metadata.
- `src/main/java/com/sybaseconnect/domain/` holds transport-friendly DTOs for metadata and mutation results.
- `src/test/java/com/sybaseconnect/SelfTestMain.java` remains the custom self-test harness.
