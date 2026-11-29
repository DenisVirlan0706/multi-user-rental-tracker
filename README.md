# Rental Tracker

Console rental tracker using Java 17, SQLite, Maven and JUnit 5.

This branch provides the data and infrastructure for the multi-user upgrade:
credential storage and migration, demo data, structured logging, Docker and coverage.
The register/login menu, entity validators and ownership checks are developed separately.
The current console still loads the first owner account automatically.

## Run locally

```sh
mvn clean verify
java -jar target/rental-tracker.jar
```

The default database is `app.db`. Pass a different path to use another file:

```sh
java -jar target/rental-tracker.jar demo.db
```

The parent directory must already exist. Tables are created on startup; existing
databases are migrated without removing users, items or rental history.

## Docker

Docker builds and tests the application using Java 17, then runs the executable JAR
in a JRE image. No local Java or Maven installation is needed.

```sh
docker build -t rental-tracker .
docker run --rm -it --volume rental-data:/data rental-tracker
```

The database lives at `/data/app.db`. The named volume receives the bundled demo
database on its first use. Later starts and image rebuilds reuse the same data.
The app runs as UID/GID `10001:10001`; a bind-mounted directory must be writable by that user.

Alternatively, use the Compose configuration:

```sh
docker compose build
docker compose run --rm tracker
```

To check persistence, list an item, exit, and run the same command again. The item
should still be in the inventory. Repeat after rebuilding the image. Keep the
same volume name; removing the volume removes its database.

For an empty database in the same volume, pass another filename:

```sh
docker run --rm -it --volume rental-data:/data rental-tracker /data/empty.db
```

## Demo data

`sample-data.sql` contains four users and ten items owned by Liisa and Meelis.
Seven items are available, with active and closed rentals for the state transitions.
The bundled `app.db` also retains saved records from earlier demo sessions.

| Username | Demo password |
|---|---|
| `liisa` | `liisa-demo-123` |
| `meelis` | `meelis-demo-123` |
| `kati` | `kati-demo-123` |
| `toomas` | `toomas-demo-123` |

Only bcrypt hashes are stored in `password_hash`. They were produced with
`PasswordHasher.hash(...)` and are checked against these passwords by the tests.
These credentials are for development. Login through the console becomes available
when the authentication branch is merged.

To create a separate database from the SQL files, run these commands in a shell
with the SQLite CLI installed, using a new filename:

```sh
sqlite3 fresh-demo.db ".read src/main/resources/schema.sql"
sqlite3 fresh-demo.db ".read sample-data.sql"
java -jar target/rental-tracker.jar fresh-demo.db
```

The seed script is intended for a fresh database. Existing application databases
receive the `password_hash` migration automatically when opened by the app.

## Logging

Application logs go to stderr; menus and user messages go to stdout:

```sh
java -jar target/rental-tracker.jar 2> rental-tracker.log
```

```text
2026-11-22T10:00:00Z | INFO  | rental.created | item_id=7 rental_id=42 renter_id=3
2026-11-22T10:01:00Z | WARN  | validation.failed | entity=Item field=cost_per_day reason=negative
```

All layers use `AppLogger`. Entries contain a UTC timestamp, level, event and sorted
context fields. Successful changes and connection lifecycle use INFO, rejected input
and constraints use WARN, and database, mapping or unexpected failures use ERROR.
Context contains IDs and fixed error codes rather than input values or exception
messages. Password and credential fields are redacted, and bcrypt values are redacted
even if passed under another field name. Repository errors shown in the console do
not contain raw SQLite messages.

## Architecture

| Layer | Package | Responsibility |
|---|---|---|
| Transport | `transport` | Console input/output, menus, paging |
| Service | `service` | Business rules and item state transitions |
| Repository | `repository`, `repository.sqlite` | Prepared statements and row mapping |
| Infrastructure | `infrastructure` | Database lifecycle, migration, hashing, logging |
| Domain | `domain`, `exception` | Records, enums and exception types |

`org.example.Main` wires the application. Services depend on repository interfaces.
The database schema and relationships are in [the ER diagram](docs/er-diagram.md),
with a [PNG copy](docs/er-diagram.png).
See [integration notes](docs/integration.md) for the authentication contract.

## Tests and coverage

```sh
mvn clean verify
```

Tests use real, isolated SQLite files. They cover repository operations and constraints,
legacy migration, credential queries, both seed sources, service behavior, the console,
structured logging and the absence of credentials from logs.

JaCoCo writes its report to `target/site/jacoco/index.html`. A committed copy is in
[docs/coverage/index.html](docs/coverage/index.html); see [coverage notes](docs/coverage.md)
for the results and remaining gaps.

After a full test run, refresh the committed report on PowerShell with:

```powershell
Copy-Item target/site/jacoco/* docs/coverage/ -Recurse -Force
```

Or on Linux/macOS:

```sh
cp -R target/site/jacoco/. docs/coverage/
```
