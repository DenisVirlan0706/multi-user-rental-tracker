# Authentication and infrastructure integration

## User repository contract

```java
User insert(String username, String passwordHash);
Optional<String> findPasswordHash(String username);
```

Both methods are declared on `UserRepository` and implemented in `SqliteUserRepository`
with prepared statements. Insert returns the stored user with its generated ID and
timestamp. Duplicate usernames still raise `UniqueViolationException`.

`findPasswordHash` returns empty for an unknown username or a legacy account without
a credential. Authentication must reject either case. The repository stores the hash
it receives; the authentication service must call `PasswordHasher.hash(password)`
before insert and `PasswordHasher.verify(password, hash)` at login.

The old `insert(String username)`, `UserService.createOwner` and first-owner menu remain
compatible for now. `password_hash` is nullable for that transition. Remove these
paths when register/login is integrated, then consider enforcing NOT NULL in a
separate migration. `User` continues to expose only ID, username and creation time.

## Existing databases

Startup checks the columns of `users` and runs this statement once if needed:

```sql
ALTER TABLE users ADD COLUMN password_hash TEXT;
```

This preserves all records and does not assign passwords to legacy accounts.
The obsolete `password` column may still exist in an older file and is ignored.
No plaintext credentials are copied from it.

The four demo credentials are listed in the README. Both the SQL seed and bundled
database are tested with the existing `PasswordHasher`; no hashing stub is needed.

## Logging from the authentication service and validators

Use the same shared logger as the existing layers:

```java
AppLogger.get().info("auth.login", Map.of("user_id", user.id()));
AppLogger.get().warn("auth.rejected", Map.of("reason", "invalid_credentials"));
AppLogger.get().warn("validation.failed",
        Map.of("entity", "User", "field", "username", "reason", "blank"));
```

Pass IDs and fixed categories. Never pass a password, hash, username, other raw input,
an exception message or a stack trace. The logger redacts sensitive field names and
bcrypt values as an additional safeguard, but cannot identify arbitrary plaintext
passed under an unrelated key.

When moving validation into the entity validators, move the corresponding
`validation.failed` entries there too so a rejected value produces one validation event.
Keep successful rental events after all related writes have succeeded.

## Merge order

The credential-storage commit is independent of logging and Docker and can be reviewed
first. Merge the data changes before integrating the authentication branch. If that
branch already declares these methods or contains stubs, retain one declaration per
method and the prepared-statement implementations from this branch.

Each branch should go through a pull request reviewed by the other developer.
