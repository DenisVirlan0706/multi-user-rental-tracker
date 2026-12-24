# Rental Tracker
Multi-user console rental tracker using Java 17, SQLite, Maven and JUnit 5.

Users register and log in, list items they own, browse and rent items owned by other users, and confirm returns of their own items. The project also provides credential storage and migration, demo data, structured logging, Docker and coverage.

## Run locally

```sh
mvn clean verify
java -jar target/rental-tracker.jar
```

The default database is app.db. Pass a different path to use another file:

```sh
java -jar target/rental-tracker.jar demo.db
```

The parent directory must already exist. Tables are created on startup; existing databases are migrated without removing users, items or rental history.

## Using the application

### Sign in

The application starts on the sign-in screen:

```text
=== Sign in ===
1) Log in
2) Register
3) Exit
```

- Register creates an account and logs you in immediately.
- Log in checks the password against the stored bcrypt hash. An unknown username and a wrong password give the same message (Invalid username or password.), so the screen does not reveal which usernames exist.
- Choosing Exit here leaves the application without logging in.

Account rules:

| Field | Rule |
|---|---|
| Username | 3 to 20 characters after trimming; letters, digits and _ only; must be unique |
| Password | At least 8 characters, at most 72 bytes in UTF-8 (the bcrypt limit) |

### Main menu

```text
=== Rental tracker ===
1) List an item
2) View my inventory
3) Browse and rent an item
4) Confirm a return
5) Exit
6) Log out
```

Log out returns to the sign-in screen, where another user can log in. Lists show five entries per page, with next and previous options only when they exist.

### Who can do what

| Action | Who |
|---|---|
| List an item | Any logged-in user; the item belongs to the person who lists it |
| View inventory, delist, relist | The owner of the item only |
| Browse items to rent | Any logged-in user; the list contains available items owned by other users |
| Rent an item | Any logged-in user except the owner; the renter is the logged-in user |
| See items that are out and confirm a return | The owner of the items only |

Business rules:

- An item is available, rented or unlisted. Only available items can be rented.
- A rental lasts at least one day; its end time is the start time plus the days entered.
- An owner cannot rent their own item.
- A rented item cannot be relisted while its rental is active. An item delisted while out stays unlisted after the return is confirmed.
- Item name: required, at most 100 characters. Description: required, at most 500. Cost per day: zero or more.

Every operation that needs a logged-in user refuses with You must be logged in. when nobody is logged in. Operations on someone else's item are refused with You can only modify your own items.

## Demo walkthrough

Use a new database file so the steps match exactly:

```sh
java -jar target/rental-tracker.jar walkthrough.db
```

1. Choose 2 (Register) and create alice with a password of at least 8 characters.
1. Choose 1 (List an item) and enter a name, a description and a cost per day.
1. Choose 6 (Log out), then 2 (Register) and create bob.
1. Choose 3 (Browse and rent an item). Alice's item is listed. Open it, choose 1 (Rent) and enter a number of days. The screen shows the date the rental ends.
1. Choose 6, then 1 (Log in) as alice.
1. Choose 4 (Confirm a return). Bob's rental is listed with the renter and the dates. Open it and choose 1 to confirm. The item becomes available again.
1. Choose 2 (View my inventory) to check that the item is available.

## Docker

Docker builds and tests the application using Java 17, then runs the executable JAR in a JRE image. No local Java or Maven installation is needed.

```sh
docker build -t rental-tracker .
docker run --rm -it --volume rental-data:/data rental-tracker
```

The database lives at /data/app.db. The named volume receives the bundled demo database on its first use. Later starts and image rebuilds reuse the same data. The app runs as UID/GID 10001:10001; a bind-mounted directory must be writable by that user.

Alternatively, use the Compose configuration:

```sh
docker compose build
docker compose run --rm app
```

To check persistence, list an item, exit, and run the same command again. The item should still be in the inventory. Repeat after rebuilding the image. Keep the same volume name; removing the volume removes its database and log.

For an empty database in the same volume, pass another filename:

```sh
docker run --rm -it --volume rental-data:/data rental-tracker /data/empty.db
```

## Demo data

sample-data.sql contains four users and ten items owned by Liisa and Meelis. Seven items are available, with active and closed rentals for the state transitions. The bundled app.db also retains saved records from earlier demo sessions.

| Username | Demo password |
|---|---|
| liisa | liisa-demo-123 |
| meelis | meelis-demo-123 |
| kati | kati-demo-123 |
| toomas | toomas-demo-123 |

Only bcrypt hashes are stored in password_hash. They were produced with PasswordHasher.hash(...) and are checked against these passwords by the tests. These accounts can be used on the sign-in screen with the bundled app.db. The credentials are for development only.

To create a separate database from the SQL files, run these commands in a shell with the SQLite CLI installed, using a new filename:

```sh
sqlite3 fresh-demo.db ".read src/main/resources/schema.sql"
sqlite3 fresh-demo.db ".read sample-data.sql"
java -jar target/rental-tracker.jar fresh-demo.db
```

The seed script is intended for a fresh database. Existing application databases receive the password_hash migration automatically when opened by the app.

## Logging

Application logs go to stderr; menus and user messages go to stdout. If `RENTAL_LOG_PATH` is set, each log line is also appended to that file.

With Compose, the named volume `rental-data` holds both the SQLite database and the application log. Their paths inside the container are set by `RENTAL_DB_PATH` and `RENTAL_LOG_PATH` in `compose.yaml`. To read the log:

```sh
docker compose run --rm --entrypoint cat app /data/app.log
```

When running locally, stderr can be redirected to a file:

```sh
java -jar target/rental-tracker.jar 2> rental-tracker.log
```

```text
2026-11-22T10:00:00Z | INFO  | rental.created | item_id=7 rental_id=42 renter_id=3
2026-11-22T10:01:00Z | WARN  | validation.failed | entity=Item field=cost_per_day reason=negative
```

All layers use AppLogger. Entries contain a UTC timestamp, level, event and sorted context fields. Successful changes and connection lifecycle use INFO, rejected input and constraints use WARN, and database, mapping or unexpected failures use ERROR. Context contains IDs and fixed error codes rather than input values or exception messages. Password and credential fields are redacted, and bcrypt values are redacted even if passed under another field name. Repository errors shown in the console do not contain raw SQLite messages.

Rejected usernames and passwords are logged as validation.failed with entity=User, the name of the field and a fixed reason (for example too_short); the values themselves are never written.

## Architecture

| Layer | Package | Responsibility |
|---|---|---|
| Transport | transport | Console input/output, sign-in screen, menus, paging |
| Service | service | Business rules, authentication (AuthService, Session), validators, ownership checks and item state transitions |
| Repository | repository, repository.sqlite | Prepared statements and row mapping |
| Infrastructure | infrastructure | Database lifecycle, migration, hashing, logging |
| Domain | domain, exception | Records, enums and exception types |

org.example.Main wires the application. Services depend on repository interfaces. The logged-in user lives in Session; services read the current user from it, so the console never passes user ids around. OwnershipChecker is the single place that decides whether the current user owns an item. The database schema and relationships are in the [ER diagram](docs/er-diagram.md), with a [PNG copy](docs/er-diagram.png). See [integration notes](docs/integration.md) for the authentication contract.

## Tests and coverage

```sh
mvn clean verify
```

Tests use real, isolated SQLite files. They cover repository operations and constraints, legacy migration, credential queries, both seed sources, service behavior, the sign-in screen and menus, ownership rules, validators, structured logging and the absence of credentials from logs.

JaCoCo writes its report to target/site/jacoco/index.html. A committed copy is in docs/coverage/index.html; see [coverage notes](docs/coverage.md) for the results and remaining gaps.

After a full test run, refresh the committed report on PowerShell with:

```powershell
Copy-Item target/site/jacoco/* docs/coverage/ -Recurse -Force
```

Or on Linux/macOS:

```sh
cp -R target/site/jacoco/. docs/coverage/
```

## CI pipeline

The workflow in `.github/workflows` (GitHub Actions) runs on every push to any branch and on pull requests. The single job, `build`, runs on Ubuntu:

1. Checks out a clean copy of the repository.
2. Sets up Java 17 (Temurin) with the Maven cache.
3. Runs `mvn -B clean verify`, which builds the project and runs the full test suite.
4. Uploads the JaCoCo report as the `jacoco-report` artifact, even when an earlier step fails. Download it from the run page under the Actions tab. If the build stops before the report is generated, there is nothing to upload.

`main` does not accept direct pushes. `build` is a required check, so a pull request with a failing test cannot be merged.

## Known limitations

- Passwords are read from standard input like any other line, so the terminal echoes them while they are typed.
- There is no password change, account deletion or lockout after failed logins.
- A session lasts only while the application runs; the next start shows the sign-in screen again.

