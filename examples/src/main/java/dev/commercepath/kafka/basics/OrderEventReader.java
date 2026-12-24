package dev.commercepath.kafka.basics;

import java.time.Duration;
import java.util.Map;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerRecords;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.StringDeserializer;

/** Reads order events as a member of a consumer group, and commits only what it has processed. */
public final class OrderEventReader implements AutoCloseable {

    private final Consumer<String, String> consumer;

    public OrderEventReader(Consumer<String, String> consumer) {
        this.consumer = consumer;
    }

    // region consumer-config
    public static Map<String, Object> config(String bootstrapServers, String groupId) {
        return Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ConsumerConfig.GROUP_ID_CONFIG, groupId,
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, false,    // commit after processing, not on a timer
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest"); // a new group starts at the beginning
    }
    // endregion consumer-config

    // region poll
    /**
     * One round: fetch, process every record, then commit. If processing fails, nothing is committed, and each
     * partition is moved back to the first record of this batch, so the whole batch is read again. Records that
     * were processed before the failure are processed twice: this is at-least-once delivery.
     */
    public int pollOnce(Duration timeout, java.util.function.Consumer<ConsumerRecord<String, String>> process) {
        ConsumerRecords<String, String> records = consumer.poll(timeout);
        try {
            for (ConsumerRecord<String, String> record : records) {
                process.accept(record);
            }
        } catch (RuntimeException failure) {
            for (TopicPartition partition : records.partitions()) {
                consumer.seek(partition, records.records(partition).getFirst().offset());
            }
            throw failure;
        }
        consumer.commitSync();
        return records.count();
    }
    // endregion poll

    @Override
    public void close() {
        consumer.close();
    }
}
