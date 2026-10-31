package service;

import domain.Item;
import domain.ItemStatus;
import repository.ItemRepository;
import repository.RentalRepository;
import exception.BusinessRuleException;
import java.util.List;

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
        if( name==null || name.isBlank()) throw new BusinessRuleException("Item name cannot be empty.");
        if(description == null || description.isBlank()) throw new BusinessRuleException("Description cannot be empty.");
        if(costPerDay<0) throw new BusinessRuleException("Cost per day cannot be negative.");
        return items.insert(ownerId, name.trim(), description.trim(), costPerDay);
    }
    public List<Item> inventory(long ownerId){ return items.findByOwner(ownerId);}
    public List<Item> availableItems(long ownerId) {
        return items.findByOwnerAndStatus(ownerId, ItemStatus.AVAILABLE);
    }

    public void delist(long itemId) { machine.moveTo(items.findById(itemId), ItemStatus.UNLISTED); }

    public void relist(long itemId) {
        Item item = items.findById(itemId);
        if (rentals.findActiveByItem(itemId).isPresent()) {
            throw new BusinessRuleException("'" + item.name() + "' is still out on a rental. Confirm the return first.");
        }
        machine.moveTo(item, ItemStatus.AVAILABLE);
    }

    }

