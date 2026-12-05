package service;


import exception.BusinessRuleException;
import infrastructure.AppLogger;

import java.time.LocalDateTime;
import java.util.Map;

public class RentalValidator {

    public void validate(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            throw rejected("dates", "missing", "Rental dates are required.");
        }
        if (!end.isAfter(start)) {
            throw rejected("dates", "end_not_after_start", "End must be after start.");
        }
    }

    private static BusinessRuleException rejected(String field, String reason, String message) {
        AppLogger.get().warn("validation.failed", Map.of("entity", "Rental", "field", field, "reason", reason));
        return new BusinessRuleException(message);
    }
}
