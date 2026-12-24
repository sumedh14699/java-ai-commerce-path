package dev.commercepath.dsa.greedy;

import java.util.BitSet;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Splitting an order across warehouses so it leaves in as few parcels as possible. Taking the
 * warehouse that holds the most of what is still needed is the obvious rule. It is fast, and it can
 * send more parcels than necessary.
 */
public final class WarehouseAllocator {

    /** Trying every group of warehouses doubles in cost with each one added; past this, it is too slow. */
    public static final int MAX_WAREHOUSES = 20;

    private WarehouseAllocator() {
    }

    // region model
    public record Warehouse(String name, Set<String> skus) {
        public Warehouse {
            Objects.requireNonNull(name);
            skus = Set.copyOf(skus);
        }
    }

    /** The items each chosen warehouse sends, in the order the warehouses were chosen. */
    public record Plan(Map<String, Set<String>> parcels) {
        public int parcelCount() {
            return parcels.size();
        }
    }
    // endregion model

    // region greedy
    /** Each time, the warehouse holding the most items still needed. Ties go to the earlier warehouse. */
    public static Optional<Plan> mostItemsFirst(List<Warehouse> warehouses, Set<String> order) {
        checkNames(warehouses);
        Set<String> needed = new TreeSet<>(order);
        Map<String, Set<String>> parcels = new LinkedHashMap<>();
        while (!needed.isEmpty()) {
            Warehouse best = null;
            Set<String> bestItems = Set.of();
            for (Warehouse w : warehouses) {
                Set<String> items = new TreeSet<>(needed);
                items.retainAll(w.skus());              // O(items still needed), not O(all the warehouse holds)
                if (items.size() > bestItems.size()) {
                    best = w;
                    bestItems = items;
                }
            }
            if (best == null) {
                return Optional.empty();                // some item is in no warehouse
            }
            parcels.put(best.name(), Collections.unmodifiableSet(bestItems));
            needed.removeAll(bestItems);
        }
        return Optional.of(new Plan(Collections.unmodifiableMap(parcels)));
    }
    // endregion greedy

    // region exact
    /** Tries every group of warehouses and keeps the smallest that holds every item: O(2^w · w · items). */
    public static Optional<Plan> fewestParcels(List<Warehouse> warehouses, Set<String> order) {
        checkNames(warehouses);
        int w = warehouses.size();
        if (w > MAX_WAREHOUSES) {
            throw new IllegalArgumentException("Too many warehouses to try every group: " + w);
        }
        List<String> items = List.copyOf(new TreeSet<>(order));
        BitSet[] holds = new BitSet[w];                 // holds[i]: which order items warehouse i has
        for (int i = 0; i < w; i++) {
            holds[i] = new BitSet(items.size());
            for (int k = 0; k < items.size(); k++) {
                holds[i].set(k, warehouses.get(i).skus().contains(items.get(k)));
            }
        }
        int best = -1;
        for (int group = 0; group < 1 << w; group++) {  // bit i set: warehouse i is in the group
            boolean smaller = best < 0 || Integer.bitCount(group) < Integer.bitCount(best);
            if (smaller && holdsAll(holds, group, items.size())) {
                best = group;
            }
        }
        if (best < 0) {
            return Optional.empty();
        }
        Set<String> needed = new TreeSet<>(order);
        Map<String, Set<String>> parcels = new LinkedHashMap<>();
        for (int i = 0; i < w; i++) {
            if ((best >> i & 1) == 1) {
                Set<String> sends = new TreeSet<>(needed);
                sends.retainAll(warehouses.get(i).skus());   // in a smallest group, never empty
                parcels.put(warehouses.get(i).name(), Collections.unmodifiableSet(sends));
                needed.removeAll(sends);
            }
        }
        return Optional.of(new Plan(Collections.unmodifiableMap(parcels)));
    }

    private static boolean holdsAll(BitSet[] holds, int group, int itemCount) {
        BitSet held = new BitSet(itemCount);
        for (int i = 0; i < holds.length; i++) {
            if ((group >> i & 1) == 1) {
                held.or(holds[i]);
            }
        }
        return held.cardinality() == itemCount;
    }
    // endregion exact

    private static void checkNames(List<Warehouse> warehouses) {
        Set<String> names = new HashSet<>();
        for (Warehouse w : warehouses) {
            if (!names.add(w.name())) {
                throw new IllegalArgumentException("Two warehouses are called " + w.name());
            }
        }
    }
}
