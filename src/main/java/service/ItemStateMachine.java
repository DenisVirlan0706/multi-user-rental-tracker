package service;

import domain.Item;
import domain.ItemStatus;
import repository.ItemRepository;
import exception.BusinessRuleException;

public class ItemStateMachine {

    private final ItemRepository items;

    public ItemStateMachine(ItemRepository items){this.items =items;}

      public void moveTo(Item item, ItemStatus next){
        if(!item.status().canMoveTo(next)) {
            throw new BusinessRuleException("Item '" + item.name() + " 'cannot go from " + item.status().dbValue() + " to " + next.dbValue() + ".");
        }
        items.updateStatus(item.id(), next);
        }
      }

