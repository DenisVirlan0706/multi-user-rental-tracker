package service;

import exception.BusinessRuleException;

public class ItemValidator {

    private static final int MAX_NAME_LENGTH = 100;
    private static final int MAX_DESCRIPTION_LENGTH = 500;

    public void validate(String name, String description, int costPerDay) {
        if (name == null || name.isBlank()) {
            throw new BusinessRuleException("Item name cannot be empty.");
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new BusinessRuleException("Item name is too long.");
        }
        if (description == null || description.isBlank()) {
            throw new BusinessRuleException("Description cannot be empty.");
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new BusinessRuleException("Description is too long.");
        }
        if (costPerDay < 0) {
            throw new BusinessRuleException("Cost per day cannot be negative.");
        }
    }
}