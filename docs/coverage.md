# Test coverage

Coverage is measured with JaCoCo during `mvn clean verify`. The report is written to
`target/site/jacoco/index.html`; a committed copy is in [coverage/index.html](coverage/index.html).

To refresh the committed copy after a full test run, on PowerShell:

```powershell
Copy-Item target/site/jacoco/* docs/coverage/ -Recurse -Force
```

Or on Linux/macOS:

```sh
cp -R target/site/jacoco/. docs/coverage/
```

## Results

280 tests, 37 classes.

| Counter | Covered | Missed | Coverage |
|---|---|---|---|
| Instructions | 3135 | 70 | 97.8% |
| Branches | 199 | 2 | 99.0% |

Every class is fully covered except the four listed below.

| Class | Missed instructions | Missed branches |
|---|---|---|
| `UserValidator` | 24 | 0 |
| `ItemValidator` | 20 | 0 |
| `Main` | 14 | 0 |
| `ConsoleApp` | 12 | 0 |
| `Database` | 0 | 2 |

## Remaining gaps

- **`UserValidator`, `ItemValidator`.** All branches are covered (18 of 18 and 14 of 14):
  every rule is tested for both a valid and an invalid value. The missed instructions are
  the code after the calls to the private `fail(...)` helper, which always throws and logs
  the rejection, so they cannot run. `RentalValidator` uses a helper that returns the
  exception instead and shows no gap.
- **`Main`.** The entry point is wired for tests through `Main.run(...)` and an
  exit handler that tests replace. The uncovered instructions are on failure and
  construction paths that a test cannot reach without shutting down the test JVM.
- **`ConsoleApp`.** 12 of 886 instructions (1.4%) are in rarely reached console branches.
- **`Database`.** Two of the 14 branches in the connection and migration code are not
  exercised.

## What the tests cover

Tests use real, isolated SQLite files. They cover repository operations and constraints,
legacy migration, credential queries, both seed sources, authentication (register, login
and logout, including accounts without a stored hash), validators, ownership rules,
service behavior, the sign-in screen and menus, structured logging and the absence of
credentials from logs.
