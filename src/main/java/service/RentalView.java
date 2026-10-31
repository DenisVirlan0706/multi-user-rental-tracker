package service;

import domain.RentalStatus;

import java.time.LocalDateTime;

public record RentalView(long rentalId, String itemName, String renterUsername,
                         LocalDateTime start, LocalDateTime end, RentalStatus status) {
}
