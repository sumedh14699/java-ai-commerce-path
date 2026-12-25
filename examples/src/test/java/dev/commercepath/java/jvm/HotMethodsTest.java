package dev.commercepath.java.jvm;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.java.jvm.HotMethods.Count;
import dev.commercepath.java.jvm.HotMethods.Sample;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import jdk.jfr.Recording;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HotMethodsTest {

    private static final List<Sample> SAMPLES = List.of(
            new Sample("main", List.of("String.equals", "ArrayList.indexOf", "Checkout.missing", "Checkout.run")),
            new Sample("main", List.of("String.equals", "ArrayList.indexOf", "Checkout.missing", "Checkout.run")),
            new Sample("main", List.of("ArrayList.indexOf", "Checkout.missing", "Checkout.run")),
            new Sample("main", List.of("Checkout.total", "Checkout.run")),
            new Sample("main", List.of("Tree.walk", "Tree.walk", "Tree.walk")));

    @Test
    void selfTimeCountsOnlyTheRunningMethod() {
        assertThat(HotMethods.self(SAMPLES, 3)).containsExactly(
                new Count("String.equals", 2),
                new Count("ArrayList.indexOf", 1),
                new Count("Checkout.total", 1));
    }

    @Test
    void totalTimeGivesCallersTheirCalleesTime() {
        assertThat(HotMethods.total(SAMPLES, 3)).containsExactly(
                new Count("Checkout.run", 4),
                new Count("ArrayList.indexOf", 3),
                new Count("Checkout.missing", 3));
    }

    @Test
    void recursionCountsOncePerSample() {
        assertThat(HotMethods.total(SAMPLES, 10)).contains(new Count("Tree.walk", 1));
    }

    @Test
    void noSamplesGiveNoCounts() {
        assertThat(HotMethods.self(List.of(), 5)).isEmpty();
        assertThat(HotMethods.total(List.of(new Sample("main", List.of())), 5)).isEmpty();
    }

    // region profile
    @Test
    void aProfileOfTheSlowVersionPointsAtTheListScan(@TempDir Path dir) throws Exception {
        List<String> catalogue = skus("CAT-", 20_000);
        List<String> ordered = skus("ORD-", 500);   // none of these are in the catalogue
        Path file = dir.resolve("profile.jfr");

        String me = Thread.currentThread().getName();
        List<Sample> mine;
        try (Recording recording = new Recording()) {
            recording.enable("jdk.ExecutionSample").withPeriod(Duration.ofMillis(10));
            recording.start();
            // A busy machine can deliver far fewer samples than one per 10 ms, so run in one-second rounds until
            // there are enough to judge, for at most ten seconds.
            long giveUp = System.nanoTime() + Duration.ofSeconds(10).toNanos();
            do {
                long end = System.nanoTime() + Duration.ofSeconds(1).toNanos();
                while (System.nanoTime() < end) {
                    MissingSkus.slow(catalogue, ordered);
                }
                recording.dump(file);   // everything recorded so far
                mine = HotMethods.read(file).stream().filter(s -> s.thread().equals(me)).toList();
            } while (mine.size() < 50 && System.nanoTime() < giveUp);
            recording.stop();
        }
        assertThat(mine).hasSizeGreaterThan(10);

        // Nearly every sample is under slow(), inside the list scan it calls.
        long inSlow =
                onStack(mine, "dev.commercepath.java.jvm.MissingSkus.slow");
        long inScan = onStack(mine, "java.util.ArrayList.indexOf");
        List<Count> top = HotMethods.self(mine, 3);   // shown if a check fails
        assertThat(inSlow).as("self time: %s", top)
                .isGreaterThanOrEqualTo(mine.size() * 8L / 10);
        assertThat(inScan).as("self time: %s", top)
                .isGreaterThanOrEqualTo(mine.size() * 8L / 10);
        // Not checked: the method on top of each sample. It changed with
        // what this JVM had run before; the frames under it did not.
    }

    /** How many samples have the method anywhere on their stack. */
    private static long onStack(List<Sample> samples, String method) {
        return samples.stream()
                .filter(s -> s.frames().contains(method))
                .count();
    }
    // endregion profile

    private static List<String> skus(String prefix, int count) {
        List<String> skus = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            skus.add(prefix + i);
        }
        return skus;
    }
}
