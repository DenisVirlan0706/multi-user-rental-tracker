package transport;

import domain.Item;
import domain.ItemStatus;
import domain.Rental;
import infrastructure.PasswordHasher;
import org.junit.jupiter.api.Test;
import service.AuthService;
import service.InMemoryUserRepository;
import support.ServiceTestBase;
import domain.User;
import java.io.*;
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
    void existingOwnerIsNotCreatedAgain() throws SQLException {
        owner();

        run("5");

        assertEquals(1, count("users"));
    }

    @Test
    void unknownMenuChoiceAsksAgain() {
        owner();

        String output = run("9", "5");

        assertTrue(output.contains("Please choose 1-6."));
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
                userService, authService, itemService, rentalService, session).run());
    }
    @Test
    void databaseFailureIsReportedInsteadOfCrashing() {
        owner();
        db.close(); // every query now fails

        String output = run("2", "5");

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
    void rentOutAnotherUsersItem() throws SQLException {
        owner();
        long id = otherUsersItem("Ladder", ItemStatus.AVAILABLE);

        String output = run("3", "1", "1", "3", "1", "5");

        assertTrue(output.contains("Rented until 2026-01-04 12:00."));
        assertEquals("rented", itemStatus(id));
        assertEquals(1, count("rentals"));
        assertEquals(ownerId, ((Number) row("SELECT renter_id FROM rentals").get("renter_id")).longValue());
    }

    @Test
    void rentRejectsInvalidDurationAndReturnsToMenu() throws SQLException {
        owner();
        otherUsersItem("Ladder", ItemStatus.AVAILABLE);

        String output = run("3", "1", "1", "0", "5");

        assertTrue(output.contains("Error: Duration must be at least 1 day."));
        assertEquals(0, count("rentals"));
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void rentRejectsNonNumericDuration() throws SQLException {
        owner();
        otherUsersItem("Ladder", ItemStatus.AVAILABLE);

        String output = run("3", "1", "1", "abc", "5");

        assertTrue(output.contains("Error: Duration in days must be a whole number."));
        assertEquals(0, count("rentals"));
    }

    @Test
    void rentBackFromDetailChangesNothing() throws SQLException {
        owner();
        long id = otherUsersItem("Ladder", ItemStatus.AVAILABLE);

        run("3", "1", "2", "2", "5");

        assertEquals("available", itemStatus(id));
        assertEquals(0, count("rentals"));
    }

    @Test
    void browseListShowsOnlyOtherUsersAvailableItems() {
        owner();
        item("Ladder", ItemStatus.AVAILABLE);                 // mine: must not show up
        otherUsersItem("Drill", ItemStatus.AVAILABLE);
        otherUsersItem("Saw", ItemStatus.RENTED);             // not available: must not show up

        String output = run("3", "2", "5");

        assertTrue(output.contains("Drill"));
        assertTrue(output.contains("/day"));
        assertFalse(output.contains("Ladder"));
        assertFalse(output.contains("Saw"));
    }

    @Test
    void rentDetailShowsTheRealOwnerOfTheItem() {
        owner();
        otherUsersItem("Ladder", ItemStatus.AVAILABLE);

        String output = run("3", "1", "2", "2", "5");

        assertTrue(output.contains("meelis"));
        assertFalse(output.contains("denis"));
    }

    @Test
    void inventoryDetailShowsTheLoggedInUserAsOwner() {
        owner();
        item("Ladder", ItemStatus.AVAILABLE);

        String output = run("2", "1", "2", "2", "5");

        assertTrue(output.contains("denis"));
    }
    // ---------- confirm a return ----------

    @Test
    void confirmReturnClosesRentalAndMakesItemAvailable() throws SQLException {
        owner();
        long id = item("Ladder", ItemStatus.AVAILABLE);
        Rental rental = rentAs("Anna", id, 2);

        String output = run("4", "1", "1", "1", "5");

        assertTrue(output.contains("Return confirmed."));
        assertEquals("closed", row("SELECT status FROM rentals WHERE rental_id = ?", rental.id()).get("status"));
        assertEquals("available", itemStatus(id));
    }

    @Test
    void returnDetailShowsRenterAndDatesWithoutChangingAnything() throws SQLException {
        owner();
        long id = item("Ladder", ItemStatus.AVAILABLE);
        Rental rental = rentAs("Anna", id, 2);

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

    private final InMemoryUserRepository memoryUsers = new InMemoryUserRepository();

    private AuthService memoryAuth() {
        return new AuthService(memoryUsers, new PasswordHasher(), session);
    }

    @Test
    void registerCreatesAccountAndLogsIn() {
        AuthService auth = memoryAuth();

        String output = run(auth, "2", "alice", "secret123", "5");

        assertTrue(output.contains("Account created."));
        assertTrue(output.contains("=== Rental tracker ==="));
        assertTrue(memoryUsers.findByUsername("alice").isPresent());
        assertEquals("alice", session.getCurrentUser().username());
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void loginWithCorrectPasswordOpensTheMenu() {
        AuthService auth = memoryAuth();
        auth.register("alice", "secret123");

        String output = run(auth, "1", "alice", "secret123", "5");

        assertTrue(output.contains("=== Rental tracker ==="));
        assertEquals("alice", session.getCurrentUser().username());
    }

    @Test
    void loginWithWrongPasswordShowsErrorAndAsksAgain() {
        AuthService auth = memoryAuth();
        auth.register("alice", "secret123");

        String output = run(auth, "1", "alice", "wrong", "3");

        assertTrue(output.contains("Error: Invalid username or password."));
        assertFalse(session.isLoggedIn());
        assertFalse(output.contains("=== Rental tracker ==="));
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void loginWithUnknownUsernameShowsTheSameError() {
        String output = run(memoryAuth(), "1", "nobody", "secret123", "3");

        assertTrue(output.contains("Error: Invalid username or password."));
        assertFalse(session.isLoggedIn());
    }

    @Test
    void registerRejectsTakenUsername() {
        AuthService auth = memoryAuth();
        auth.register("alice", "secret123");

        String output = run(auth, "2", "alice", "otherpass1", "3");

        assertTrue(output.contains("Error: Username already taken."));
        assertFalse(session.isLoggedIn());
    }

    @Test
    void registerRejectsEmptyUsernameAndEmptyPassword() {
        String output = run(memoryAuth(), "2", "", "x", "2", "bob", "", "3");

        assertTrue(output.contains("Error: Username cannot be empty."));
        assertTrue(output.contains("Error: Password cannot be empty."));
        assertTrue(memoryUsers.findFirst().isEmpty());
    }

    @Test
    void logoutReturnsToSignInScreen() {
        AuthService auth = memoryAuth();
        auth.register("alice", "secret123");
        auth.login("alice", "secret123");

        String output = run(auth, "6", "3");

        assertTrue(output.contains("Logged out."));
        assertTrue(output.contains("=== Sign in ==="));
        assertFalse(session.isLoggedIn());
    }
    @Test
    void unknownChoiceOnSignInScreenAsksAgain() {
        String output = run(memoryAuth(), "9", "3");

        assertTrue(output.contains("Please choose 1-3."));
        assertTrue(output.contains("Goodbye!"));
    }

    @Test
    void exitFromSignInScreenLeavesWithoutLogin() {
        String output = run(memoryAuth(), "3");

        assertTrue(output.contains("Goodbye!"));
        assertFalse(session.isLoggedIn());
    }
    @Test
    void anotherUserCanLogInAfterLogout() {
        AuthService auth = memoryAuth();
        auth.register("alice", "secret123");
        auth.register("bob", "hunter2pass");
        auth.login("alice", "secret123");

        run(auth, "6", "1", "bob", "hunter2pass", "5");

        assertEquals("bob", session.getCurrentUser().username());
    }
    // ---------- helpers ----------

    private void owner() {
        User owner = users.insert("denis");
        ownerId = owner.id();
        session.login(owner);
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
        return run(authService, lines);
    }

    private String run(AuthService auth, String... lines) {
        String input = lines.length == 0 ? "" : String.join("\n", lines) + "\n";
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        new ConsoleApp(new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8)), out,
                userService, auth, itemService, rentalService, session).run();
        return bytes.toString(StandardCharsets.UTF_8);
    }
    @Test
    void endOfInputInsideAnActionLeavesCleanly() {
        owner();

        String output = assertDoesNotThrow(() -> run("1"));

        assertFalse(output.contains("Error:"));
    }

    private static int count(String text, String part) {
        return text.split(Pattern.quote(part), -1).length - 1;
    }
    private long otherUsersItem(String name, ItemStatus status) {
        long otherId = users.findByUsername("meelis").orElseGet(() -> users.insert("meelis")).id();
        Item item = items.insert(otherId, name, "Description", 10);
        if (status != ItemStatus.AVAILABLE) items.updateStatus(item.id(), status);
        return item.id();
    }
}

