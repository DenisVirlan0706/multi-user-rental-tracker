package domain;

import java.time.LocalDateTime;

public record Item(long id, long ownerId, String name, String description, int costPerDay,
                   ItemStatus status, LocalDateTime createdAt) {
}
