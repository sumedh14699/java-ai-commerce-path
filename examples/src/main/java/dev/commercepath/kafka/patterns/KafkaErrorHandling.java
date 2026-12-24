package dev.commercepath.kafka.patterns;

import java.util.Map;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.Serializer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;
import org.springframework.util.backoff.FixedBackOff;

/** The points consumer's Kafka setup: retries, a dead-letter topic, and a deserializer that cannot jam a partition. */
@Configuration
@EnableKafka
public class KafkaErrorHandling {

    // region consumer-factory
    /** A value that is not valid JSON reaches the error handler as a failed record, instead of failing poll(). */
    @Bean
    ConsumerFactory<String, OrderPlaced> consumerFactory(@Value("${shop.kafka}") String bootstrapServers) {
        Map<String, Object> config = Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers,
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        return new DefaultKafkaConsumerFactory<>(config, new StringDeserializer(),
                new ErrorHandlingDeserializer<>(new JacksonJsonDeserializer<>(OrderPlaced.class)));
    }
    // endregion consumer-factory

    /** Writes dead letters: an OrderPlaced as JSON, or the original bytes of a value that could not be read. */
    @Bean
    KafkaTemplate<String, Object> deadLetterTemplate(@Value("${shop.kafka}") String bootstrapServers) {
        Map<Class<?>, Serializer<?>> byType = Map.of(
                OrderPlaced.class, new JacksonJsonSerializer<OrderPlaced>(),
                byte[].class, new ByteArraySerializer());
        return new KafkaTemplate<>(new DefaultKafkaProducerFactory<>(
                Map.of(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers),
                new StringSerializer(), new DelegatingByTypeSerializer(byType)));
    }

    // region error-handler
    @Bean
    DefaultErrorHandler errorHandler(KafkaTemplate<String, Object> deadLetterTemplate) {
        // Three tries, one second apart, then publish to <topic>-dlt, same partition, and move on.
        DefaultErrorHandler handler = new DefaultErrorHandler(
                new DeadLetterPublishingRecoverer(deadLetterTemplate), new FixedBackOff(1_000, 2));
        handler.addNotRetryableExceptions(InvalidOrderEventException.class);   // straight to the dead-letter topic
        return handler;
    }
    // endregion error-handler

    @Bean
    ConcurrentKafkaListenerContainerFactory<String, OrderPlaced> kafkaListenerContainerFactory(
            ConsumerFactory<String, OrderPlaced> consumerFactory, DefaultErrorHandler errorHandler) {
        ConcurrentKafkaListenerContainerFactory<String, OrderPlaced> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory);
        factory.setCommonErrorHandler(errorHandler);
        return factory;
    }

    @Bean
    PointsListener pointsListener(PointsLedger ledger) {
        return new PointsListener(ledger);
    }
}
