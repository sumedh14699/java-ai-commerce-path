package dev.commercepath.dsa.advancedgraphs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Which warehouse should serve each place, and by which roads? One Dijkstra run with every
 * warehouse as a source answers it for all places at once: each place is settled by whichever
 * warehouse reaches it first.
 */
public final class DeliveryRouter {

    private DeliveryRouter() {
    }

    // region model
    /** A two-way road and how many minutes it takes to drive. */
    public record Road(String from, String to, int minutes) {
        public Road {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
            if (minutes < 0) {
                throw new IllegalArgumentException("minutes must not be negative: " + from + " - " + to);
            }
        }
    }

    /** The warehouse that serves a place, the drive in minutes, and the stops from the warehouse. */
    public record Route(String warehouse, long minutes, List<String> stops) {
    }
    // endregion model

    // region nearest
    public static Map<String, Route> nearestWarehouse(List<Road> roads, Set<String> warehouses) {
        Map<String, Integer> index = new HashMap<>();
        List<String> names = new ArrayList<>();
        List<List<int[]>> adj = new ArrayList<>();                  // {to, minutes}
        for (String w : new TreeSet<>(warehouses)) {
            place(w, index, names, adj);
        }
        for (Road r : roads) {
            int a = place(r.from(), index, names, adj);
            int b = place(r.to(), index, names, adj);
            adj.get(a).add(new int[] {b, r.minutes()});
            adj.get(b).add(new int[] {a, r.minutes()});
        }
        int n = names.size();
        long[] minutes = new long[n];
        String[] owner = new String[n];
        int[] prev = new int[n];
        Arrays.fill(minutes, Long.MAX_VALUE);
        Arrays.fill(prev, -1);
        // Ties go to the warehouse whose name sorts first, so the same input always gives the same plan.
        record Entry(long minutes, String warehouse, int place) {
        }
        PriorityQueue<Entry> queue = new PriorityQueue<>(
            Comparator.comparingLong(Entry::minutes).thenComparing(Entry::warehouse));
        for (String w : warehouses) {
            int p = index.get(w);
            minutes[p] = 0;
            owner[p] = w;
            queue.add(new Entry(0, w, p));
        }
        while (!queue.isEmpty()) {
            Entry e = queue.poll();
            int u = e.place();
            if (e.minutes() != minutes[u] || !e.warehouse().equals(owner[u])) {
                continue;                                           // stale: settled better already
            }
            for (int[] road : adj.get(u)) {
                int v = road[0];
                long d = e.minutes() + road[1];
                if (d < minutes[v] || d == minutes[v] && e.warehouse().compareTo(owner[v]) < 0) {
                    minutes[v] = d;
                    owner[v] = e.warehouse();
                    prev[v] = u;
                    queue.add(new Entry(d, e.warehouse(), v));
                }
            }
        }
        Map<String, Route> plan = new TreeMap<>();
        for (int p = 0; p < n; p++) {
            if (owner[p] == null) {
                continue;                                           // no warehouse can reach it
            }
            List<String> stops = new ArrayList<>();
            for (int v = p; v != -1; v = prev[v]) {
                stops.add(names.get(v));
            }
            plan.put(names.get(p), new Route(owner[p], minutes[p], List.copyOf(stops.reversed())));
        }
        return plan;
    }
    // endregion nearest

    private static int place(String name, Map<String, Integer> index, List<String> names, List<List<int[]>> adj) {
        return index.computeIfAbsent(name, k -> {
            names.add(k);
            adj.add(new ArrayList<>());
            return names.size() - 1;
        });
    }
}
