package service;

import exception.BusinessRuleException;

import java.time.LocalDateTime;

public class RentalValidator {

    public void validate(LocalDateTime start, LocalDateTime end) {
        if (start == null || end == null) {
            throw new BusinessRuleException("Rental dates are required.");
        }
        if (!end.isAfter(start)) {
            throw new BusinessRuleException("End must be after start.");
        }
    }
}
