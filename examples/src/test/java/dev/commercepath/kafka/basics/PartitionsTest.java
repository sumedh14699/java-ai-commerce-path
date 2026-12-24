package dev.commercepath.kafka.basics;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.kafka.TestKafka;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.NewPartitions;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.RecordMetadata;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Keys, partitions and ordering on a real broker. Runs where Docker is available, which includes CI. */
@Testcontainers(disabledWithoutDocker = true)
class PartitionsTest {

    // region order-test
    @Test
    void theEventsOfOneOrderArriveInTheOrderTheyWereSent() throws Exception {
        String topic = TestKafka.newTopic("order-events", 3);
        try (OrderEventPublisher publisher = new OrderEventPublisher(TestKafka.producer(), topic)) {
            for (String event : List.of("PLACED", "PAID", "SHIPPED")) {
                for (int order = 1; order <= 5; order++) {
                    RecordMetadata sent = publisher.publish("ord-" + order, event);
                    assertThat(sent.partition()).isEqualTo(KeyPartitions.partitionFor("ord-" + order, 3));
                }
            }
        }

        Map<String, List<String>> byOrder = new HashMap<>();
        try (KafkaConsumer<String, String> consumer = TestKafka.consumer(TestKafka.newGroup())) {
            consumer.subscribe(List.of(topic));
            for (ConsumerRecord<String, String> record : TestKafka.read(consumer, 15)) {
                byOrder.computeIfAbsent(record.key(), key -> new ArrayList<>()).add(record.value());
            }
        }

        assertThat(byOrder).hasSize(5);
        byOrder.values().forEach(events -> assertThat(events).containsExactly("PLACED", "PAID", "SHIPPED"));
    }
    // endregion order-test

    // region more-partitions-test
    @Test
    void addingPartitionsSendsSomeKeysToADifferentPartition() throws Exception {
        String topic = TestKafka.newTopic("order-events", 2);
        Map<String, Integer> before = new HashMap<>();
        try (OrderEventPublisher publisher = new OrderEventPublisher(TestKafka.producer(), topic)) {
            for (int order = 1; order <= 20; order++) {
                before.put("ord-" + order, publisher.publish("ord-" + order, "PLACED").partition());
            }
        }

        try (Admin admin = TestKafka.admin()) {
            admin.createPartitions(Map.of(topic, NewPartitions.increaseTo(4))).all().get();
            TestKafka.until(Duration.ofSeconds(10), Thread::onSpinWait, () -> partitionCount(admin, topic) == 4);
        }

        int moved = 0;
        try (OrderEventPublisher publisher = new OrderEventPublisher(TestKafka.producer(), topic)) {
            for (int order = 1; order <= 20; order++) {
                int now = publisher.publish("ord-" + order, "PAID").partition();
                assertThat(now).isEqualTo(KeyPartitions.partitionFor("ord-" + order, 4));
                if (now != before.get("ord-" + order)) {
                    moved++;   // this order's PAID is now in a different partition from its PLACED
                }
            }
        }
        assertThat(moved).isPositive();
    }
    // endregion more-partitions-test

    static int partitionCount(Admin admin, String topic) {
        try {
            return admin.describeTopics(List.of(topic)).allTopicNames().get().get(topic).partitions().size();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            throw new IllegalStateException(e);
        }
    }

    // region twice-test
    @Test
    void idempotenceDoesNotStopTheApplicationSendingTwice() throws Exception {
        String topic = TestKafka.newTopic("order-events", 1);
        try (OrderEventPublisher publisher = new OrderEventPublisher(TestKafka.producer(), topic)) {
            publisher.publish("ord-1", "PLACED");
            publisher.publish("ord-1", "PLACED");   // say, a retry after a timeout that had in fact succeeded
        }

        try (KafkaConsumer<String, String> consumer = TestKafka.consumer(TestKafka.newGroup())) {
            consumer.subscribe(List.of(topic));
            assertThat(TestKafka.read(consumer, 2)).extracting(ConsumerRecord::value).containsExactly("PLACED", "PLACED");
        }
    }
    // endregion twice-test
}
