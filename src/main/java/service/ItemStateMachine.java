package service;

import domain.Item;
import domain.ItemStatus;
import exception.BusinessRuleException;
import repository.ItemRepository;

public class ItemStateMachine {

    private final ItemRepository items;

    public ItemStateMachine(ItemRepository items) {
        this.items = items;
    }

    public void moveTo(Item item, ItemStatus next) {
        ItemStatus current = item.status();

        if (!current.canMoveTo(next)) {
            throw new BusinessRuleException(
                    "Item '" + item.name() + "' cannot go from "
                            + current.dbValue() + " to " + next.dbValue() + ".");
        }

        items.updateStatus(item.id(), next);
    }
}