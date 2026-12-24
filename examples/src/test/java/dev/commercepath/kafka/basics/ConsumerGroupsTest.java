package dev.commercepath.kafka.basics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.commercepath.kafka.TestKafka;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import org.apache.kafka.clients.consumer.CommitFailedException;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.TopicPartition;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Consumer groups, offsets and redelivery on a real broker. Runs where Docker is available, which includes CI. */
@Testcontainers(disabledWithoutDocker = true)
class ConsumerGroupsTest {

    static void publish(String topic, String... orderIds) throws Exception {
        try (OrderEventPublisher publisher = new OrderEventPublisher(TestKafka.producer(), topic)) {
            for (String orderId : orderIds) {
                publisher.publish(orderId, "PLACED");
            }
        }
    }

    // region group-test
    @Test
    void eachPartitionHasOneConsumerInTheGroupAndAnotherGroupGetsEverything() throws Exception {
        String topic = TestKafka.newTopic("order-events", 2);
        String billing = TestKafka.newGroup();
        List<KafkaConsumer<String, String>> billingConsumers = List.of(
                TestKafka.consumer(billing), TestKafka.consumer(billing), TestKafka.consumer(billing));
        billingConsumers.forEach(consumer -> consumer.subscribe(List.of(topic)));
        try {
            // Every member has to keep polling to take part in the rebalance. The first to join briefly
            // owns both partitions, so wait until all three are in the same generation of the group.
            TestKafka.until(Duration.ofSeconds(60),
                    () -> billingConsumers.forEach(consumer -> consumer.poll(Duration.ofMillis(100))),
                    () -> sameGeneration(billingConsumers) && assignedOnce(billingConsumers, 2));

            assertThat(billingConsumers).filteredOn(consumer -> consumer.assignment().isEmpty()).hasSize(1);   // idle

            publish(topic, "ord-1", "ord-2", "ord-3", "ord-4", "ord-5", "ord-6");
            List<String> billed = new ArrayList<>();
            TestKafka.until(Duration.ofSeconds(30),
                    () -> billingConsumers.forEach(consumer -> consumer.poll(Duration.ofMillis(100)).forEach(r -> billed.add(r.key()))),
                    () -> billed.size() == 6);
            billingConsumers.forEach(KafkaConsumer::commitSync);

            assertThat(billed).containsExactlyInAnyOrder("ord-1", "ord-2", "ord-3", "ord-4", "ord-5", "ord-6");
            assertThat(billingConsumers).filteredOn(consumer -> consumer.assignment().isEmpty()).hasSize(1);   // still idle
            assertThat(TestKafka.committed(billing).values().stream().mapToLong(Long::longValue).sum()).isEqualTo(6);
        } finally {
            billingConsumers.forEach(KafkaConsumer::close);
        }

        try (KafkaConsumer<String, String> email = TestKafka.consumer(TestKafka.newGroup())) {
            email.subscribe(List.of(topic));
            assertThat(TestKafka.read(email, 6)).extracting(ConsumerRecord::key)
                    .containsExactlyInAnyOrder("ord-1", "ord-2", "ord-3", "ord-4", "ord-5", "ord-6");
        }
    }

    /** True when every consumer has joined, and joined the same round of assignment. */
    static boolean sameGeneration(List<KafkaConsumer<String, String>> consumers) {
        Set<Integer> generations = new HashSet<>();
        consumers.forEach(consumer -> generations.add(consumer.groupMetadata().generationId()));
        return generations.size() == 1 && generations.iterator().next() > 0;
    }

    /** True when every partition has exactly one owner in the group. */
    static boolean assignedOnce(List<KafkaConsumer<String, String>> consumers, int partitions) {
        List<TopicPartition> owned = new ArrayList<>();
        consumers.forEach(consumer -> owned.addAll(consumer.assignment()));
        return owned.size() == partitions && new HashSet<>(owned).size() == partitions;
    }
    // endregion group-test

    // region redelivery-test
    @Test
    void whatWasNotCommittedIsReadAgainByTheNextConsumer() throws Exception {
        String topic = TestKafka.newTopic("order-events", 1);
        String group = TestKafka.newGroup();
        publish(topic, "ord-1", "ord-2", "ord-3");

        List<String> firstTry = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = TestKafka.consumer(group)) {
            consumer.subscribe(List.of(topic));
            OrderEventReader reader = new OrderEventReader(consumer);
            TestKafka.until(Duration.ofSeconds(30), () -> {
                try {
                    reader.pollOnce(Duration.ofMillis(200), record -> {
                        firstTry.add(record.key());
                        if (record.key().equals("ord-3")) {
                            throw new IllegalStateException("crash while processing ord-3");
                        }
                    });
                } catch (IllegalStateException expected) {
                    // the batch was not committed
                }
            }, () -> firstTry.contains("ord-3"));
        }
        assertThat(TestKafka.committed(group)).isEmpty();

        List<String> secondTry = new ArrayList<>();
        try (KafkaConsumer<String, String> consumer = TestKafka.consumer(group)) {
            consumer.subscribe(List.of(topic));
            OrderEventReader reader = new OrderEventReader(consumer);
            TestKafka.until(Duration.ofSeconds(30),
                    () -> reader.pollOnce(Duration.ofMillis(200), record -> secondTry.add(record.key())),
                    () -> secondTry.size() == 3);
        }
        assertThat(secondTry).containsExactly("ord-1", "ord-2", "ord-3");   // ord-1 and ord-2 are processed twice
        assertThat(TestKafka.committed(group)).containsEntry(0, 3L);
    }
    // endregion redelivery-test

    // region latest-test
    @Test
    void aNewGroupWithTheDefaultResetStartsAtTheEndAndMissesEarlierEvents() throws Exception {
        String topic = TestKafka.newTopic("order-events", 1);
        publish(topic, "ord-1", "ord-2");

        Map<String, Object> defaults = new HashMap<>(OrderEventReader.config(TestKafka.bootstrapServers(), TestKafka.newGroup()));
        defaults.remove(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG);   // the default is "latest"
        try (KafkaConsumer<String, String> consumer = TestKafka.consumer(defaults)) {
            consumer.subscribe(List.of(topic));
            TestKafka.until(Duration.ofSeconds(30), () -> consumer.poll(Duration.ofMillis(100)),
                    () -> !consumer.assignment().isEmpty());
            consumer.position(new TopicPartition(topic, 0));   // waits until the start position is decided

            publish(topic, "ord-3");
            assertThat(TestKafka.read(consumer, 1)).extracting(ConsumerRecord::key).containsExactly("ord-3");
        }
    }
    // endregion latest-test

    // region auto-commit-test
    @Test
    void autoCommitCanCommitRecordsThatWereHandedOffButNeverProcessed() throws Exception {
        String topic = TestKafka.newTopic("order-events", 1);
        String group = TestKafka.newGroup();
        publish(topic, "ord-1", "ord-2", "ord-3");

        ConcurrentLinkedQueue<ConsumerRecord<String, String>> workQueue = new ConcurrentLinkedQueue<>();
        Map<String, Object> autoCommit = TestKafka.with(OrderEventReader.config(TestKafka.bootstrapServers(), group),
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, true,
                ConsumerConfig.AUTO_COMMIT_INTERVAL_MS_CONFIG, 100);
        try (KafkaConsumer<String, String> consumer = TestKafka.consumer(autoCommit)) {
            consumer.subscribe(List.of(topic));
            // The poll loop hands records to a worker queue and polls again. The worker never runs: it crashed.
            TestKafka.until(Duration.ofSeconds(30), () -> consumer.poll(Duration.ofMillis(100)).forEach(workQueue::add),
                    () -> TestKafka.committed(group).getOrDefault(0, 0L) == 3L);
        }

        assertThat(workQueue).hasSize(3);   // fetched, never processed, and already committed
        try (KafkaConsumer<String, String> next = TestKafka.consumer(group)) {
            next.subscribe(List.of(topic));
            TestKafka.until(Duration.ofSeconds(30), () -> next.poll(Duration.ofMillis(100)),
                    () -> !next.assignment().isEmpty());
            assertThat(next.position(new TopicPartition(topic, 0))).isEqualTo(3);   // the group moves on without them
        }
    }
    // endregion auto-commit-test

    // region slow-test
    @Test
    void aBatchThatTakesLongerThanMaxPollIntervalCannotBeCommitted() throws Exception {
        String topic = TestKafka.newTopic("order-events", 1);
        String group = TestKafka.newGroup();
        publish(topic, "ord-1");

        Map<String, Object> impatient = TestKafka.with(OrderEventReader.config(TestKafka.bootstrapServers(), group),
                ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, 2_000);
        try (KafkaConsumer<String, String> consumer = TestKafka.consumer(impatient)) {
            consumer.subscribe(List.of(topic));
            List<ConsumerRecord<String, String>> batch = TestKafka.read(consumer, 1);
            assertThat(batch).hasSize(1);

            Thread.sleep(4_000);   // processing that is slower than max.poll.interval.ms: the consumer leaves the group

            assertThatThrownBy(consumer::commitSync).isInstanceOf(CommitFailedException.class);
        }
        assertThat(TestKafka.committed(group)).isEmpty();   // so ord-1 will be delivered again
    }
    // endregion slow-test

    // region transaction-test
    @Test
    void readCommittedHidesWhatAnAbortedTransactionWrote() throws Exception {
        String topic = TestKafka.newTopic("order-events", 1);
        Map<String, Object> transactional = TestKafka.with(OrderEventPublisher.config(TestKafka.bootstrapServers()),
                ProducerConfig.TRANSACTIONAL_ID_CONFIG, "order-service-" + topic);
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(transactional)) {
            producer.initTransactions();
            producer.beginTransaction();
            producer.send(new ProducerRecord<>(topic, "ord-1", "PLACED"));
            producer.flush();   // the record is in the log; without this, the abort may drop it unsent
            producer.abortTransaction();

            producer.beginTransaction();
            producer.send(new ProducerRecord<>(topic, "ord-2", "PLACED"));
            producer.commitTransaction();
        }

        try (KafkaConsumer<String, String> uncommitted = TestKafka.consumer(TestKafka.newGroup())) {   // the default
            uncommitted.subscribe(List.of(topic));
            assertThat(TestKafka.read(uncommitted, 2)).extracting(ConsumerRecord::key).containsExactly("ord-1", "ord-2");
        }
        Map<String, Object> committedOnly = TestKafka.with(OrderEventReader.config(TestKafka.bootstrapServers(), TestKafka.newGroup()),
                ConsumerConfig.ISOLATION_LEVEL_CONFIG, "read_committed");
        try (KafkaConsumer<String, String> committed = TestKafka.consumer(committedOnly)) {
            committed.subscribe(List.of(topic));
            assertThat(TestKafka.read(committed, 1)).extracting(ConsumerRecord::key).containsExactly("ord-2");
        }
    }
    // endregion transaction-test

}
