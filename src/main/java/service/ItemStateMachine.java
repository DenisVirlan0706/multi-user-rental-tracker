package service;

import domain.Item;
import domain.ItemStatus;
import exception.BusinessRuleException;
import repository.ItemRepository;
import infrastructure.AppLogger;
import java.util.Map;

public class ItemStateMachine {

    private final ItemRepository items;

    public ItemStateMachine(ItemRepository items) {
        this.items = items;
    }

    public void moveTo(Item item, ItemStatus next) {
        ItemStatus current = item.status();

        if (!current.canMoveTo(next)) {
            AppLogger.get().warn("item.transition_rejected", Map.of("item_id", item.id(),
                    "from", current.dbValue(), "to", next.dbValue()));
            throw new BusinessRuleException(
                    "Item '" + item.name() + "' cannot go from "
                            + current.dbValue() + " to " + next.dbValue() + ".");
        }

        items.updateStatus(item.id(), next);
        AppLogger.get().info("item.status_changed", Map.of("item_id", item.id(), "status", next.dbValue()));
    }
}
