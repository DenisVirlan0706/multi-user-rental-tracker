package transport;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import domain.Item;
import domain.ItemStatus;
import domain.Rental;
import domain.User;
import exception.BusinessRuleException;
import exception.RepositoryException;
import infrastructure.AppLogger;
import service.ItemService;
import service.RentalService;
import service.RentalView;
import service.UserService;

public class ConsoleApp {
    private static final int PAGE_SIZE = 5;
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final class InputClosed extends RuntimeException {}

    private final BufferedReader in;
    private final PrintStream out;
    private final UserService users;
    private final ItemService items;
    private final RentalService rentals;
    private User owner;

    public ConsoleApp(InputStream in, PrintStream out, UserService users, ItemService items, RentalService rentals) {
        this.in = new BufferedReader(new InputStreamReader(in));
        this.out = out;
        this.users = users;
        this.items = items;
        this.rentals = rentals;
    }

    /** Runs until the user exits (or input ends). The caller closes the database afterwards. */
    public void run() {
        try {
            owner = users.loadOwner().orElseGet(this::registerOwner);
            menuLoop();
        } catch (InputClosed e) {
            // input ended: leave cleanly
        } catch (RepositoryException | BusinessRuleException e) {
            reportFailure(e);
        } catch (RuntimeException e) {
            unexpectedFailure(e);
        }
    }

    private User registerOwner() {
        out.println("Welcome! No account found yet.");
        while (true) {
            try {
                return users.createOwner(ask("Choose a username"));
            } catch (BusinessRuleException e) {
                reportFailure(e);
            }
        }
    }

    private void menuLoop() {
        while (true) {
            out.println();
            out.println("=== Rental tracker ===");
            out.println("1) List an item");
            out.println("2) View my inventory");
            out.println("3) Record a rental");
            out.println("4) Confirm a return");
            out.println("5) Exit");
            String choice = ask(">");
            try {
                switch (choice) {
                    case "1" -> listItem();
                    case "2" -> pagedList("My inventory", () -> items.inventory(owner.id()),
                            i -> String.format("%-12s %s", i.name(), i.status().dbValue()), this::inventoryDetail);
                    case "3" -> pagedList("Available items", () -> items.availableItems(owner.id()),
                            i -> String.format("%-12s %d/day", i.name(), i.costPerDay()), this::rentDetail);
                    case "4" -> pagedList("Items out", () -> rentals.activeRentals(owner.id()),
                            v -> String.format("%-12s %s", v.itemName(), v.renterUsername()), this::returnDetail);
                    case "5" -> { out.println("Goodbye!"); return; }
                    default -> out.println("Please choose 1-5.");
                }
            } catch (InputClosed e) {
                throw e;
            } catch (RepositoryException | BusinessRuleException e) {
                reportFailure(e);
            } catch (RuntimeException e) {
                unexpectedFailure(e);
            }
        }
    }

    // ---------- features ----------

    private void listItem() {
        String name = ask("Name");
        String description = ask("Description");
        int cost = parseInt("Cost per day", ask("Cost per day"));
        Item item = items.listItem(owner.id(), name, description, cost);
        out.println("Listed '" + item.name() + "'.");
    }

    private void inventoryDetail(Item item) {
        printItem(item);
        boolean unlisted = item.status() == ItemStatus.UNLISTED;
        out.println("1) " + (unlisted ? "Relist" : "Delist"));
        out.println("2) Back to list");
        if (ask(">").equals("1")) {
            if (unlisted) items.relist(item.id()); else items.delist(item.id());
            out.println(unlisted ? "Relisted." : "Delisted.");
        }
    }

    private void rentDetail(Item item) {
        printItem(item);
        out.println("1) Rent out");
        out.println("2) Back to list");
        if (ask(">").equals("1")) {
            String renter = ask("Renter name");
            int days = parseInt("Duration in days", ask("Duration in days"));
            Rental rental = rentals.recordRental(item.id(), renter, days);
            out.println("Rented to " + renter.trim() + " until " + rental.end().format(FMT) + ".");
        }
    }

    private void returnDetail(RentalView v) {
        out.println("=== " + v.itemName() + " ===");
        out.printf("%-8s %s%n", "renter", v.renterUsername());
        out.printf("%-8s %s%n", "start", v.start().format(FMT));
        out.printf("%-8s %s%n", "end", v.end().format(FMT));
        out.printf("%-8s %s%n", "status", v.status().dbValue());
        out.println("1) Confirm return");
        out.println("2) Back to list");
        if (ask(">").equals("1")) {
            rentals.confirmReturn(v.rentalId());
            out.println("Return confirmed.");
        }
    }

    private void printItem(Item i) {
        out.println("=== " + i.name() + " ===");
        out.printf("%-14s %s%n", "description", i.description());
        out.printf("%-14s %d%n", "cost per day", i.costPerDay());
        out.printf("%-14s %s%n", "status", i.status().dbValue());
        out.printf("%-14s %s%n", "owner", owner.username());
        out.printf("%-14s %s%n", "listed", i.createdAt().format(FMT));
    }

    // ---------- shared list: numbered, 5 per page, next/previous only when they exist ----------

    private <T> void pagedList(String title, Supplier<List<T>> source, Function<T, String> label, Consumer<T> detail) {
        int page = 0;
        while (true) {
            List<T> all = source.get(); // reloaded each time: an action may have changed the list
            int pages = Math.max(1, (all.size() + PAGE_SIZE - 1) / PAGE_SIZE);
            page = Math.min(page, pages - 1);
            List<T> slice = all.subList(page * PAGE_SIZE, Math.min(all.size(), (page + 1) * PAGE_SIZE));

            out.println();
            out.println("=== " + title + " ===");
            if (all.isEmpty()) out.println("(nothing here)");
            int n = 1;
            for (T t : slice) out.println((n++) + ") " + label.apply(t));
            int next = page + 1 < pages ? n++ : -1;
            int prev = page > 0 ? n++ : -1;
            int back = n;
            if (next > 0) out.println(next + ") Next page");
            if (prev > 0) out.println(prev + ") Previous page");
            out.println(back + ") Back to menu");

            int choice;
            try {
                choice = Integer.parseInt(ask(">"));
            } catch (NumberFormatException e) {
                AppLogger.get().warn("validation.failed", Map.of("entity", "Menu", "field", "choice", "reason", "not_integer"));
                out.println("Please enter a number from the list.");
                continue;
            }
            if (choice >= 1 && choice <= slice.size()) detail.accept(slice.get(choice - 1));
            else if (next > 0 && choice == next) page++;
            else if (prev > 0 && choice == prev) page--;
            else if (choice == back) return;
            else out.println("Please enter a number from the list.");
        }
    }

    // ---------- input helpers ----------

    private String ask(String label) {
        out.print(label.equals(">") ? "> " : label + ": ");
        out.flush();
        try {
            String line = in.readLine();
            if (line == null) throw new InputClosed();
            return line.trim();
        } catch (IOException e) {
            AppLogger.get().warn("input.failed", Map.of("error", e.getClass().getSimpleName()));
            throw new InputClosed();
        }
    }

    private static int parseInt(String field, String raw) {
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            AppLogger.get().warn("validation.failed", Map.of("entity", "Input", "field", field, "reason", "not_integer"));
            throw new BusinessRuleException(field + " must be a whole number.");
        }
    }

    private void reportFailure(RuntimeException error) {
        AppLogger.get().warn("operation.rejected", Map.of("error", error.getClass().getSimpleName()));
        String message = error instanceof BusinessRuleException ? error.getMessage()
                : "Could not complete the operation. Please try again.";
        out.println("Error: " + message);
    }

    private void unexpectedFailure(RuntimeException error) {
        AppLogger.get().error("app.unexpected", Map.of("error", error.getClass().getSimpleName()));
        out.println("Error: Something went wrong. Please try again.");
    }
}
