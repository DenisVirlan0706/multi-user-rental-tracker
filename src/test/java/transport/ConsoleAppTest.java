package transport;

import domain.Item;
import domain.ItemStatus;
import domain.Rental;
import org.junit.jupiter.api.Test;
import support.ServiceTestBase;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

class ConsoleAppTest extends ServiceTestBase {

    private long ownerId;

    // ---------- start-up and menu ----------

    @Test
    void exitShowsMenuAndSaysGoodbye() {
        owner();

        String output = run("5");

        assertTrue(output.contains("=== Rental tracker ==="));
        assertTrue(output.contains("Goodbye!"));
        assertFalse(output.contains("Welcome!"));
    }

    @Test
    void registersOwnerWhenNoAccountExistsAndRetriesOnEmptyUsername() throws SQLException {
        String output = run("", "denis", "5");

        assertTrue(output.contains("Welcome! No account found yet."));
        assertTrue(output.contains("Error: Username cannot be empty."));
        assertEquals(1, count("users"));
        assertEquals("denis", users.findFirst().orElseThrow().username());
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void existingOwnerIsNotCreatedAgain() throws SQLException {
        owner();

        run("5");

        assertEquals(1, count("users"));
    }

    @Test
    void unknownMenuChoiceAsksAgain() {
        owner();

        String output = run("9", "5");

        assertTrue(output.contains("Please choose 1-5."));
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void endOfInputLeavesCleanlyWithoutException() {
        owner();

        assertDoesNotThrow(() -> run());
    }

    @Test
    void unreadableInputLeavesCleanlyWithoutException() {
        owner();
        InputStream broken = new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("keyboard unplugged");
            }
        };

        assertDoesNotThrow(() -> new ConsoleApp(broken, new PrintStream(new ByteArrayOutputStream()),
                userService, itemService, rentalService).run());
    }

    @Test
    void databaseFailureIsReportedInsteadOfCrashing() {
        db.close(); // every query now fails

        String output = run("5");

        assertTrue(output.contains("Error:"));
    }

    // ---------- list an item ----------

    @Test
    void listItemStoresAvailableItemForOwner() throws SQLException {
        owner();

        String output = run("1", "Ladder", "Aluminium", "10", "5");

        assertTrue(output.contains("Listed 'Ladder'."));
        assertEquals(1, count("listed_items"));
        assertEquals("Ladder", row("SELECT item_name FROM listed_items").get("item_name"));
        assertEquals(10, ((Number) row("SELECT cost_per_day FROM listed_items").get("cost_per_day")).intValue());
        assertEquals("available", row("SELECT status FROM listed_items").get("status"));
    }

    @Test
    void listItemRejectsNonNumericCost() throws SQLException {
        owner();

        String output = run("1", "Ladder", "Aluminium", "abc", "5");

        assertTrue(output.contains("Error: Cost per day must be a whole number."));
        assertEquals(0, count("listed_items"));
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void listItemShowsServiceErrorAndReturnsToMenu() throws SQLException {
        owner();

        String output = run("1", "", "Aluminium", "10", "5");

        assertTrue(output.contains("Error: Item name cannot be empty."));
        assertEquals(0, count("listed_items"));
        assertTrue(output.contains("Goodbye!"));
    }

    // ---------- inventory ----------

    @Test
    void emptyInventoryShowsPlaceholder() {
        owner();

        String output = run("2", "1", "5");

        assertTrue(output.contains("(nothing here)"));
        assertTrue(output.contains("1) Back to menu"));
    }

    @Test
    void inventoryListsItemsWithStatus() {
        owner();
        item("Ladder", ItemStatus.AVAILABLE);
        item("Drill", ItemStatus.RENTED);

        String output = run("2", "3", "5");

        assertTrue(output.contains("Ladder"));
        assertTrue(output.contains("available"));
        assertTrue(output.contains("Drill"));
        assertTrue(output.contains("rented"));
    }

    @Test
    void inventoryNonNumericChoiceAsksAgain() {
        owner();

        String output = run("2", "abc", "1", "5");

        assertTrue(output.contains("Please enter a number from the list."));
    }

    @Test
    void inventoryNumberOutsideTheListAsksAgain() {
        owner();
        item("Ladder", ItemStatus.AVAILABLE);

        String output = run("2", "9", "2", "5");

        assertTrue(output.contains("Please enter a number from the list."));
    }

    @Test
    void delistFromInventoryDetail() throws SQLException {
        owner();
        long id = item("Ladder", ItemStatus.AVAILABLE);

        String output = run("2", "1", "1", "2", "5");

        assertTrue(output.contains("Delisted."));
        assertEquals("unlisted", itemStatus(id));
    }

    @Test
    void relistFromInventoryDetail() throws SQLException {
        owner();
        long id = item("Ladder", ItemStatus.UNLISTED);

        String output = run("2", "1", "1", "2", "5");

        assertTrue(output.contains("Relisted."));
        assertEquals("available", itemStatus(id));
    }

    @Test
    void backFromItemDetailChangesNothing() throws SQLException {
        owner();
        long id = item("Ladder", ItemStatus.AVAILABLE);

        run("2", "1", "2", "2", "5");

        assertEquals("available", itemStatus(id));
    }

    // ---------- pagination ----------

    @Test
    void secondPageShowsRemainingItemsAndPreviousPageOption() {
        owner();
        sevenItems();

        String output = run("2", "6", "4", "5");

        assertTrue(output.contains("6) Next page"));
        assertTrue(output.contains("Item7"));
        assertTrue(output.contains("3) Previous page"));
    }

    @Test
    void previousPageGoesBackToFirstPage() {
        owner();
        sevenItems();

        String output = run("2", "6", "3", "7", "5");

        assertEquals(3, count(output, "=== My inventory ==="));
    }

    @Test
    void negativeNumberOnFirstPageIsRejectedInsteadOfCrashing() {
        owner();
        sevenItems();

        String output = run("2", "-1", "7", "5");

        assertTrue(output.contains("Please enter a number from the list."));
        assertTrue(output.contains("Goodbye!"));
    }

    // ---------- record a rental ----------

    @Test
    void rentOutAvailableItem() throws SQLException {
        owner();
        long id = item("Ladder", ItemStatus.AVAILABLE);

        String output = run("3", "1", "1", "Anna", "3", "1", "5");

        assertTrue(output.contains("Rented to Anna until 2026-01-04 12:00."));
        assertEquals("rented", itemStatus(id));
        assertEquals(1, count("rentals"));
        assertNotNull(row("SELECT id FROM users WHERE username = ?", "Anna"));
    }

    @Test
    void rentRejectsInvalidDurationAndReturnsToMenu() throws SQLException {
        owner();
        item("Ladder", ItemStatus.AVAILABLE);

        String output = run("3", "1", "1", "Anna", "0", "5");

        assertTrue(output.contains("Error: Duration must be at least 1 day."));
        assertEquals(0, count("rentals"));
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void rentRejectsNonNumericDuration() throws SQLException {
        owner();
        item("Ladder", ItemStatus.AVAILABLE);

        String output = run("3", "1", "1", "Anna", "abc", "5");

        assertTrue(output.contains("Error: Duration in days must be a whole number."));
        assertEquals(0, count("rentals"));
    }

    @Test
    void rentBackFromDetailChangesNothing() throws SQLException {
        owner();
        long id = item("Ladder", ItemStatus.AVAILABLE);

        run("3", "1", "2", "2", "5");

        assertEquals("available", itemStatus(id));
        assertEquals(0, count("rentals"));
    }

    @Test
    void rentListOnlyContainsAvailableItems() {
        owner();
        item("Ladder", ItemStatus.AVAILABLE);
        item("Drill", ItemStatus.RENTED);

        String output = run("3", "2", "5");

        assertTrue(output.contains("Ladder"));
        assertTrue(output.contains("/day"));
        assertFalse(output.contains("Drill"));
    }

    // ---------- confirm a return ----------

    @Test
    void confirmReturnClosesRentalAndMakesItemAvailable() throws SQLException {
        owner();
        long id = item("Ladder", ItemStatus.AVAILABLE);
        Rental rental = rentalService.recordRental(id, "Anna", 2);

        String output = run("4", "1", "1", "1", "5");

        assertTrue(output.contains("Return confirmed."));
        assertEquals("closed", row("SELECT status FROM rentals WHERE rental_id = ?", rental.id()).get("status"));
        assertEquals("available", itemStatus(id));
    }

    @Test
    void returnDetailShowsRenterAndDatesWithoutChangingAnything() throws SQLException {
        owner();
        long id = item("Ladder", ItemStatus.AVAILABLE);
        Rental rental = rentalService.recordRental(id, "Anna", 2);

        String output = run("4", "1", "2", "2", "5");

        assertTrue(output.contains("Anna"));
        assertTrue(output.contains("2026-01-01 12:00"));
        assertTrue(output.contains("2026-01-03 12:00"));
        assertEquals("active", row("SELECT status FROM rentals WHERE rental_id = ?", rental.id()).get("status"));
    }

    @Test
    void noActiveRentalsShowsPlaceholder() {
        owner();

        String output = run("4", "1", "5");

        assertTrue(output.contains("(nothing here)"));
    }

    // ---------- helpers ----------

    private void owner() {
        ownerId = users.insert("denis").id();
    }

    private long item(String name, ItemStatus status) {
        Item item = items.insert(ownerId, name, "Description", 10);
        if (status != ItemStatus.AVAILABLE) items.updateStatus(item.id(), status);
        return item.id();
    }

    private void sevenItems() {
        for (int i = 1; i <= 7; i++) item("Item" + i, ItemStatus.AVAILABLE);
    }

    private String run(String... lines) {
        String input = lines.length == 0 ? "" : String.join("\n", lines) + "\n";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        new ConsoleApp(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)), out,
                userService, itemService, rentalService).run();
        return bytes.toString(StandardCharsets.UTF_8);
    }

    private static int count(String text, String part) {
        return text.split(Pattern.quote(part), -1).length - 1;
    }
}

