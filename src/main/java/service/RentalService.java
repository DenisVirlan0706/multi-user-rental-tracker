package service;

import domain.*;
import exception.BusinessRuleException;
import repository.ItemRepository;
import repository.RentalRepository;
import repository.UserRepository;
import infrastructure.AppLogger;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class RentalService {
    private final ItemRepository items;
    private final RentalRepository rentals;
    private final UserRepository users;
    private final ItemStateMachine machine;
    private final Clock clock;

    public RentalService(ItemRepository items, RentalRepository rentals, UserRepository users, Clock clock) {
        this.items = items;
        this.rentals = rentals;
        this.users = users;
        this.machine = new ItemStateMachine(items);
        this.clock = clock;
    }

    public Rental recordRental(long itemId, String renterName, int days) {
        if (renterName == null || renterName.isBlank()) {
            validationFailed("renter", "blank");
            throw new BusinessRuleException("Renter name cannot be empty.");
        }
        if (days < 1) {
            validationFailed("days", "out_of_range");
            throw new BusinessRuleException("Duration must be at least 1 day.");
        }

        Item item = items.findById(itemId);
        if (item.status() != ItemStatus.AVAILABLE) {
            AppLogger.get().warn("rental.rejected", Map.of("item_id", itemId, "reason", "unavailable"));
            throw new BusinessRuleException("'" + item.name() + "' is not available for rent (status: "
                    + item.status().dbValue() + ").");
        }
        String name = renterName.trim();
        User renter = users.findByUsername(name).orElseGet(() -> users.insert(name)); // reuse, never duplicate
        LocalDateTime start = LocalDateTime.now(clock);
        Rental rental = rentals.insert(itemId, renter.id(), start, start.plusDays(days));
        machine.moveTo(item, ItemStatus.RENTED);
        AppLogger.get().info("rental.created", Map.of("rental_id", rental.id(), "item_id", itemId,
                "renter_id", renter.id()));
        return rental;
    }

    /** Active rentals of the owner's items, soonest due date first. */
    public List<RentalView> activeRentals(long ownerId) {
        return rentals.findActiveByOwner(ownerId).stream()
                .sorted(Comparator.comparing(Rental::end))
                .map(this::toView)
                .toList();
    }

    public void confirmReturn(long rentalId) {
        Rental rental = rentals.findById(rentalId);
        if (rental.status() != RentalStatus.ACTIVE) {
            AppLogger.get().warn("return.rejected", Map.of("rental_id", rentalId, "reason", "already_closed"));
            throw new BusinessRuleException("This rental is already closed.");
        }
        Item item = items.findById(rental.itemId());
        rentals.close(rentalId, LocalDateTime.now(clock));
        if (item.status() == ItemStatus.RENTED) {
            machine.moveTo(item, ItemStatus.AVAILABLE);
        } // delisted while out (UNLISTED): stays unlisted
        AppLogger.get().info("return.confirmed", Map.of("rental_id", rentalId, "item_id", item.id(),
                "renter_id", rental.renterId()));
    }

    private static void validationFailed(String field, String reason) {
        AppLogger.get().warn("validation.failed", Map.of("entity", "Rental", "field", field, "reason", reason));
    }

    private RentalView toView(Rental r) {
        return new RentalView(r.id(), items.findById(r.itemId()).name(),
                users.findById(r.renterId()).username(), r.start(), r.end(), r.status());
    }
}


