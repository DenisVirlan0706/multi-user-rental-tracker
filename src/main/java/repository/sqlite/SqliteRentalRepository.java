package repository.sqlite;

import domain.Rental;
import domain.RentalStatus;
import exception.NotFoundException;
import infrastructure.Database;
import repository.RentalRepository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public class SqliteRentalRepository implements RentalRepository {
    private static final String COLUMNS =
            "r.rental_id, r.item_id, r.renter_id, r.start_time, r.end_time, r.returned_at, r.status";
    private static final String SELECT = "SELECT " + COLUMNS + " FROM rentals r";
    private static final String ACTIVE = "'" + RentalStatus.ACTIVE.dbValue() + "'";

    private final Jdbc jdbc;

    public SqliteRentalRepository(Database db) {
        this.jdbc = new Jdbc(db.connection());
    }

    /** New rentals start as 'active' with no return time through the column defaults. */
    @Override
    public Rental insert(long itemId, long renterId, LocalDateTime start, LocalDateTime end) {
        long id = jdbc.insert("Insert rental of item " + itemId,
                "INSERT INTO rentals (item_id, renter_id, start_time, end_time) VALUES (?, ?, ?, ?)",
                ps -> {
                    ps.setLong(1, itemId);
                    ps.setLong(2, renterId);
                    ps.setString(3, Rows.format(start));
                    ps.setString(4, Rows.format(end));
                });
        return findById(id);
    }

    @Override
    public Rental findById(long id) {
        return jdbc.first("Find rental " + id, SELECT + " WHERE r.rental_id = ?", ps -> ps.setLong(1, id), this::map)
                .orElseThrow(() -> new NotFoundException("Rental " + id + " not found"));
    }

    /** Active rentals of items the owner listed, soonest due first. */
    @Override
    public List<Rental> findActiveByOwner(long ownerId) {
        return jdbc.list("Find active rentals of owner " + ownerId,
                SELECT + " JOIN listed_items i ON i.item_id = r.item_id"
                        + " WHERE i.owner_id = ? AND r.status = " + ACTIVE + " ORDER BY r.end_time, r.rental_id",
                ps -> ps.setLong(1, ownerId), this::map);
    }

    @Override
    public Optional<Rental> findActiveByItem(long itemId) {
        return jdbc.first("Find active rental of item " + itemId,
                SELECT + " WHERE r.item_id = ? AND r.status = " + ACTIVE,
                ps -> ps.setLong(1, itemId), this::map);
    }

    /** Marks an active rental closed and stamps the return time; the row itself is kept as history. */
    @Override
    public void close(long rentalId, LocalDateTime returnedAt) {
        int changed = jdbc.update("Close rental " + rentalId,
                "UPDATE rentals SET status = ?, returned_at = ? WHERE rental_id = ? AND status = " + ACTIVE,
                ps -> {
                    ps.setString(1, RentalStatus.CLOSED.dbValue());
                    ps.setString(2, Rows.format(returnedAt));
                    ps.setLong(3, rentalId);
                });
        if (changed == 0) throw new NotFoundException("Active rental " + rentalId + " not found");
    }

    private Rental map(ResultSet rs) throws SQLException {
        return new Rental(
                Rows.longValue(rs, "rental_id"),
                Rows.longValue(rs, "item_id"),
                Rows.longValue(rs, "renter_id"),
                Rows.time(rs, "start_time"),
                Rows.time(rs, "end_time"),
                Rows.optionalTime(rs, "returned_at"),
                Rows.status(rs, "status", RentalStatus::fromDb));
    }
}
