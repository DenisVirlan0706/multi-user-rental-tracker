package repository.sqlite;

import domain.Item;
import domain.ItemStatus;
import exception.CheckViolationException;
import exception.ForeignKeyViolationException;
import exception.MappingException;
import exception.NotFoundException;
import exception.NotNullViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SqliteItemRepositoryTest extends RepositoryTestBase {

    private SqliteItemRepository items;
    private long owner;

    @BeforeEach
    void createRepositoryAndOwner() {
        items = new SqliteItemRepository(db);
        owner = new SqliteUserRepository(db).insert("liisa").id();
    }

    // ---------- insert ----------

    @Test
    void insertStoresAllFieldsAsAvailable() throws SQLException {
        Item item = items.insert(owner, "Ladder", "6-step aluminium ladder", 5);

        Map<String, Object> row = row("SELECT * FROM listed_items WHERE item_id = ?", item.id());
        assertEquals(owner, ((Number) row.get("owner_id")).longValue());
        assertEquals("Ladder", row.get("item_name"));
        assertEquals("6-step aluminium ladder", row.get("description"));
        assertEquals(5, row.get("cost_per_day"));
        assertEquals("available", row.get("status"));
        assertNotNull(row.get("created_at"));
    }

    // ---------- find ----------

    @Test
    void findByIdReturnsTheStoredRow() throws SQLException {
        long id = items.insert(owner, "Drill", "Cordless drill", 8).id();

        Item found = items.findById(id);

        Map<String, Object> row = row("SELECT * FROM listed_items WHERE item_id = ?", id);
        assertEquals(row.get("item_name"), found.name());
        assertEquals(row.get("cost_per_day"), found.costPerDay());
        assertEquals(row.get("status"), found.status().dbValue());
        assertEquals(row.get("created_at"), Rows.format(found.createdAt()));
    }

    @Test
    void findByIdOfMissingItemThrowsNotFound() {
        assertThrows(NotFoundException.class, () -> items.findById(999));
        assertThrows(NotFoundException.class, () -> items.findById(-1));
    }

    @Test
    void findByOwnerReturnsOnlyThatOwnersItemsInListingOrder() {
        long other = new SqliteUserRepository(db).insert("meelis").id();
        long ladder = items.insert(owner, "Ladder", "Ladder", 5).id();
        items.insert(other, "Kayak", "Kayak", 20);
        long tent = items.insert(owner, "Tent", "Tent", 12).id();

        List<Long> ids = items.findByOwner(owner).stream().map(Item::id).toList();

        assertEquals(List.of(ladder, tent), ids);
    }

    @Test
    void findByOwnerOfUnknownOwnerIsEmpty() {
        items.insert(owner, "Ladder", "Ladder", 5);

        assertEquals(List.of(), items.findByOwner(999));
    }

    @Test
    void findByOwnerAndStatusFiltersByStatus() {
        long ladder = items.insert(owner, "Ladder", "Ladder", 5).id();
        long drill = items.insert(owner, "Drill", "Drill", 8).id();
        items.updateStatus(drill, ItemStatus.RENTED);

        assertEquals(List.of(ladder), ids(items.findByOwnerAndStatus(owner, ItemStatus.AVAILABLE)));
        assertEquals(List.of(drill), ids(items.findByOwnerAndStatus(owner, ItemStatus.RENTED)));
        assertEquals(List.of(), ids(items.findByOwnerAndStatus(owner, ItemStatus.UNLISTED)));
    }
    @Test
    void findByStatusNotOwnedByExcludesTheGivenOwner() {
        long other = new SqliteUserRepository(db).insert("meelis").id();
        items.insert(owner, "Ladder", "Ladder", 5);
        long kayak = items.insert(other, "Kayak", "Kayak", 20).id();

        assertEquals(List.of(kayak), ids(items.findByStatusNotOwnedBy(ItemStatus.AVAILABLE, owner)));
    }

    @Test
    void findByStatusNotOwnedByFiltersByStatus() {
        long other = new SqliteUserRepository(db).insert("meelis").id();
        long kayak = items.insert(other, "Kayak", "Kayak", 20).id();
        long tent = items.insert(other, "Tent", "Tent", 12).id();
        items.updateStatus(tent, ItemStatus.RENTED);

        assertEquals(List.of(kayak), ids(items.findByStatusNotOwnedBy(ItemStatus.AVAILABLE, owner)));
        assertEquals(List.of(tent), ids(items.findByStatusNotOwnedBy(ItemStatus.RENTED, owner)));
        assertEquals(List.of(), ids(items.findByStatusNotOwnedBy(ItemStatus.UNLISTED, owner)));
    }

    @Test
    void findByStatusNotOwnedByReturnsSeveralOwnersInListingOrder() {
        SqliteUserRepository users = new SqliteUserRepository(db);
        long other = users.insert("meelis").id();
        long third = users.insert("kati").id();
        long kayak = items.insert(other, "Kayak", "Kayak", 20).id();
        items.insert(owner, "Ladder", "Ladder", 5);
        long tent = items.insert(third, "Tent", "Tent", 12).id();

        assertEquals(List.of(kayak, tent), ids(items.findByStatusNotOwnedBy(ItemStatus.AVAILABLE, owner)));
    }

    @Test
    void findByStatusNotOwnedByIsEmptyWhenOnlyThatOwnerHasItems() {
        items.insert(owner, "Ladder", "Ladder", 5);

        assertEquals(List.of(), ids(items.findByStatusNotOwnedBy(ItemStatus.AVAILABLE, owner)));
    }
    // ---------- update ----------

    @Test
    void updateStatusWritesTheNewStatus() throws SQLException {
        long id = items.insert(owner, "Ladder", "Ladder", 5).id();

        items.updateStatus(id, ItemStatus.UNLISTED);

        assertEquals("unlisted", row("SELECT status FROM listed_items WHERE item_id = ?", id).get("status"));
    }

    @Test
    void updateStatusOfMissingItemThrowsNotFound() {
        assertThrows(NotFoundException.class, () -> items.updateStatus(999, ItemStatus.RENTED));
    }

    // ---------- constraints ----------

    @Test
    void itemMissingANameThrowsNotNullViolation() throws SQLException {
        assertThrows(NotNullViolationException.class, () -> items.insert(owner, null, "No name", 5));
        assertEquals(0, count("listed_items"));
    }

    @Test
    void itemMissingADescriptionThrowsNotNullViolation() throws SQLException {
        assertThrows(NotNullViolationException.class, () -> items.insert(owner, "Ladder", null, 5));
        assertEquals(0, count("listed_items"));
    }

    @Test
    void outOfRangeStatusThrowsCheckViolation() throws SQLException {
        long id = items.insert(owner, "Ladder", "Ladder", 5).id();

        assertThrows(CheckViolationException.class, () -> items.writeStatus(id, "lost"));
        assertEquals("available", row("SELECT status FROM listed_items WHERE item_id = ?", id).get("status"));
    }

    @Test
    void negativeCostThrowsCheckViolation() throws SQLException {
        assertThrows(CheckViolationException.class, () -> items.insert(owner, "Ladder", "Ladder", -1));
        assertEquals(0, count("listed_items"));
    }

    @Test
    void itemOfNonExistentOwnerThrowsForeignKeyViolation() throws SQLException {
        assertThrows(ForeignKeyViolationException.class, () -> items.insert(999, "Ladder", "Ladder", 5));
        assertEquals(0, count("listed_items"));
    }

    // ---------- mapping ----------

    @Test
    void rowWithTextCostThrowsMappingException() throws SQLException {
        long id = items.insert(owner, "Ladder", "Ladder", 5).id();
        exec("UPDATE listed_items SET cost_per_day = 'five' WHERE item_id = " + id);

        assertThrows(MappingException.class, () -> items.findById(id));
    }

    private static List<Long> ids(List<Item> list) {
        return list.stream().map(Item::id).toList();
    }


}
