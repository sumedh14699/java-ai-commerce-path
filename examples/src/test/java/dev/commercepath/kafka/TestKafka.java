package dev.commercepath.kafka;

import dev.commercepath.kafka.basics.OrderEventPublisher;
import dev.commercepath.kafka.basics.OrderEventReader;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.function.BooleanSupplier;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.AdminClientConfig;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.testcontainers.kafka.KafkaContainer;

/**
 * One Kafka broker for every Kafka test in the run, started on first use. Each test makes its own topic with an
 * explicit partition count, and its own consumer groups, so tests never see each other's records.
 */
public final class TestKafka {

    private static KafkaContainer kafka;   // made on first use, so tests that only use until() need no Docker

    private TestKafka() {}

    public static synchronized String bootstrapServers() {
        if (kafka == null) {
            kafka = new KafkaContainer("apache/kafka:4.4.0");
            kafka.start();   // stopped by Testcontainers when the test JVM exits
        }
        return kafka.getBootstrapServers();
    }

    public static KafkaProducer<String, String> producer() {
        return new KafkaProducer<>(OrderEventPublisher.config(bootstrapServers()));
    }

    public static KafkaConsumer<String, String> consumer(String group) {
        return new KafkaConsumer<>(OrderEventReader.config(bootstrapServers(), group));
    }

    public static KafkaConsumer<String, String> consumer(Map<String, Object> config) {
        return new KafkaConsumer<>(config);
    }

    /** Polls until at least n records have arrived, and returns them in the order they were read. */
    public static List<ConsumerRecord<String, String>> read(Consumer<String, String> consumer, int n) {
        List<ConsumerRecord<String, String>> read = new ArrayList<>();
        until(Duration.ofSeconds(30), () -> consumer.poll(Duration.ofMillis(200)).forEach(read::add),
                () -> read.size() >= n);
        return read;
    }

    /** The offset the group has committed for each partition of the topic, as the broker reports it. */
    public static Map<Integer, Long> committed(String group) {
        try (Admin admin = admin()) {
            Map<Integer, Long> offsets = new HashMap<>();
            admin.listConsumerGroupOffsets(group).partitionsToOffsetAndMetadata().get()
                    .forEach((partition, offset) -> offsets.put(partition.partition(), offset.offset()));
            return offsets;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    public static Admin admin() {
        return Admin.create(Map.of(AdminClientConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers()));
    }

    /** Creates a topic with its own name and the given number of partitions, and returns the name. */
    public static String newTopic(String prefix, int partitions) {
        return createTopic(prefix + "-" + UUID.randomUUID(), partitions);
    }

    public static String createTopic(String name, int partitions) {
        try (Admin admin = admin()) {
            admin.createTopics(List.of(new NewTopic(name, partitions, (short) 1))).all().get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
        return name;
    }

    public static String newGroup() {
        return "group-" + UUID.randomUUID();
    }

    /** Settings merged over a base map, for a test that needs to change one or two. */
    public static Map<String, Object> with(Map<String, Object> base, Object... keysAndValues) {
        Map<String, Object> merged = new HashMap<>(base);
        for (int i = 0; i < keysAndValues.length; i += 2) {
            merged.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return merged;
    }

    /** Runs the step until the condition holds, or fails after the deadline. No fixed sleeps. */
    public static void until(Duration deadline, Runnable step, BooleanSupplier condition) {
        Instant end = Instant.now().plus(deadline);
        while (!condition.getAsBoolean()) {
            if (Instant.now().isAfter(end)) {
                throw new AssertionError("Condition not met within " + deadline);
            }
            step.run();
        }
    }
}
