package service;

import domain.Item;
import domain.ItemStatus;
import repository.ItemRepository;
import repository.RentalRepository;
import exception.BusinessRuleException;
import infrastructure.AppLogger;
import java.util.List;
import java.util.Map;

public class ItemService {
    private final ItemRepository items;
    private final RentalRepository rentals;
    private final ItemStateMachine machine;

    public ItemService(ItemRepository items, RentalRepository rentals){
        this.items=items;
        this.rentals =rentals;
        this.machine =new ItemStateMachine(items);
    }

    public Item listItem(long ownerId, String name, String description, int costPerDay){
        if (name == null || name.isBlank()) {
            validationFailed("name", "blank");
            throw new BusinessRuleException("Item name cannot be empty.");
        }
        if (description == null || description.isBlank()) {
            validationFailed("description", "blank");
            throw new BusinessRuleException("Description cannot be empty.");
        }
        if (costPerDay < 0) {
            validationFailed("cost_per_day", "negative");
            throw new BusinessRuleException("Cost per day cannot be negative.");
        }
        Item item = items.insert(ownerId, name.trim(), description.trim(), costPerDay);
        AppLogger.get().info("item.listed", Map.of("item_id", item.id(), "owner_id", ownerId));
        return item;
    }
    public List<Item> inventory(long ownerId){ return items.findByOwner(ownerId);}
    public List<Item> availableItems(long ownerId) {
        return items.findByOwnerAndStatus(ownerId, ItemStatus.AVAILABLE);
    }

    public void delist(long itemId) { machine.moveTo(items.findById(itemId), ItemStatus.UNLISTED); }

    public void relist(long itemId) {
        Item item = items.findById(itemId);
        if (rentals.findActiveByItem(itemId).isPresent()) {
            AppLogger.get().warn("item.relist_rejected", Map.of("item_id", itemId, "reason", "active_rental"));
            throw new BusinessRuleException("'" + item.name() + "' is still out on a rental. Confirm the return first.");
        }
        machine.moveTo(item, ItemStatus.AVAILABLE);
    }

    private static void validationFailed(String field, String reason) {
        AppLogger.get().warn("validation.failed", Map.of("entity", "Item", "field", field, "reason", reason));
    }
}

