package dev.commercepath.kafka.patterns;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.kafka.TestKafka;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.RetryListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.testcontainers.junit.jupiter.Testcontainers;

/** KafkaErrorHandling on a real broker: retries, the dead-letter topic, and a value that is not JSON. */
@Testcontainers(disabledWithoutDocker = true)
class KafkaErrorHandlingTest {

    String topic;
    RecordingLedger ledger = new RecordingLedger();
    List<String> failedDeliveries = new CopyOnWriteArrayList<>();   // "key#attempt", as the error handler counts
    AnnotationConfigApplicationContext context;

    @BeforeEach
    void start() {
        topic = TestKafka.newTopic("order-events", 2);
        TestKafka.createTopic(topic + "-dlt", 2);   // at least as many partitions as the topic
        context = ListenerContexts.start(topic, TestKafka.newGroup(), ledger, KafkaErrorHandling.class);
        context.getBean(DefaultErrorHandler.class).setRetryListeners(new RetryListener() {
            @Override
            public void failedDelivery(ConsumerRecord<?, ?> record, Exception ex, int deliveryAttempt) {
                failedDeliveries.add(record.key() + "#" + deliveryAttempt);
            }
        });
    }

    @AfterEach
    void stop() {
        context.close();
    }

    ConsumerRecord<String, String> deadLetter() {
        try (KafkaConsumer<String, String> consumer = TestKafka.consumer(TestKafka.newGroup())) {
            consumer.subscribe(List.of(topic + "-dlt"));
            return TestKafka.read(consumer, 1).getFirst();
        }
    }

    static String header(ConsumerRecord<String, String> record, String name) {
        return new String(record.headers().lastHeader(name).value(), StandardCharsets.UTF_8);
    }

    void awaitAwarded(String orderId) {
        TestKafka.until(Duration.ofSeconds(60), Thread::onSpinWait, () -> ledger.awarded.contains(orderId));
    }

    // region retry-test
    @Test
    void aFailingRecordIsTriedThreeTimesThenMovedToTheDeadLetterTopic() throws Exception {
        ledger.failing.add("ord-1");
        ListenerContexts.send(topic, 1, "ord-1", ListenerContexts.json("ord-1", 349_900));
        ListenerContexts.send(topic, 1, "ord-2", ListenerContexts.json("ord-2", 120_000));   // queued behind it

        awaitAwarded("ord-2");
        assertThat(ledger.attemptsFor("ord-1")).isEqualTo(3);

        ConsumerRecord<String, String> dead = deadLetter();
        assertThat(dead.partition()).isEqualTo(1);   // the same partition as the original
        assertThat(dead.key()).isEqualTo("ord-1");
        assertThat(dead.value()).contains("\"orderId\":\"ord-1\"");
        assertThat(header(dead, KafkaHeaders.DLT_EXCEPTION_CAUSE_FQCN)).isEqualTo("org.springframework.dao.QueryTimeoutException");
        assertThat(header(dead, KafkaHeaders.DLT_EXCEPTION_MESSAGE)).contains("points database timed out");
        assertThat(header(dead, KafkaHeaders.DLT_ORIGINAL_TOPIC)).isEqualTo(topic);
    }
    // endregion retry-test

    // region not-retryable-test
    @Test
    void aRecordThatCanNeverSucceedGoesStraightToTheDeadLetterTopic() throws Exception {
        ListenerContexts.send(topic, 0, "ord-1", ListenerContexts.json("ord-1", -100));
        ListenerContexts.send(topic, 0, "ord-2", ListenerContexts.json("ord-2", 120_000));

        awaitAwarded("ord-2");
        assertThat(failedDeliveries).containsExactly("ord-1#1");   // one delivery, no retries
        assertThat(header(deadLetter(), KafkaHeaders.DLT_EXCEPTION_CAUSE_FQCN))
                .isEqualTo(InvalidOrderEventException.class.getName());
    }
    // endregion not-retryable-test

    // region poison-test
    @Test
    void aValueThatIsNotJsonReachesTheDeadLetterTopicWithItsOriginalBytes() throws Exception {
        ListenerContexts.send(topic, 0, "ord-1", "not json");
        ListenerContexts.send(topic, 0, "ord-2", ListenerContexts.json("ord-2", 120_000));

        awaitAwarded("ord-2");
        ConsumerRecord<String, String> dead = deadLetter();
        assertThat(dead.value()).isEqualTo("not json");
        assertThat(header(dead, KafkaHeaders.DLT_EXCEPTION_FQCN)).endsWith("DeserializationException");
        assertThat(failedDeliveries).containsExactly("ord-1#1");
        assertThat(ledger.attempts).containsExactly("ord-2");   // the listener never saw the bad record
    }
    // endregion poison-test
}
