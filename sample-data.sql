-- Sample data for development and the demo. Load it into a database created from schema.sql:
--   sqlite3 app.db < src/main/resources/schema.sql
--   sqlite3 app.db < sample-data.sql
--
-- Demo passwords are documented in README.md. Hashes were made with PasswordHasher.hash().
-- Liisa and Meelis both own listings; Liisa has 7 items for the paging demo.
-- Ladder and Drill are out on active rentals, Tent was delisted while out (relist is blocked
-- until it is returned), Sander has a closed rental in its history.

PRAGMA foreign_keys = ON;
BEGIN TRANSACTION;

INSERT INTO users (id, username, password_hash, created_at) VALUES
    (1, 'liisa',  '$2b$10$9.JYdug3Imi05V4VqSgpfez/qy5EZ5hHhwpQYoMIZN70jHNtK3Xzi', '2026-06-01 09:00:00'),
    (2, 'meelis', '$2b$10$01blg8f08lOt/p4n3Y5zTuvBXbngHT.wwVChY2wCdQ.hQ97yN7nJq', '2026-06-10 18:20:00'),
    (3, 'kati',   '$2b$10$.t6dqF0ROTQF7CmU70MqGe/oCRnkeNHpU0kDUnQHxbpEQC2UcVClS', '2026-06-12 11:05:00'),
    (4, 'toomas', '$2b$10$nEnOUaWYMgPpen.tte8XxOK9TfwPAMl8BOATdRfKhUSVdKLB1G2YK', '2026-06-14 16:45:00');

INSERT INTO listed_items (item_id, owner_id, item_name, description, cost_per_day, status, created_at) VALUES
    (1, 1, 'Ladder',          '6-step aluminium ladder',             5,  'rented',    '2026-06-01 09:10:00'),
    (2, 1, 'Drill',           'Cordless drill with 2 batteries',     8,  'rented',    '2026-06-01 09:15:00'),
    (3, 1, 'Tent',            '4-person camping tent',               12, 'unlisted',  '2026-06-02 20:00:00'),
    (4, 1, 'Sander',          'Orbital sander with sanding pads',    6,  'available', '2026-06-03 10:30:00'),
    (5, 2, 'Chainsaw',        'Petrol chainsaw, 40 cm bar',          15, 'available', '2026-06-05 08:45:00'),
    (6, 2, 'Pressure washer', '150 bar pressure washer with hose',   10, 'available', '2026-06-07 13:00:00'),
    (7, 2, 'Kayak',           'Sit-on-top kayak with paddle',        20, 'available', '2026-06-09 17:30:00'),
    (8, 1, 'Workbench',       'Folding workbench with clamps',       7, 'available', '2026-06-10 09:00:00'),
    (9, 1, 'Circular saw',    'Circular saw with guide rail',        5, 'available', '2026-06-10 09:15:00'),
    (10, 1, 'Tile cutter',    'Manual tile cutter, 60 cm',            6, 'available', '2026-06-10 09:30:00');

INSERT INTO rentals (rental_id, item_id, renter_id, start_time, end_time, returned_at, status) VALUES
    (1, 4, 4, '2026-09-01 10:00:00', '2026-09-03 10:00:00', '2026-09-03 17:20:00', 'closed'),
    (2, 1, 2, '2026-10-30 10:00:00', '2026-11-04 10:00:00', NULL,                  'active'),
    (3, 2, 3, '2026-10-31 12:00:00', '2026-11-03 12:00:00', NULL,                  'active'),
    (4, 3, 4, '2026-10-25 09:00:00', '2026-11-08 09:00:00', NULL,                  'active');

COMMIT;
