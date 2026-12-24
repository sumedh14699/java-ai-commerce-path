package dev.commercepath.java.jvm;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryPoolMXBean;
import java.lang.management.MemoryType;
import java.lang.management.MemoryUsage;
import java.util.List;

/** What the running JVM says about its own memory, read through the standard management beans. */
public record MemoryReport(
        long heapUsedBytes,
        long heapMaxBytes,
        List<Pool> pools,
        List<Collector> collectors) {

    /** A memory pool: a heap region such as eden, or a non-heap area such as Metaspace. */
    public record Pool(String name, boolean heap, long usedBytes) {}

    /** A garbage collector and how often it has run so far. */
    public record Collector(String name, long collections, long totalMillis) {}

    public MemoryReport {
        pools = List.copyOf(pools);
        collectors = List.copyOf(collectors);
    }

    // region report
    public static MemoryReport now() {
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        List<Pool> pools = ManagementFactory.getMemoryPoolMXBeans().stream()
                .map(MemoryReport::pool)
                .toList();
        List<Collector> collectors = ManagementFactory.getGarbageCollectorMXBeans().stream()
                .map(MemoryReport::collector)
                .toList();
        return new MemoryReport(heap.getUsed(), heap.getMax(), pools, collectors);
    }

    private static Pool pool(MemoryPoolMXBean bean) {
        return new Pool(bean.getName(), bean.getType() == MemoryType.HEAP, bean.getUsage().getUsed());
    }

    private static Collector collector(GarbageCollectorMXBean bean) {
        return new Collector(bean.getName(), bean.getCollectionCount(), bean.getCollectionTime());
    }
    // endregion report
}
