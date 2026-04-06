# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project direction

- The repository is being repurposed from a Sybase CLI into a Windows-first MCP server for Sybase ASE 12.5.
- Large-scale refactors are allowed, including replacing most of the current architecture if that better serves the MCP design.
- The target runtime is Windows with OpenJDK 11 already available.
- The MCP should support Elicitation so users can choose preconfigured Sybase instances and databases instead of typing raw connection details.
- The MCP should grow beyond simple connectivity checks and support rich database operations:
  - basic CRUD against Sybase databases
  - browsing database objects such as tables, views, and stored procedures
  - creating, reading, updating, and deleting supported DB objects where Sybase permissions allow it

## Available environment

- Primary target environment is Windows.
- OpenJDK 11 is available and should be treated as the baseline Java runtime.
- Python 3.18 is available.
- Bun is available.
- Sybase JDBC driver jars for both `jConnect` and `jTDS` are already available in the environment.
- Prefer designs that can run directly on Windows without requiring bash at runtime.
- It is acceptable to use Java, Python, or Bun/TypeScript in the refactor if the final architecture remains practical for Windows deployment and Sybase connectivity.
- If multiple runtimes are used, keep boundaries explicit and avoid introducing unnecessary cross-runtime orchestration.

## Recommended technical direction

- Recommended default approach: **Java-first MCP server on OpenJDK 11**.
  - Reasoning:
    - Sybase connectivity is already JDBC-oriented.
    - `jConnect` / `jTDS` are already available.
    - Windows deployment is simpler when the MCP layer and DB layer are in the same process.
    - Elicitation, metadata discovery, and CRUD tooling all benefit from typed models close to the JDBC layer.
- Preferred stack order:
  1. **Primary recommendation: Java-only MCP server**
  2. Acceptable fallback: **Bun/TypeScript MCP layer + small Java bridge process for JDBC**
  3. Less preferred fallback: **Python MCP layer + Java bridge**
- Avoid leading with Bun or Python unless there is a strong protocol/library advantage that clearly outweighs the added Windows packaging and process-boundary complexity.
- If a bridge architecture is chosen, the Java side should own all Sybase-specific concerns:
  - driver loading
  - connection pooling/session lifecycle
  - metadata introspection
  - SQL execution
  - DB object operations
  - result normalization
- MCP transport/protocol code should stay thin. It should validate inputs, coordinate elicitation, map requests to service methods, and shape responses for MCP clients.

## Architecture decision rules

- Prefer **one process** over multiple local services unless MCP library support makes that impractical.
- Prefer **typed operations** over raw stringly-typed tool contracts.
- Prefer **service methods for object operations** over generating DDL/DML inline inside MCP handlers.
- Keep **instance selection**, **database selection**, and **operation execution** as separate layers even if they are exposed through a single tool flow.
- Keep **read-only metadata browsing** separate from **mutating actions** so permission boundaries remain obvious.
- Treat stored procedure support as a first-class capability, not an edge feature.
- Treat Windows launchability as part of the architecture, not just packaging work at the end.

## Implementation priorities

- Favor an MCP-oriented architecture over preserving the current CLI shape.
- Keep Sybase connection metadata centralized so it can drive both MCP Elicitation choices and actual connection resolution.
- Design Windows-compatible launch and packaging paths first; Unix shell scripts may remain for local development, but they are no longer the primary target.
- Assume external Sybase JDBC driver jars are still required and should be referenced from configured paths or known local locations rather than bundled into source control.
- Treat OpenJDK 11 compatibility as a hard constraint when choosing Java libraries or language features.
- If Bun or Python are used for the MCP layer, ensure the Sybase access strategy is still reliable on Windows and remains compatible with the available `jConnect` / `jTDS` driver setup.

## Build and test

- Current repository build: `./scripts/build.sh`
- Current repository self-tests: `./scripts/test.sh`
- The current repo is plain Java without Maven or Gradle.
- If the refactor introduces a better Windows-friendly build system, update this file with the new canonical build, test, packaging, and Windows launch commands.
- Prefer documenting Windows-native invocation paths such as `java -jar ...`, `.bat`, PowerShell, `python ...`, or `bun ...` once they exist.

## Current codebase starting point

- The existing code is a zero-dependency Java Sybase CLI.
- `src/main/java/com/sybaseconnect/Main.java` is the current entry point.
- `ToolSupport` is the current command dispatcher for `connections`, `test`, `query`, `view`, `exec`, `export`, `proc`, and `shell`.
- `config/` currently models runtime settings and connection aliases from property files.
- `db/` currently handles password resolution, JDBC URL construction, dynamic driver loading, query execution, and stored procedure execution.
- `shell/InteractiveShell` is the current REPL implementation.
- This structure is useful as a source of Sybase-specific behavior, but it does not need to be preserved if a cleaner MCP design is better.

## Recommended target directory structure

- Future refactors should prefer a structure closer to this, even if exact names change:

```text
src/
  main/
    java/
      com/sybaseconnect/
        Main.java
        mcp/
          McpServerMain.java
          transport/
          tools/
          resources/
          prompts/
          elicitation/
        config/
          ConfigLoader.java
          InstanceRegistry.java
          SecretResolver.java
          model/
        sybase/
          SybaseService.java
          ConnectionManager.java
          DriverRegistry.java
          metadata/
          objects/
          query/
          procedures/
        domain/
          model/
          requests/
          responses/
        util/
  test/
    java/
      ...
conf/
  instances.example.(json|yaml|properties)
  secrets.example.(json|yaml|properties)
windows/
  run-mcp.bat
  run-mcp.ps1
scripts/
  build.*
  test.*
```

- Directory intent:
  - `mcp/`: MCP protocol integration only
  - `config/`: instance catalog, runtime config, secret loading
  - `sybase/`: all JDBC/Sybase logic
  - `domain/`: typed request/response models shared across MCP handlers and Sybase services
  - `windows/`: canonical Windows launch entrypoints
- Avoid mixing MCP handler code directly into JDBC utility classes.
- Avoid putting Sybase metadata SQL snippets across many files; centralize them under `sybase/metadata/` or equivalent.

## Architectural guidance for the refactor

- Separate these concerns clearly:
  - MCP protocol/server layer
  - elicitation and instance/database selection flow
  - connection/profile registry
  - Sybase metadata introspection
  - SQL execution and mutation operations
  - DB object operations for tables, views, and stored procedures
- Prefer a typed service layer for Sybase operations so MCP tools/resources/prompts do not embed JDBC logic directly.
- Keep object introspection and object mutation distinct from ad hoc SQL execution; the MCP should support both.
- For Elicitation, model selection in stages when helpful: instance/alias first, then database, then operation-specific inputs.
- Make Windows execution straightforward for future Claude sessions: avoid assuming bash at runtime, and document `.bat`, PowerShell, `python`, `bun`, or Java entrypoint flows once they exist.
- If Java remains the DB access layer, keep JDBC driver loading isolated behind a small adapter so the MCP-facing layer can stay transport-focused.
- If non-Java tooling is introduced, prefer calling a stable local service or a well-defined Java bridge rather than scattering Sybase driver assumptions across multiple runtimes.

## Recommended MCP design

### Tools

Prefer small, explicit tools instead of one giant catch-all tool. A good default tool list is:

- `list_instances`
  - Return configured Sybase instances available for selection.
- `list_databases`
  - Given an instance alias, return available databases or configured databases.
- `test_connection`
  - Validate connectivity for an instance/database pair.
- `run_select`
  - Execute read-only SQL (`SELECT`, optionally CTE).
- `run_statement`
  - Execute insert/update/delete or controlled DDL where allowed.
- `list_db_objects`
  - Browse objects by database, owner/schema, and type.
- `describe_table`
  - Return columns, types, nullability, keys, defaults, indexes if available.
- `describe_view`
  - Return view definition and dependent metadata where available.
- `describe_procedure`
  - Return procedure parameters and definition text where available.
- `create_table`
- `alter_table`
- `drop_table`
- `create_view`
- `alter_view` or `replace_view` if Sybase semantics require a different operation model
- `drop_view`
- `create_procedure`
- `alter_procedure`
- `drop_procedure`
- `call_procedure`
  - Support IN/OUT parameter modeling.
- `export_result`
  - Optional, if the MCP client benefits from writing CSV/JSON artifacts.

Tool design rules:

- Keep read tools separate from mutation tools.
- Make instance/database selection explicit in tool input unless the tool is always preceded by elicitation.
- Validate SQL mode tightly:
  - `run_select` should reject non-read SQL.
  - `run_statement` should reject multi-statement execution unless deliberately supported.
- For mutating object tools, accept typed fields when possible rather than only raw SQL text.
- Keep a raw SQL escape hatch, but do not make it the only interface.

### Resources

Resources should expose stable, discoverable state rather than ad hoc actions. Good defaults:

- `sybase://instances`
  - Configured instance catalog.
- `sybase://instances/{instance}`
  - Instance metadata, driver type, friendly label, allowed databases.
- `sybase://instances/{instance}/databases`
  - Database list.
- `sybase://instances/{instance}/databases/{db}/objects`
  - Object catalog summary.
- `sybase://instances/{instance}/databases/{db}/tables/{table}`
- `sybase://instances/{instance}/databases/{db}/views/{view}`
- `sybase://instances/{instance}/databases/{db}/procedures/{proc}`
- `sybase://instances/{instance}/databases/{db}/schemas/{schema}` if schema-owner browsing is important.

Resource design rules:

- Resources should be safe to read repeatedly.
- Prefer resources for metadata and discovery, not side effects.
- Make URIs predictable so clients can navigate them programmatically.

### Prompts

Prompts should help the client assemble safe, high-signal requests. Good defaults:

- `select_instance_and_database`
  - Guide the user through choosing a target instance and DB.
- `explore_database_objects`
  - Help the user choose whether they want tables, views, or procedures.
- `generate_select_query`
  - Build a read-only query from user intent and chosen objects.
- `prepare_crud_change`
  - Gather table, key, payload, and safety constraints before mutation.
- `prepare_table_change`
  - Gather inputs for create/alter/drop table operations.
- `prepare_view_change`
  - Gather definition and dependency concerns.
- `prepare_procedure_change`
  - Gather procedure name, params, body, and execution notes.
- `prepare_procedure_call`
  - Gather ordered parameter inputs and expected OUT types.

Prompt design rules:

- Prompts should gather missing intent and shape it into typed tool inputs.
- Prompts should prefer structured outputs over free-form prose when possible.
- Prompts should distinguish exploration, querying, and mutation workflows.

### Elicitation

Elicitation is a core feature, not a thin add-on. Recommended staged elicitation flow:

1. Select instance
   - Show friendly label, alias, driver type, and environment tag if available.
2. Select database
   - Show configured DBs or discovered DBs for the chosen instance.
3. Select operation family
   - Query data, mutate data, browse objects, manage tables, manage views, manage procedures, call procedure.
4. Collect operation-specific inputs
   - Table/view/procedure name
   - Filters or key fields
   - Column payloads
   - SQL text when raw SQL is intentionally chosen
5. Confirm risky mutation actions
   - Especially drop/alter actions and unrestricted updates/deletes.

Elicitation design rules:

- Do not force users to type instance names if they can be chosen from config.
- Prefer staged narrowing over one large form.
- Preserve selected instance/database in session context when the protocol/client supports it.
- Use friendly labels for display, but stable aliases/IDs internally.
- For procedures, preserve parameter order explicitly.
- For object browsing, let elicitation branch by object type early.

## Configuration expectations

- Keep public config and secrets separate.
- Preconfigured Sybase instances should be stored in a way that is easy to surface through MCP Elicitation.
- Future config design should support at least:
  - instance alias
  - host/port or full JDBC URL
  - database name or selectable database list
  - driver type (`jconnect` / `jtds`) if both remain supported
  - username
  - password from a secret source
  - any metadata needed to present friendly labels in elicitation UIs
- Prefer config formats and file locations that are easy to manage on Windows.
- If the project introduces generated metadata caches or instance catalogs, document which files are authoritative and which are derived.
- Prefer config fields that support UI-friendly elicitation, for example:
  - `label`
  - `environment`
  - `defaultDatabase`
  - `allowedDatabases`
  - `driverJar`
  - `tags`

## Windows-specific guidance

- Treat Windows launch paths as first-class deliverables.
- Prefer providing both `.bat` and PowerShell launchers if the runtime is Java-based.
- Avoid Unix-only assumptions in paths, separators, environment variable syntax, and scripts.
- Prefer relative config resolution from the executable/script location when practical.
- Document how local driver jar paths are configured on Windows machines.
- If Bun or Python are used, ensure the default developer and production commands are Windows-friendly.

## Testing expectations

- Preserve or improve automated coverage for:
  - connection resolution
  - Elicitation option generation
  - Sybase metadata discovery
  - CRUD execution paths
  - DB object operations for tables, views, and stored procedures
  - Windows startup and configuration paths where practical
- If the current self-test harness becomes limiting, it is acceptable to replace it with a more maintainable test setup that still works on Windows and with the chosen runtime stack.
- Add focused tests for:
  - instance catalog parsing
  - database selection flow
  - object listing filters
  - procedure parameter ordering
  - protection against invalid SQL mode selection
  - Windows path handling for config and driver jars
