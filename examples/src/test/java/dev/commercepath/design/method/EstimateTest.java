package dev.commercepath.design.method;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class EstimateTest {

    // region worked-example
    /** "Where is my order?" on a sale day. Every input is an assumption, said out loud and written down. */
    @Test
    void whereIsMyOrderOnASaleDay() {
        long ordersPerDay = 2_000_000;                      // assumed
        long pageViewsPerDay = ordersPerDay * 5;            // assumed: each order's page is opened 5 times
        long courierUpdatesPerDay = ordersPerDay * 6;       // assumed: 6 tracking updates per order
        double busiestHour = 3;                             // assumed: the busiest hour is 3 times the average
        int bytesPerUpdate = 300;                           // assumed: one row with its index entries

        double reads = Estimate.peak(Estimate.perSecond(pageViewsPerDay), busiestHour);
        double writes = Estimate.peak(Estimate.perSecond(courierUpdatesPerDay), busiestHour);

        assertThat(reads).isCloseTo(347, within(1.0));     // so: hundreds a second, not thousands; one database
        assertThat(writes).isCloseTo(417, within(1.0));    // so: as many writes as reads; not a read-only cache problem
        assertThat(Estimate.gigabytesPerYear(courierUpdatesPerDay, bytesPerUpdate))
                .isCloseTo(1_314, within(1.0));            // so: at most 1.3 TB a year (every day a sale day); partition by month
        assertThat(Estimate.inFlight(reads, Duration.ofMillis(10)))
                .isCloseTo(3.5, within(0.1));              // so: if a read holds a connection 10 ms, the pool is not the limit
    }
    // endregion worked-example

    // region ceiling-test
    @Test
    void fourWorkersTaking50msEachCannotFinishMoreThan80TasksASecond() throws Exception {
        assertThat(Estimate.maxPerSecond(4, Duration.ofMillis(50))).isEqualTo(80.0);

        ExecutorService workers = Executors.newFixedThreadPool(4);
        try {
            long start = System.nanoTime();
            List<Future<?>> tasks = IntStream.range(0, 80)
                    .<Future<?>>mapToObj(i -> workers.submit(() -> pause(50)))
                    .toList();
            for (Future<?> task : tasks) {
                task.get();
            }
            long elapsedMillis = (System.nanoTime() - start) / 1_000_000;

            assertThat(elapsedMillis).isGreaterThanOrEqualTo(950);   // 80 tasks need at least a second, however fast the machine
        } finally {
            workers.shutdownNow();
        }
    }
    // endregion ceiling-test

    static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
