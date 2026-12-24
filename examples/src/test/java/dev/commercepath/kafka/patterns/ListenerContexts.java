package dev.commercepath.kafka.patterns;

import dev.commercepath.kafka.TestKafka;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.core.env.MapPropertySource;

/** Starts the points listener against the test broker, and sends it raw records. */
final class ListenerContexts {

    private ListenerContexts() {}

    static AnnotationConfigApplicationContext start(String topic, String group, PointsLedger ledger, Class<?> config) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", Map.of(
                "shop.kafka", TestKafka.bootstrapServers(),
                "shop.order-events-topic", topic,
                "shop.points-group", group)));
        context.registerBean(PointsLedger.class, () -> ledger);
        context.register(config);
        context.refresh();
        return context;
    }

    static String json(String orderId, long totalPaise) {
        return "{\"orderId\":\"" + orderId + "\",\"customerId\":\"c-42\",\"totalPaise\":" + totalPaise + "}";
    }

    /** Sends to one partition, so the test controls which records queue behind which. */
    static void send(String topic, int partition, String key, String value) throws Exception {
        try (KafkaProducer<String, String> producer = TestKafka.producer()) {
            ProducerRecord<String, String> record = new ProducerRecord<>(topic, partition, key, value);
            record.headers().add(OutboxRelay.EVENT_ID_HEADER, UUID.randomUUID().toString().getBytes(StandardCharsets.UTF_8));
            producer.send(record).get();
        }
    }
}
