package service;

import domain.Item;
import exception.BusinessRuleException;

public class OwnershipChecker {

    private final Session session;

    public OwnershipChecker(Session session) {
        this.session = session;
    }

    public void requireOwner(Item item) {
        if (!session.isLoggedIn()) {
            throw new BusinessRuleException("You must be logged in.");
        }
        if (session.getCurrentUser().id() != item.ownerId()) {
            throw new BusinessRuleException("You can only modify your own items.");
        }
    }
}