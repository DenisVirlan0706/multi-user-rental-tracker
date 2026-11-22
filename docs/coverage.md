# Coverage and verification

Verified on 22 November 2026 with:

```sh
mvn -B -Dsurefire.runOrder=random clean verify
```

All 204 tests passed, with no failures, errors or skipped tests. The randomized class
order also checks that the repository, seed and logging tests do not depend on each other.
Local verification used JDK 25.0.4.1 with compilation targeting Java 17 (`--release 17`).
The Java 17 container runtime remains part of the pending Docker check below.

| JaCoCo counter | Covered | Total | Coverage |
|---|---:|---:|---:|
| Instructions | 2710 | 2731 | 99.23% |
| Branches | 144 | 146 | 98.63% |
| Lines | 499 | 507 | 98.42% |
| Methods | 149 | 149 | 100% |

Open [the HTML report](coverage/index.html) for the package and source-line details.
The XML and CSV reports are committed alongside it.

## Remaining gaps

Eight source lines are not exercised: the outer unexpected-startup fallback in
`Main`, the equivalent fallback before the menu in `ConsoleApp.run`, and propagation
of end-of-input from inside a menu action. Unexpected errors during a menu action
are covered, including returning to the next menu choice without exposing internals.

Two branches are JDBC resource-cleanup exception paths in `Database.migrateUsers`.
The tests use real SQLite connections rather than driver mocks that force failures
while closing a statement or result set. Normal cleanup, failed initialization,
legacy migration, repeat startup and connection closing are covered.

## Other checks

- The executable JAR was run against a new SQLite file. It created an account,
  listed an item, then found that item after a second process reopened the file.
- Both `sample-data.sql` and a temporary copy of the bundled `app.db` were checked
  for working bcrypt demo credentials and listings across multiple owners.
- The ER diagram PNG was rendered from its Mermaid source and visually checked.
- `docker compose config --quiet` passed.
- A Docker build was attempted, but the local Docker Linux engine was unavailable
  (`docker_engine_linux` pipe missing). The image build and persistence across
  container replacement still need to be run on a working Docker installation.

Re-run the suite and refresh `docs/coverage` after merging authentication and
ownership changes; this report describes the current data/infrastructure branch.
