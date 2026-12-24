package dev.commercepath.java.concurrency;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Reserves a whole cart or nothing. Each SKU has its own lock, so carts with different
 * products never wait for each other. A cart that needs several SKUs locks them in one
 * global order, alphabetical, so two carts can never each hold a lock the other needs.
 */
public final class CartReservations {

    /** One SKU's count, guarded by its own lock. */
    private static final class Slot {
        final ReentrantLock lock = new ReentrantLock();
        int available;

        Slot(int available) {
            this.available = available;
        }
    }

    private final Map<String, Slot> slots;   // never changes after the constructor

    public CartReservations(Map<String, Integer> initial) {
        Map<String, Slot> built = new TreeMap<>();
        initial.forEach((sku, units) -> built.put(sku, new Slot(units)));
        this.slots = Map.copyOf(built);
    }

    // region reserve-cart
    public boolean reserve(Map<String, Integer> cart) {
        TreeMap<String, Integer> inOrder = new TreeMap<>(cart);   // the one global lock order
        List<Slot> locked = new ArrayList<>();
        try {
            for (String sku : inOrder.keySet()) {
                Slot slot = slots.get(sku);
                if (slot == null) {
                    return false;
                }
                slot.lock.lock();
                locked.add(slot);
            }
            for (Map.Entry<String, Integer> line : inOrder.entrySet()) {
                if (slots.get(line.getKey()).available < line.getValue()) {
                    return false;   // nothing has changed yet, so there is nothing to undo
                }
            }
            for (Map.Entry<String, Integer> line : inOrder.entrySet()) {
                slots.get(line.getKey()).available -= line.getValue();
            }
            return true;
        } finally {
            for (int i = locked.size() - 1; i >= 0; i--) {
                locked.get(i).lock.unlock();
            }
        }
    }
    // endregion reserve-cart

    public int available(String sku) {
        Slot slot = slots.get(sku);
        if (slot == null) {
            return 0;
        }
        slot.lock.lock();
        try {
            return slot.available;
        } finally {
            slot.lock.unlock();
        }
    }
}
