package repository;

import domain.Rental;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface RentalRepository {
    Rental insert(long itemId, long renterId, LocalDateTime start, LocalDateTime end);
    Rental findById(long id);
     List<Rental> findActiveByOwner(long ownerId);
     Optional<Rental> findActiveByItem(long itemId);
     void close(long rentalId, LocalDateTime returnedAt);
}
