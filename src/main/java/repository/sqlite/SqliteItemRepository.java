package repository.sqlite;

import domain.Item;
import domain.ItemStatus;
import exception.NotFoundException;
import infrastructure.Database;
import repository.ItemRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;

public class SqliteItemRepository implements ItemRepository {
    private static final String SELECT =
            "SELECT item_id, owner_id, item_name, description, cost_per_day, status, created_at FROM listed_items";

    private final Jdbc jdbc;

    public SqliteItemRepository(Database db) {
        this.jdbc = new Jdbc(db.connection());
    }

    /** New items start as 'available' through the column default. */
    @Override
    public Item insert(long ownerId, String name, String description, int costPerDay) {
        long id = jdbc.insert("Insert item '" + name + "'",
                "INSERT INTO listed_items (owner_id, item_name, description, cost_per_day) VALUES (?, ?, ?, ?)",
                ps -> {
                    ps.setLong(1, ownerId);
                    ps.setString(2, name);
                    ps.setString(3, description);
                    ps.setInt(4, costPerDay);
                });
        return findById(id);
    }

    @Override
    public Item findById(long id) {
        return jdbc.first("Find item " + id, SELECT + " WHERE item_id = ?", ps -> ps.setLong(1, id), this::map)
                .orElseThrow(() -> new NotFoundException("Item " + id + " not found"));
    }

    @Override
    public List<Item> findByOwner(long ownerId) {
        return jdbc.list("Find items of owner " + ownerId, SELECT + " WHERE owner_id = ? ORDER BY item_id",
                ps -> ps.setLong(1, ownerId), this::map);
    }

    @Override
    public List<Item> findByOwnerAndStatus(long ownerId, ItemStatus status) {
        return jdbc.list("Find " + status.dbValue() + " items of owner " + ownerId,
                SELECT + " WHERE owner_id = ? AND status = ? ORDER BY item_id",
                ps -> {
                    ps.setLong(1, ownerId);
                    ps.setString(2, status.dbValue());
                }, this::map);
    }
    @Override
    public List<Item> findByStatusNotOwnedBy(ItemStatus status, long ownerId) {
        return jdbc.list("Find " + status.dbValue() + " items not owned by " + ownerId,
                SELECT + " WHERE status = ? AND owner_id <> ? ORDER BY item_id",
                ps -> {
                    ps.setString(1, status.dbValue());
                    ps.setLong(2, ownerId);
                }, this::map);
    }
    @Override
    public void updateStatus(long itemId, ItemStatus status) {
        writeStatus(itemId, status.dbValue());
    }

    /** Raw write behind updateStatus; package-private so tests can prove the CHECK rejects unknown values. */
    void writeStatus(long itemId, String status) {
        int changed = jdbc.update("Set status of item " + itemId + " to '" + status + "'",
                "UPDATE listed_items SET status = ? WHERE item_id = ?",
                ps -> {
                    ps.setString(1, status);
                    ps.setLong(2, itemId);
                });
        if (changed == 0) throw new NotFoundException("Item " + itemId + " not found");
    }

    private Item map(ResultSet rs) throws SQLException {
        return new Item(
                Rows.longValue(rs, "item_id"),
                Rows.longValue(rs, "owner_id"),
                Rows.text(rs, "item_name"),
                Rows.text(rs, "description"),
                Rows.intValue(rs, "cost_per_day"),
                Rows.status(rs, "status", ItemStatus::fromDb),
                Rows.time(rs, "created_at"));
    }
}
