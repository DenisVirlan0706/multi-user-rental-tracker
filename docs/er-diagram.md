# ER diagram

Source of truth: [`src/main/resources/schema.sql`](../src/main/resources/schema.sql).
A rendered copy of the diagram below is in [`er-diagram.png`](er-diagram.png).

```mermaid
erDiagram
    users ||--o{ listed_items : "owns (owner_id)"
    users ||--o{ rentals : "rents (renter_id)"
    listed_items ||--o{ rentals : "is rented in (item_id)"

    users {
        INTEGER id PK "AUTOINCREMENT"
        TEXT username UK "NOT NULL"
        TEXT password_hash "NULL for legacy accounts, bcrypt hash otherwise"
        TEXT created_at "NOT NULL, DEFAULT now (local time)"
    }

    listed_items {
        INTEGER item_id PK "AUTOINCREMENT"
        INTEGER owner_id FK "NOT NULL, references users.id"
        TEXT item_name "NOT NULL"
        TEXT description "NOT NULL"
        INTEGER cost_per_day "NOT NULL, CHECK >= 0"
        TEXT status "NOT NULL, DEFAULT available, CHECK available | rented | unlisted"
        TEXT created_at "NOT NULL, DEFAULT now (local time)"
    }

    rentals {
        INTEGER rental_id PK "AUTOINCREMENT"
        INTEGER item_id FK "NOT NULL, references listed_items.item_id"
        INTEGER renter_id FK "NOT NULL, references users.id"
        TEXT start_time "NOT NULL"
        TEXT end_time "NOT NULL, CHECK end_time > start_time"
        TEXT returned_at "NULL until returned"
        TEXT status "NOT NULL, DEFAULT active, CHECK active | closed"
    }
```

## Relationships

| From | To | Cardinality | Meaning |
|---|---|---|---|
| `listed_items.owner_id` | `users.id` | many to one | every item has exactly one owner |
| `rentals.renter_id` | `users.id` | many to one | every rental has exactly one renter |
| `rentals.item_id` | `listed_items.item_id` | many to one | an item keeps its whole rental history |

## Constraints that are not visible in the diagram

- `PRAGMA foreign_keys = ON` is run on every connection, so the foreign keys are enforced.
- `ux_rentals_one_active_per_item`: a partial UNIQUE index on `rentals(item_id) WHERE status = 'active'`,
  so an item can never be out on two active rentals at once.
- `ix_listed_items_owner`: an index on `listed_items(owner_id)` for the inventory lookup.
- Timestamps are stored as `TEXT` in the form `YYYY-MM-DD HH:MM:SS`, which sorts chronologically.
- Nothing is deleted: items are soft-removed through `status = 'unlisted'` and rentals are closed, not removed.
- `password_hash` stays nullable while the old menu still creates accounts without passwords.
  Auth registration must use `insert(username, passwordHash)`. A missing hash cannot be used to log in.
- On startup, `Database` checks `PRAGMA table_info(users)` and adds `password_hash TEXT` if needed.
  Existing accounts, IDs, items and rentals are preserved. Older files may retain an unused
  `password` column; authentication reads only `password_hash`.
