package repository.sqlite;

import domain.Item;
import domain.ItemStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;

/** sample-data.sql loads into a fresh schema, and every row maps through the repositories. */
class SampleDataTest extends RepositoryTestBase {

    private SqliteItemRepository items;
    private SqliteRentalRepository rentals;
    private long owner;

    @BeforeEach
    void loadSampleData() throws IOException, SQLException {
        String script = Files.readAllLines(Path.of("sample-data.sql")).stream()
                .filter(line -> !line.trim().startsWith("--"))
                .collect(Collectors.joining("\n"));
        for (String statement : script.trim().split(";\\s*")) exec(statement);

        items = new SqliteItemRepository(db);
        rentals = new SqliteRentalRepository(db);
        owner = new SqliteUserRepository(db).findFirst().orElseThrow().id();
    }

    @Test
    void ownerHasAtLeastSixListedItems() {
        assertTrue(items.findByOwner(owner).size() >= 6);
    }

    @Test
    void onlyItemsOutOnRentalHaveAnActiveRental() {
        for (Item item : items.findByOwner(owner)) {
            boolean active = rentals.findActiveByItem(item.id()).isPresent();
            if (item.status() == ItemStatus.RENTED) assertTrue(active, item.name() + " is rented");
            if (item.status() == ItemStatus.AVAILABLE) assertFalse(active, item.name() + " is available");
        }
    }

    @Test
    void activeRentalsLoadSoonestDueFirst() {
        List<String> due = rentals.findActiveByOwner(owner).stream().map(r -> Rows.format(r.end())).toList();

        assertFalse(due.isEmpty());
        assertEquals(due.stream().sorted().toList(), due);
    }
}
