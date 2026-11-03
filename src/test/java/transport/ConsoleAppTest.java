package transport;

import domain.Item;
import domain.ItemStatus;
import domain.RentalStatus;
import domain.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import service.ItemService;
import service.RentalService;
import service.UserService;
import support.InMemory;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.*;
import static support.InMemory.NOW;

class ConsoleAppTest {

    private static final Clock CLOCK = Clock.fixed(NOW.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);

    private InMemory.Items items;
    private InMemory.Users users;
    private InMemory.Rentals rentals;
    private UserService userService;
    private ItemService itemService;
    private RentalService rentalService;

    @BeforeEach
    void setUp() {
        items = new InMemory.Items();
        users = new InMemory.Users();
        rentals = new InMemory.Rentals(items);
        users.stored.add(new User(1L, "denis", NOW)); // existing owner, id 1
        userService = new UserService(users);
        itemService = new ItemService(items, rentals);
        rentalService = new RentalService(items, rentals, users, CLOCK);
    }

    // ---------- start-up and menu ----------

    @Test
    void exitShowsMenuAndSaysGoodbye() {
        String output = run("5");

        assertTrue(output.contains("=== Rental tracker ==="));
        assertTrue(output.contains("Goodbye!"));
        assertFalse(output.contains("Welcome!"));
    }

    @Test
    void registersOwnerWhenNoAccountExistsAndRetriesOnEmptyUsername() {
        users.stored.clear();

        String output = run("", "denis", "5");

        assertTrue(output.contains("Welcome! No account found yet."));
        assertTrue(output.contains("Error: Username cannot be empty."));
        assertEquals(java.util.List.of("denis"), users.inserted);
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void existingOwnerIsNotCreatedAgain() {
        run("5");

        assertTrue(users.inserted.isEmpty());
    }

    @Test
    void unknownMenuChoiceAsksAgain() {
        String output = run("9", "5");

        assertTrue(output.contains("Please choose 1-5."));
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void endOfInputLeavesCleanlyWithoutException() {
        assertDoesNotThrow(() -> run());
    }

    // ---------- list an item ----------

    @Test
    void listItemAddsItemForOwner() {
        String output = run("1", "Ladder", "Aluminium", "10", "5");

        assertTrue(output.contains("Listed 'Ladder'."));
        assertEquals(1, items.stored.size());
        Item item = items.stored.get(1L);
        assertEquals("Ladder", item.name());
        assertEquals(10, item.costPerDay());
        assertEquals(1L, item.ownerId());
    }

    @Test
    void listItemRejectsNonNumericCost() {
        String output = run("1", "Ladder", "Aluminium", "abc", "5");

        assertTrue(output.contains("Error: Cost per day must be a whole number."));
        assertTrue(items.stored.isEmpty());
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void listItemShowsServiceErrorAndReturnsToMenu() {
        String output = run("1", "", "Aluminium", "10", "5");

        assertTrue(output.contains("Error: Item name cannot be empty."));
        assertTrue(items.stored.isEmpty());
        assertTrue(output.contains("Goodbye!"));
    }

    // ---------- inventory ----------

    @Test
    void emptyInventoryShowsPlaceholder() {
        String output = run("2", "1", "5");

        assertTrue(output.contains("(nothing here)"));
        assertTrue(output.contains("1) Back to menu"));
    }

    @Test
    void inventoryListsItemsWithStatus() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE));
        items.put(item(2L, "Drill", ItemStatus.RENTED));

        String output = run("2", "3", "5");

        assertTrue(output.contains("Ladder"));
        assertTrue(output.contains("available"));
        assertTrue(output.contains("Drill"));
        assertTrue(output.contains("rented"));
    }

    @Test
    void inventoryNonNumericChoiceAsksAgain() {
        String output = run("2", "abc", "1", "5");

        assertTrue(output.contains("Please enter a number from the list."));
    }

    @Test
    void delistFromInventoryDetail() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE));

        String output = run("2", "1", "1", "2", "5");

        assertTrue(output.contains("Delisted."));
        assertEquals(ItemStatus.UNLISTED, items.stored.get(1L).status());
    }

    @Test
    void relistFromInventoryDetail() {
        items.put(item(1L, "Ladder", ItemStatus.UNLISTED));

        String output = run("2", "1", "1", "2", "5");

        assertTrue(output.contains("Relisted."));
        assertEquals(ItemStatus.AVAILABLE, items.stored.get(1L).status());
    }

    @Test
    void backFromItemDetailChangesNothing() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE));

        run("2", "1", "2", "2", "5");

        assertEquals(ItemStatus.AVAILABLE, items.stored.get(1L).status());
        assertTrue(items.statusUpdates.isEmpty());
    }

    // ---------- pagination ----------

    @Test
    void secondPageShowsRemainingItemsAndPreviousPageOption() {
        putSevenItems();

        String output = run("2", "6", "4", "5");

        assertTrue(output.contains("6) Next page"));
        assertTrue(output.contains("Item7"));
        assertTrue(output.contains("3) Previous page"));
    }

    @Test
    void previousPageGoesBackToFirstPage() {
        putSevenItems();

        String output = run("2", "6", "3", "7", "5");

        assertEquals(3, count(output, "=== My inventory ==="));
    }

    @Test
    void negativeNumberOnFirstPageIsRejectedInsteadOfCrashing() {
        putSevenItems();

        String output = run("2", "-1", "7", "5");

        assertTrue(output.contains("Please enter a number from the list."));
        assertTrue(output.contains("Goodbye!"));
    }

    // ---------- record a rental ----------

    @Test
    void rentOutAvailableItem() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE));

        String output = run("3", "1", "1", "Anna", "3", "1", "5");

        assertTrue(output.contains("Rented to Anna until 2026-01-04 12:00."));
        assertEquals(ItemStatus.RENTED, items.stored.get(1L).status());
        assertEquals(1, rentals.inserted.size());
    }

    @Test
    void rentRejectsInvalidDurationAndReturnsToMenu() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE));

        String output = run("3", "1", "1", "Anna", "0", "5");

        assertTrue(output.contains("Error: Duration must be at least 1 day."));
        assertTrue(rentals.inserted.isEmpty());
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void rentRejectsNonNumericDuration() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE));

        String output = run("3", "1", "1", "Anna", "abc", "5");

        assertTrue(output.contains("Error: Duration in days must be a whole number."));
        assertTrue(rentals.inserted.isEmpty());
    }

    @Test
    void rentListOnlyContainsAvailableItems() {
        items.put(item(1L, "Ladder", ItemStatus.AVAILABLE));
        items.put(item(2L, "Drill", ItemStatus.RENTED));

        String output = run("3", "2", "5");

        assertTrue(output.contains("Ladder"));
        assertTrue(output.contains("/day"));
        assertFalse(output.contains("Drill"));
    }

    // ---------- confirm a return ----------

    @Test
    void confirmReturnClosesRentalAndMakesItemAvailable() {
        users.stored.add(new User(2L, "Anna", NOW));
        items.put(item(1L, "Ladder", ItemStatus.RENTED));
        rentals.add(10L, 1L, 2L, NOW.plusDays(2), RentalStatus.ACTIVE);

        String output = run("4", "1", "1", "1", "5");

        assertTrue(output.contains("Return confirmed."));
        assertEquals(RentalStatus.CLOSED, rentals.stored.get(10L).status());
        assertEquals(ItemStatus.AVAILABLE, items.stored.get(1L).status());
    }

    @Test
    void returnDetailShowsRenterAndDates() {
        users.stored.add(new User(2L, "Anna", NOW));
        items.put(item(1L, "Ladder", ItemStatus.RENTED));
        rentals.add(10L, 1L, 2L, NOW.plusDays(2), RentalStatus.ACTIVE);

        String output = run("4", "1", "2", "2", "5");

        assertTrue(output.contains("Anna"));
        assertTrue(output.contains("2026-01-01 12:00"));
        assertTrue(output.contains("2026-01-03 12:00"));
        assertEquals(RentalStatus.ACTIVE, rentals.stored.get(10L).status());
    }

    @Test
    void noActiveRentalsShowsPlaceholder() {
        String output = run("4", "1", "5");

        assertTrue(output.contains("(nothing here)"));
    }

    // ---------- helpers ----------

    private String run(String... lines) {
        String input = lines.length == 0 ? "" : String.join("\n", lines) + "\n";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        new ConsoleApp(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)), out,
                userService, itemService, rentalService).run();
        return bytes.toString(StandardCharsets.UTF_8);
    }

    private static Item item(long id, String name, ItemStatus status) {
        return new Item(id, 1L, name, "Description", 10, status, NOW);
    }

    private void putSevenItems() {
        for (long i = 1; i <= 7; i++) {
            items.put(item(i, "Item" + i, ItemStatus.AVAILABLE));
        }
    }

    private static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }
}

