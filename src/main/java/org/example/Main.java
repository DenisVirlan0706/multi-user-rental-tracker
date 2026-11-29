package org.example;

import exception.DatabaseConnectionException;
import infrastructure.Database;

import infrastructure.PasswordHasher;

import infrastructure.AppLogger;

import repository.sqlite.SqliteItemRepository;
import repository.sqlite.SqliteRentalRepository;
import repository.sqlite.SqliteUserRepository;
import service.*;
import transport.ConsoleApp;

import java.io.InputStream;
import java.io.PrintStream;
import java.time.Clock;
import java.util.function.IntConsumer;
import java.util.Map;

public final class Main {
    static final String DEFAULT_DB_PATH = "app.db";

    /** Replaced in tests so that the test JVM is not shut down. */
    static IntConsumer exitHandler = System::exit;

    private Main() {}

    public static void main(String[] args) {
        exitHandler.accept(run(pathFrom(args), System.in, System.out, System.err));
    }

    static String pathFrom(String[] args) {
        return args.length > 0 ? args[0] : DEFAULT_DB_PATH;
    }

    /** Wires the layers together and runs the console app. Returns the process exit code. */
    static int run(String path, InputStream in, PrintStream out, PrintStream err) {
        try (Database db = new Database(path)) {
            SqliteUserRepository users = new SqliteUserRepository(db);
            SqliteItemRepository items = new SqliteItemRepository(db);
            SqliteRentalRepository rentals = new SqliteRentalRepository(db);

            Session session = new Session();
            OwnershipChecker ownership = new OwnershipChecker(session);

            UserService userService = new UserService(users);
            ItemService itemService = new ItemService(items, rentals, session, new ItemValidator(), ownership);
            RentalService rentalService = new RentalService(items, rentals, users,
                    Clock.systemDefaultZone(), session, ownership);

            AuthService authService = new AuthService(users, new PasswordHasher(), session);
            new ConsoleApp(in, out, userService, authService, itemService, rentalService, session).run();
            return 0;
        } catch (DatabaseConnectionException e) {
            AppLogger.get().error("app.startup_failed", Map.of("error", e.getClass().getSimpleName()));
            err.println("Error: Cannot open or initialise the database. Check its path and permissions.");
            return 1;
        } catch (RuntimeException e) {
            AppLogger.get().error("app.unexpected", Map.of("error", e.getClass().getSimpleName()));
            err.println("Error: The application could not continue.");
            return 1;
        }
    }
}
