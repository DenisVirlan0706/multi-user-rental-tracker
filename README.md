# Rental Tracker

Multi-user console rental tracker using Java 17, SQLite, Maven and JUnit 5.

Users register and log in, list items they own, browse and rent items owned by other users, and confirm returns of their own items. The project also provides credential storage and migration, demo data, structured logging, Docker, continuous integration and coverage.

## Run locally

```sh
mvn clean verify
java -jar target/rental-tracker.jar
```

The default database is `app.db`. Pass a different path to use another file:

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

- **Register** creates an account and logs you in immediately.
- **Log in** checks the password against the stored bcrypt hash. An unknown username and a wrong password give the same message (`Invalid username or password.`), so the screen does not reveal which usernames exist.
- **Exit** here leaves the application without logging in.

Account rules:

| Field | Rule |
| --- | --- |
| Username | 3 to 20 characters after trimming; letters, digits and `_` only; must be unique |
| Password | 8 to 72 characters (bcrypt only uses the first 72 bytes) |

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
| --- | --- |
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

Every operation that needs a logged-in user refuses with `You must be logged in.` when nobody is logged in. Operations on someone else's item are refused with `You can only modify your own items.`

### Demo walkthrough

Use a new database file so the steps match exactly:

```sh
java -jar target/rental-tracker.jar walkthrough.db
```

1. Choose 2 (Register) and create `alice` with a password of at least 8 characters.
2. Choose 1 (List an item) and enter a name, a description and a cost per day.
3. Choose 6 (Log out), then 2 (Register) and create `bob`.
4. Choose 3 (Browse and rent an item). Alice's item is listed. Open it, choose 1 (Rent) and enter a number of days. The screen shows the date the rental ends.
5. Choose 6, then 1 (Log in) as `alice`.
6. Choose 4 (Confirm a return). Bob's rental is listed with the renter and the dates. Open it and choose 1 to confirm. The item becomes available again.
7. Choose 2 (View my inventory) to check that the item is available.

## Configuration

The database path is resolved in this order:

1. The first command-line argument
2. The `RENTAL_DB_PATH` environment variable
3. The default path, `app.db`

If `RENTAL_DB_PATH` is unset, empty, or contains only whitespace, it is ignored and resolution falls back to `app.db` (when no argument is given).

## Docker

Docker builds and tests the application using Java 17, then runs the executable JAR in a JRE image. No local Java or Maven installation is needed.

```sh
docker build -t rental-tracker .
docker run --rm -it --volume rental-data:/data -e RENTAL_DB_PATH=/data/app.db rental-tracker
```

The database lives at `/data/app.db`. The named volume receives the bundled demo database on its first use. Later starts and image rebuilds reuse the same data. The app runs as UID/GID `10001:10001`; a bind-mounted directory must be writable by that user.

For an empty database in the same volume, pass another filename. The command-line argument takes priority over the environment variable:

```sh
docker run --rm -it --volume rental-data:/data rental-tracker /data/empty.db
```

### Running with Docker Compose

Build the image and start the application interactively:

```sh
docker compose build
docker compose run --rm app
```

The first build runs the full test suite inside the image, so it can take a few minutes. Later builds are faster thanks to Docker's layer cache.

The command uses `run --rm` instead of `up` because the application is interactive: it reads from standard input and writes to the terminal instead of running as a background service. `--rm` removes the temporary container when you exit.

The database lives in the named Docker volume `rental-data`, mounted at `/data`. `compose.yaml` sets the `RENTAL_DB_PATH` environment variable to `/data/app.db`, so the data survives container removal and image rebuilds.

### Verifying data persistence

1. Start the application with `docker compose run --rm app`, log in, and create an item.
2. Exit the application and remove the Compose resources while keeping the volume:

   ```sh
   docker compose down
   ```

3. Start the application again with `docker compose run --rm app` and check that the item is still there.

> **Warning:** do not use `docker compose down -v` (or `--volumes`). It deletes the `rental-data` volume together with all stored data.

## Demo data

`sample-data.sql` contains four users and ten items owned by Liisa and Meelis. Seven items are available, with active and closed rentals for the state transitions. The bundled `app.db` also retains saved records from earlier demo sessions.

| Username | Demo password |
| --- | --- |
| liisa | liisa-demo-123 |
| meelis | meelis-demo-123 |
| kati | kati-demo-123 |
| toomas | toomas-demo-123 |

Only bcrypt hashes are stored in `password_hash`. They were produced with `PasswordHasher.hash(...)` and are checked against these passwords by the tests. These accounts can be used on the sign-in screen with the bundled `app.db`. The credentials are for development only.

To create a separate database from the SQL files, run these commands in a shell with the SQLite CLI installed, using a new filename:

```sh
sqlite3 fresh-demo.db ".read src/main/resources/schema.sql"
sqlite3 fresh-demo.db ".read sample-data.sql"
java -jar target/rental-tracker.jar fresh-demo.db
```

The seed script is intended for a fresh database. Existing application databases receive the `password_hash` migration automatically when opened by the app.

## Logging

Application logs go to stderr; menus and user messages go to stdout:

```sh
java -jar target/rental-tracker.jar 2> rental-tracker.log
```

```text
2026-11-22T10:00:00Z | INFO  | rental.created | item_id=7 rental_id=42 renter_id=3
2026-11-22T10:01:00Z | WARN  | validation.failed | entity=Item field=cost_per_day reason=negative
```

All layers use `AppLogger`. Entries contain a UTC timestamp, level, event and sorted context fields. Successful changes and connection lifecycle use INFO, rejected input and constraints use WARN, and database, mapping or unexpected failures use ERROR. Context contains IDs and fixed error codes rather than input values or exception messages. Password and credential fields are redacted, and bcrypt values are redacted even if passed under another field name. Repository errors shown in the console do not contain raw SQLite messages.

Rejected usernames and passwords are logged as `validation.failed` with `entity=User`, the name of the field and a fixed reason (for example `too_short`); the values themselves are never written.

## Architecture

| Layer | Package | Responsibility |
| --- | --- | --- |
| Transport | `transport` | Console input/output, sign-in screen, menus, paging |
| Service | `service` | Business rules, authentication (`AuthService`, `Session`), validators, ownership checks and item state transitions |
| Repository | `repository`, `repository.sqlite` | Prepared statements and row mapping |
| Infrastructure | `infrastructure` | Database lifecycle, migration, hashing, logging |
| Domain | `domain`, `exception` | Records, enums and exception types |

`org.example.Main` wires the application. Services depend on repository interfaces. The logged-in user lives in `Session`; services read the current user from it, so the console never passes user ids around. `OwnershipChecker` is the single place that decides whether the current user owns an item. The database schema and relationships are in the ER diagram, with a PNG copy. See the integration notes for the authentication contract.

## Tests and coverage

```sh
mvn clean verify
```

Tests use real, isolated SQLite files. They cover repository operations and constraints, legacy migration, credential queries, both seed sources, service behavior, the sign-in screen and menus, ownership rules, validators, the database path resolution (argument, environment variable, default), structured logging and the absence of credentials from logs.

JaCoCo writes its report to `target/site/jacoco/index.html`. A committed copy is in `docs/coverage/index.html`; see the coverage notes for the results and remaining gaps.

After a full test run, refresh the committed report on PowerShell with:

```powershell
Copy-Item target/site/jacoco/* docs/coverage/ -Recurse -Force
```

Or on Linux/macOS:

```sh
cp -R target/site/jacoco/. docs/coverage/
```

## Continuous integration

The GitHub Actions workflow in `.github/workflows/ci.yml` runs on every push (on any branch) and on every pull request. On a clean runner it checks out the repository, sets up JDK 17 (Temurin) with Maven dependency caching, runs `mvn -B clean verify`, and uploads the JaCoCo report as a build artifact.

To download the coverage report, open the **Actions** tab on GitHub, select a workflow run, scroll to **Artifacts**, and download `jacoco-report`.

## Branch protection

The `main` branch is protected by a GitHub ruleset:

- Changes must go through a pull request.
- The `build` status check from the CI workflow must pass before a pull request can be merged.

A pull request with a failing test cannot be merged:

![Merge blocked by a failing required check](docs/screenshots/branch-protection-blocked.png)

## Known limitations

- Passwords are read from standard input like any other line, so the terminal echoes them while they are typed.
- There is no password change, account deletion or lockout after failed logins.
- A session lasts only while the application runs; the next start shows the sign-in screen again.
