package domain;

import java.time.LocalDateTime;

public record Rental(long id, long itemId, long renterId, LocalDateTime start,
                     LocalDateTime end, LocalDateTime returnedAt, RentalStatus status) {}


