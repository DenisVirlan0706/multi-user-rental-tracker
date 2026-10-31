package repository;

import domain.Item;
import domain.ItemStatus;

import java.util.List;

public interface ItemRepository {
    Item insert(long ownerId, String name, String description, int costPerDay);
    Item findById(long id);
    List<Item> findByOwner(long ownerId);
    List<Item> findByOwnerAndStatus(long ownerId, ItemStatus status);
    void updateStatus(long itemId, ItemStatus status);

}
