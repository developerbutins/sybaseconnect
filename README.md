# sybaseconnect

A zero-dependency Java CLI for Sybase ASE 12.5 style workflows.

## Features

- Multiple connection aliases
- Separate public and private configuration
- `jConnect` and `jTDS` driver selection per alias
- SQL query and statement execution
- View querying
- CSV and JSON export
- Stored procedure execution with IN/OUT parameters and result sets
- Interactive shell with connection switching and transactions

## Layout

- `bin/sybase.sh`: runtime launcher
- `conf/app.properties.example`: public configuration template
- `conf/secrets.properties.example`: local secret template
- `scripts/build.sh`: builds a distributable layout
- `scripts/test.sh`: compiles and runs self-tests

## Build

```bash
./scripts/build.sh
```

Build output is written to `dist/`.

## Test

```bash
./scripts/test.sh
```

## Runtime configuration

Edit `conf/app.properties` for public settings and create `conf/secrets.properties`
from the example template for local passwords:

```bash
cp conf/secrets.properties.example conf/secrets.properties
```

Public configuration goes into `conf/app.properties`.
Passwords go into `conf/secrets.properties`.

Password priority:

1. `--password`
2. `SYBASE_PASSWORD_<ALIAS>`
3. `SYBASE_PASSWORD`
4. `secret.<alias>.password`

The alias environment variable name is normalized to upper case with non-alphanumeric
characters replaced by `_`.

## Example commands

```bash
./bin/sybase.sh connections
./bin/sybase.sh test --conn prod_fin_read
./bin/sybase.sh query --conn prod_fin_read --sql "select top 5 * from dbo.accounts"
./bin/sybase.sh view --conn prod_fin_read --name dbo.accounts_v --limit 20
./bin/sybase.sh exec --conn prod_fin_write --sql "update dbo.jobs set status = 'DONE' where job_id = 1001"
./bin/sybase.sh export --conn prod_fin_read --sql "select * from dbo.accounts" --file out/accounts.csv --format csv
./bin/sybase.sh proc --conn prod_fin_write --name dbo.run_job --in job_id=1001 --out status=INTEGER
./bin/sybase.sh shell --conn prod_fin_read
```

## Stored procedure notes

Procedure parameter order follows the order of repeated `--in` and `--out` flags, for example:

```bash
./bin/sybase.sh proc --name dbo.my_proc --in p_id=10 --out p_status=INTEGER --in p_flag=Y
```

## Distribution notes

The target machine only needs:

- a Java runtime
- the built application jar
- `conf/app.properties`
- `conf/secrets.properties`
- the `jConnect` and `jTDS` jars referenced by configuration
