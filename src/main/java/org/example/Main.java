package org.example;

import exception.DatabaseConnectionException;
import infrastructure.Database;
import repository.sqlite.SqliteItemRepository;
import repository.sqlite.SqliteRentalRepository;
import repository.sqlite.SqliteUserRepository;
import service.*;
import transport.ConsoleApp;

import java.io.InputStream;
import java.io.PrintStream;
import java.time.Clock;
import java.util.function.IntConsumer;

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

            UserService userService = new UserService(users);
            ItemService itemService = new ItemService(items, rentals, session,
                    new ItemValidator(), new OwnershipChecker(session));
            RentalService rentalService = new RentalService(items, rentals, users, Clock.systemDefaultZone());

            new ConsoleApp(in, out, userService, itemService, rentalService, session).run();
            return 0;
        } catch (DatabaseConnectionException e) {
            err.println("Error: " + e.getMessage());
            return 1;
        }
    }
}