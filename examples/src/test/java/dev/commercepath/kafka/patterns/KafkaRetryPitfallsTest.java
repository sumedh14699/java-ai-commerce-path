package dev.commercepath.kafka.patterns;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.kafka.TestKafka;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.clients.consumer.Consumer;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.listener.MessageListenerContainer;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.testcontainers.junit.jupiter.Testcontainers;

/** The same listener with the error handling left at its defaults, or the safety deserializer left out. */
@Testcontainers(disabledWithoutDocker = true)
class KafkaRetryPitfallsTest {

    static Map<String, Object> consumerConfig(String bootstrapServers) {
        return Map.of(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers, ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
    }

    // region defaults
    @Configuration
    @EnableKafka
    static class DefaultErrorHandling {
        @Bean
        ConsumerFactory<String, OrderPlaced> consumerFactory(@Value("${shop.kafka}") String bootstrapServers) {
            return new DefaultKafkaConsumerFactory<>(consumerConfig(bootstrapServers), new StringDeserializer(),
                    new ErrorHandlingDeserializer<>(new JacksonJsonDeserializer<>(OrderPlaced.class)));
        }

        @Bean
        ConcurrentKafkaListenerContainerFactory<String, OrderPlaced> kafkaListenerContainerFactory(
                ConsumerFactory<String, OrderPlaced> consumerFactory) {
            ConcurrentKafkaListenerContainerFactory<String, OrderPlaced> factory = new ConcurrentKafkaListenerContainerFactory<>();
            factory.setConsumerFactory(consumerFactory);   // no error handler set: the default DefaultErrorHandler
            return factory;
        }

        @Bean
        PointsListener pointsListener(PointsLedger ledger) {
            return new PointsListener(ledger);
        }
    }

    @Test
    void theDefaultHandlerTriesTenTimesThenLogsTheRecordAndCommitsPastIt() throws Exception {
        String topic = TestKafka.newTopic("order-events", 1);
        String group = TestKafka.newGroup();
        RecordingLedger ledger = new RecordingLedger();
        ledger.failing.add("ord-1");
        AnnotationConfigApplicationContext context = ListenerContexts.start(topic, group, ledger, DefaultErrorHandling.class);
        try {
            ListenerContexts.send(topic, 0, "ord-1", ListenerContexts.json("ord-1", 349_900));
            ListenerContexts.send(topic, 0, "ord-2", ListenerContexts.json("ord-2", 120_000));

            TestKafka.until(Duration.ofSeconds(60), Thread::onSpinWait, () -> ledger.awarded.contains("ord-2"));
            TestKafka.until(Duration.ofSeconds(30), Thread::onSpinWait,
                    () -> TestKafka.committed(group).getOrDefault(0, 0L) == 2L);
        } finally {
            context.close();
        }
        assertThat(ledger.attemptsFor("ord-1")).isEqualTo(10);   // then one ERROR log line; the group has moved on
    }
    // endregion defaults

    // region no-safety-deserializer
    static final AtomicInteger consumerErrors = new AtomicInteger();

    @Configuration
    @EnableKafka
    static class WithoutErrorHandlingDeserializer {
        @Bean
        ConsumerFactory<String, OrderPlaced> consumerFactory(@Value("${shop.kafka}") String bootstrapServers) {
            return new DefaultKafkaConsumerFactory<>(consumerConfig(bootstrapServers), new StringDeserializer(),
                    new JacksonJsonDeserializer<>(OrderPlaced.class));   // fails inside poll()
        }

        @Bean
        ConcurrentKafkaListenerContainerFactory<String, OrderPlaced> kafkaListenerContainerFactory(
                ConsumerFactory<String, OrderPlaced> consumerFactory) {
            ConcurrentKafkaListenerContainerFactory<String, OrderPlaced> factory = new ConcurrentKafkaListenerContainerFactory<>();
            factory.setConsumerFactory(consumerFactory);
            factory.setCommonErrorHandler(new DefaultErrorHandler() {
                @Override
                public void handleOtherException(Exception thrown, Consumer<?, ?> consumer,
                        MessageListenerContainer container, boolean batchListener) {
                    consumerErrors.incrementAndGet();
                    super.handleOtherException(thrown, consumer, container, batchListener);
                }
            });
            return factory;
        }

        @Bean
        PointsListener pointsListener(PointsLedger ledger) {
            return new PointsListener(ledger);
        }
    }

    @Test
    void withoutTheSafetyDeserializerOneBadValueStopsThePartition() throws Exception {
        String topic = TestKafka.newTopic("order-events", 1);
        RecordingLedger ledger = new RecordingLedger();
        consumerErrors.set(0);
        AnnotationConfigApplicationContext context = ListenerContexts.start(topic, TestKafka.newGroup(), ledger, WithoutErrorHandlingDeserializer.class);
        try {
            ListenerContexts.send(topic, 0, "ord-1", "not json");
            ListenerContexts.send(topic, 0, "ord-2", ListenerContexts.json("ord-2", 120_000));

            TestKafka.until(Duration.ofSeconds(60), Thread::onSpinWait, () -> consumerErrors.get() >= 5);
        } finally {
            context.close();
        }
        assertThat(ledger.attempts).isEmpty();   // ord-2 waits behind the bad value, poll after poll
    }
    // endregion no-safety-deserializer
}
