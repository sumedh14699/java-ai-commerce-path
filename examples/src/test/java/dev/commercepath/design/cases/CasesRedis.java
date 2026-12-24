package dev.commercepath.design.cases;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.time.Duration;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;

/** One Redis for the design case tests, started on first use. Each caller gets its own connection. */
final class CasesRedis {

    private static GenericContainer<?> redis;

    private CasesRedis() {}

    /** A new connection, as a separate instance of the service would have. Close it with destroy(). */
    static synchronized LettuceConnectionFactory connect() {
        if (redis == null) {
            redis = new GenericContainer<>("redis:8.12-alpine").withExposedPorts(6379);
            redis.start();
        }
        return started(new LettuceConnectionFactory(
                new RedisStandaloneConfiguration(redis.getHost(), redis.getMappedPort(6379))));
    }

    /** An address where nothing listens, as when Redis is down. */
    static LettuceConnectionFactory down() {
        int port;
        try (ServerSocket socket = new ServerSocket(0)) {
            port = socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return started(new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", port)));
    }

    /** A connection to a local port that gives up on each command after the timeout. */
    static LettuceConnectionFactory at(int port, Duration commandTimeout) {
        return started(new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", port),
                LettuceClientConfiguration.builder().commandTimeout(commandTimeout).build()));
    }

    static void flush(StringRedisTemplate template) {
        template.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
    }

    private static LettuceConnectionFactory started(LettuceConnectionFactory factory) {
        factory.afterPropertiesSet();
        factory.start();
        return factory;
    }
}
