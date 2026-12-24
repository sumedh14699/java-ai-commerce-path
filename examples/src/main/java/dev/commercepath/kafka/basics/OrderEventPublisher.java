package dev.commercepath.kafka.basics;

import java.util.Map;
import java.util.concurrent.ExecutionException;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.apache.kafka.common.serialization.StringSerializer;

/**
 * Publishes order events. The record key is the order id, so every event of one order goes to the same partition,
 * and consumers read them in the order they were written.
 */
public final class OrderEventPublisher implements AutoCloseable {

    private final Producer<String, String> producer;
    private final String topic;

    public OrderEventPublisher(Producer<String, String> producer, String topic) {
        this.producer = producer;
        this.topic = topic;
    }

    // region producer-config
    /** Each setting here is already the Kafka 4.4 default. Writing them down says they were chosen on purpose. */
    public static Map<String, Object> config(String bootstrapServers) {
        return Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class,
                ProducerConfig.ACKS_CONFIG, "all",                    // wait until all in-sync replicas have it
                ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true,        // a batch the producer retries is written once
                ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 120_000);   // then give up, and say so, after 2 minutes
    }
    // endregion producer-config

    // region send
    /**
     * Sends one event and waits for the broker to acknowledge it. send() on its own only queues the record; a
     * failure arrives later, through the returned future, and is lost if nobody looks at it. The wait needs no
     * timeout of its own: delivery.timeout.ms already bounds it, and a shorter one would give up on a record
     * the producer is still trying to deliver.
     */
    public RecordMetadata publish(String orderId, String event) throws InterruptedException, ExecutionException {
        return producer.send(new ProducerRecord<>(topic, orderId, event)).get();
    }
    // endregion send

    @Override
    public void close() {
        producer.close();
    }
}
