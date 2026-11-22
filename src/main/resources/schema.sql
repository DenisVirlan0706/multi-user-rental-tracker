-- Rental tracker schema. Every statement is idempotent, so it runs on each start-up.
-- Timestamps are TEXT in local time, format 'YYYY-MM-DD HH:MM:SS'.

CREATE TABLE IF NOT EXISTS users (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    username   TEXT    NOT NULL UNIQUE,
    password_hash TEXT,
    created_at TEXT    NOT NULL DEFAULT (strftime('%Y-%m-%d %H:%M:%S', 'now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS listed_items (
    item_id      INTEGER PRIMARY KEY AUTOINCREMENT,
    owner_id     INTEGER NOT NULL REFERENCES users (id),
    item_name    TEXT    NOT NULL,
    description  TEXT    NOT NULL,
    cost_per_day INTEGER NOT NULL CHECK (cost_per_day >= 0),
    status       TEXT    NOT NULL DEFAULT 'available'
                         CHECK (status IN ('available', 'rented', 'unlisted')),
    created_at   TEXT    NOT NULL DEFAULT (strftime('%Y-%m-%d %H:%M:%S', 'now', 'localtime'))
);

CREATE TABLE IF NOT EXISTS rentals (
    rental_id   INTEGER PRIMARY KEY AUTOINCREMENT,
    item_id     INTEGER NOT NULL REFERENCES listed_items (item_id),
    renter_id   INTEGER NOT NULL REFERENCES users (id),
    start_time  TEXT    NOT NULL,
    end_time    TEXT    NOT NULL,
    returned_at TEXT,
    status      TEXT    NOT NULL DEFAULT 'active'
                        CHECK (status IN ('active', 'closed')),
    CHECK (end_time > start_time)
);

-- An item can be out on at most one active rental at a time.
CREATE UNIQUE INDEX IF NOT EXISTS ux_rentals_one_active_per_item
    ON rentals (item_id) WHERE status = 'active';

CREATE INDEX IF NOT EXISTS ix_listed_items_owner ON listed_items (owner_id);
