package service;

import exception.BusinessRuleException;

import infrastructure.AppLogger;

import java.util.Map;

public class ItemValidator {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    public void validate(String name, String description, int costPerDay) {
        if (name == null || name.isBlank()) {
            throw fail("name", "blank", "Item name cannot be empty.");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw fail("name", "too_long", "Item name is too long.");
        }
        if (description == null || description.isBlank()) {
            throw fail("description", "blank", "Description cannot be empty.");
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw fail("description", "too_long", "Description is too long.");
        }
        if (costPerDay < 0) {
            throw fail("cost_per_day", "negative", "Cost per day cannot be negative.");
        }
    }

    private static BusinessRuleException fail(String field, String reason, String message) {
        AppLogger.get().warn("validation.failed", Map.of("entity", "Item", "field", field, "reason", reason));
        return new BusinessRuleException(message);
    }
}