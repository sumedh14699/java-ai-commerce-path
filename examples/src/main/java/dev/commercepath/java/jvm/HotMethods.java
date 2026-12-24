package dev.commercepath.java.jvm;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import jdk.jfr.consumer.RecordedEvent;
import jdk.jfr.consumer.RecordedFrame;
import jdk.jfr.consumer.RecordedMethod;
import jdk.jfr.consumer.RecordedStackTrace;
import jdk.jfr.consumer.RecordedThread;
import jdk.jfr.consumer.RecordingFile;

/** Reads CPU samples from a JDK Flight Recorder file and counts where the time went. */
public final class HotMethods {

    private HotMethods() {}

    /** One CPU sample: the thread, and its stack with the running method first. */
    public record Sample(String thread, List<String> frames) {
        public Sample {
            frames = List.copyOf(frames);
        }
    }

    /** A method and how many samples it appeared in. */
    public record Count(String method, long samples) {}

    // region read
    /** Every jdk.ExecutionSample in the file. Each one is a snapshot of a thread running Java code. */
    public static List<Sample> read(Path recording) throws IOException {
        List<Sample> samples = new ArrayList<>();
        for (RecordedEvent event : RecordingFile.readAllEvents(recording)) {
            if (!event.getEventType().getName().equals("jdk.ExecutionSample")) {
                continue;
            }
            RecordedStackTrace stack = event.getStackTrace();
            if (stack == null) {
                continue;
            }
            List<String> frames = new ArrayList<>();
            for (RecordedFrame frame : stack.getFrames()) {
                RecordedMethod method = frame.getMethod();
                frames.add(method.getType().getName() + "." + method.getName());
            }
            RecordedThread thread = event.getThread("sampledThread");
            samples.add(new Sample(thread == null ? "?" : thread.getJavaName(), frames));
        }
        return samples;
    }
    // endregion read

    // region count
    /** Self time: the method that was running when the sample was taken. */
    public static List<Count> self(List<Sample> samples, int limit) {
        Map<String, Long> counts = new HashMap<>();
        for (Sample sample : samples) {
            if (!sample.frames().isEmpty()) {
                counts.merge(sample.frames().get(0), 1L, Long::sum);
            }
        }
        return top(counts, limit);
    }

    /** Total time: every method on the stack, counted once per sample, so callers get their callees' time. */
    public static List<Count> total(List<Sample> samples, int limit) {
        Map<String, Long> counts = new HashMap<>();
        for (Sample sample : samples) {
            Set<String> once = new LinkedHashSet<>(sample.frames());   // recursion must not count twice
            for (String method : once) {
                counts.merge(method, 1L, Long::sum);
            }
        }
        return top(counts, limit);
    }
    // endregion count

    private static List<Count> top(Map<String, Long> counts, int limit) {
        return counts.entrySet().stream()
                .map(e -> new Count(e.getKey(), e.getValue()))
                .sorted(Comparator.comparingLong(Count::samples).reversed().thenComparing(Count::method))
                .limit(limit)
                .toList();
    }
}
