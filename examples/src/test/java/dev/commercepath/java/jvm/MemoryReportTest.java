package dev.commercepath.java.jvm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.sun.management.HotSpotDiagnosticMXBean;
import com.sun.management.VMOption;
import java.lang.management.ManagementFactory;
import org.junit.jupiter.api.Test;

class MemoryReportTest {

    @Test
    void theHeapHasAUsedSizeAndALimit() {
        MemoryReport report = MemoryReport.now();

        assertThat(report.heapUsedBytes()).isPositive();
        assertThat(report.heapMaxBytes()).isGreaterThanOrEqualTo(report.heapUsedBytes());
        assertThat(report.heapMaxBytes()).isEqualTo(Runtime.getRuntime().maxMemory());
    }

    @Test
    void classMetadataLivesOutsideTheHeapInMetaspace() {
        MemoryReport report = MemoryReport.now();

        assertThat(report.pools()).anySatisfy(pool -> {
            assertThat(pool.name()).isEqualTo("Metaspace");
            assertThat(pool.heap()).isFalse();
            assertThat(pool.usedBytes()).isPositive();
        });
        assertThat(report.pools()).anySatisfy(pool -> assertThat(pool.heap()).isTrue());
    }

    @Test
    void collectorsCountTheirRuns() {
        long before = totalCollections(MemoryReport.now());
        System.gc();   // only a request; fine in a test, a smell in a service

        assertThat(MemoryReport.now().collectors()).isNotEmpty();
        assertThat(totalCollections(MemoryReport.now())).isGreaterThan(before);
    }

    // region flags
    @Test
    void maxRamPercentageDefaultsTo25() {
        HotSpotDiagnosticMXBean hotspot = ManagementFactory.getPlatformMXBean(HotSpotDiagnosticMXBean.class);
        VMOption percent = hotspot.getVMOption("MaxRAMPercentage");
        assumeTrue(percent.getOrigin() == VMOption.Origin.DEFAULT, "MaxRAMPercentage was set on this JVM");

        assertThat(Double.parseDouble(percent.getValue())).isEqualTo(25.0);
    }
    // endregion flags

    private static long totalCollections(MemoryReport report) {
        return report.collectors().stream().mapToLong(MemoryReport.Collector::collections).sum();
    }
}
