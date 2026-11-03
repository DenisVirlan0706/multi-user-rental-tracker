package org.example;

import exception.DatabaseConnectionException;
import infrastructure.Database;
import repository.sqlite.SqliteItemRepository;
import repository.sqlite.SqliteRentalRepository;
import repository.sqlite.SqliteUserRepository;
import service.ItemService;
import service.RentalService;
import service.UserService;
import transport.ConsoleApp;

import java.time.Clock;

public class Main {
    private static final String DEFAULT_DB_PATH = "app.db";

    public static void main(String[] args) {
        String path = args.length > 0 ? args[0] : DEFAULT_DB_PATH;

        try (Database db = new Database(path)) {
            SqliteUserRepository users = new SqliteUserRepository(db);
            SqliteItemRepository items = new SqliteItemRepository(db);
            SqliteRentalRepository rentals = new SqliteRentalRepository(db);

            Clock clock = Clock.systemDefaultZone();
            UserService userService = new UserService(users);
            ItemService itemService = new ItemService(items, rentals);
            RentalService rentalService = new RentalService(items, rentals, users, clock);

            new ConsoleApp(System.in, System.out, userService, itemService, rentalService).run();
        } catch (DatabaseConnectionException e) {
            System.err.println("Error: " + e.getMessage());
            System.exit(1);
        }
    }
}