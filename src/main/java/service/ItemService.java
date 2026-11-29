package service;

import domain.Item;
import domain.ItemStatus;
import exception.BusinessRuleException;
import infrastructure.AppLogger;
import repository.ItemRepository;
import repository.RentalRepository;

import java.util.List;
import java.util.Map;

public class ItemService {
    private final ItemRepository items;
    private final RentalRepository rentals;
    private final ItemStateMachine machine;
    private final Session session;
    private final ItemValidator validator;
    private final OwnershipChecker ownership;

    public ItemService(ItemRepository items, RentalRepository rentals,
                       Session session, ItemValidator validator, OwnershipChecker ownership) {
        this.items = items;
        this.rentals = rentals;
        this.machine = new ItemStateMachine(items);
        this.session = session;
        this.validator = validator;
        this.ownership = ownership;
    }

    public Item listItem(String name, String description, int costPerDay) {
        long ownerId = currentUserId();
        validator.validate(name, description, costPerDay);
        Item item = items.insert(ownerId, name.trim(), description.trim(), costPerDay);
        AppLogger.get().info("item.listed", Map.of("item_id", item.id(), "owner_id", ownerId));
        return item;
    }

    public List<Item> inventory() {
        return items.findByOwner(currentUserId());
    }

    public List<Item> availableItems() {
        return items.findByOwnerAndStatus(currentUserId(), ItemStatus.AVAILABLE);
    }

    public List<Item> browseAvailable() {
        return items.findByStatusNotOwnedBy(ItemStatus.AVAILABLE, currentUserId());
    }

    public void delist(long itemId) {
        Item item = items.findById(itemId);
        ownership.requireOwner(item);
        machine.moveTo(item, ItemStatus.UNLISTED);
    }

    public void relist(long itemId) {
        Item item = items.findById(itemId);
        ownership.requireOwner(item);
        if (rentals.findActiveByItem(itemId).isPresent()) {
            AppLogger.get().warn("item.relist_rejected", Map.of("item_id", itemId, "reason", "active_rental"));
            throw new BusinessRuleException("'" + item.name() + "' is still out on a rental. Confirm the return first.");
        }
        machine.moveTo(item, ItemStatus.AVAILABLE);
    }

    private long currentUserId() {
        if (!session.isLoggedIn()) {
            throw new BusinessRuleException("You must be logged in.");
        }
        return session.getCurrentUser().id();
    }
}