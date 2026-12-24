package dev.commercepath.dsa.graphs;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * The order to start services in, given what each one needs running first. It is a topological
 * sort done in waves: every service in a wave can start in parallel once the earlier waves are up.
 * If the needs form a loop, no order exists, and the plan names the loop.
 */
public final class ServiceStartOrder {

    private ServiceStartOrder() {
    }

    // region model
    public sealed interface Plan permits Waves, Cycle {
    }

    /** Services to start together, wave by wave. Names in a wave are sorted, so plans are stable. */
    public record Waves(List<List<String>> waves) implements Plan {
    }

    /** A loop of needs: each service needs the next, and the last name repeats the first. */
    public record Cycle(List<String> path) implements Plan {
    }
    // endregion model

    // region waves
    /** needs: each service, mapped to the services it needs running first. Every name must be a key. */
    public static Plan plan(Map<String, ? extends Collection<String>> needs) {
        Map<String, SortedSet<String>> deps = new TreeMap<>();     // a set: a need listed twice counts once
        Map<String, List<String>> neededBy = new HashMap<>();
        for (var entry : needs.entrySet()) {
            SortedSet<String> own = new TreeSet<>(entry.getValue());
            for (String dep : own) {
                if (!needs.containsKey(dep)) {
                    throw new IllegalArgumentException(entry.getKey() + " needs " + dep + ", which is not declared");
                }
                neededBy.computeIfAbsent(dep, k -> new ArrayList<>()).add(entry.getKey());
            }
            deps.put(entry.getKey(), own);
        }
        Map<String, Integer> waiting = new HashMap<>();             // needs not yet started
        List<String> wave = new ArrayList<>();
        deps.forEach((service, own) -> {
            waiting.put(service, own.size());
            if (own.isEmpty()) {
                wave.add(service);                                  // sorted: deps is a TreeMap
            }
        });
        List<List<String>> waves = new ArrayList<>();
        int started = 0;
        for (List<String> current = wave; !current.isEmpty(); ) {
            waves.add(List.copyOf(current));
            started += current.size();
            List<String> next = new ArrayList<>();
            for (String service : current) {
                for (String dependent : neededBy.getOrDefault(service, List.of())) {
                    if (waiting.merge(dependent, -1, Integer::sum) == 0) {
                        next.add(dependent);                        // its last need just started
                    }
                }
            }
            Collections.sort(next);
            current = next;
        }
        return started == deps.size() ? new Waves(waves) : new Cycle(findCycle(deps, waiting));
    }
    // endregion waves

    // region cycle
    /**
     * Every service still waiting needs at least one other service still waiting. So following
     * those needs never stops, and with finitely many services it must come back to one: a loop.
     */
    private static List<String> findCycle(Map<String, SortedSet<String>> deps, Map<String, Integer> waiting) {
        String at = deps.keySet().stream().filter(s -> waiting.get(s) > 0).findFirst().orElseThrow();
        Map<String, Integer> seenAt = new HashMap<>();
        List<String> walk = new ArrayList<>();
        while (!seenAt.containsKey(at)) {
            seenAt.put(at, walk.size());
            walk.add(at);
            at = deps.get(at).stream().filter(s -> waiting.get(s) > 0).findFirst().orElseThrow();
        }
        List<String> loop = new ArrayList<>(walk.subList(seenAt.get(at), walk.size()));   // cut off the lead-in
        loop.add(at);
        return List.copyOf(loop);
    }
    // endregion cycle
}
