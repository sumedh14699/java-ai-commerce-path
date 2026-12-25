package dev.commercepath.capstone.deploy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.commercepath.capstone.deploy.StartupCheck.Role;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class StartupCheckTest {

    /** A complete web setup. The values are made up; none is a real secret. */
    static Map<String, String> web() {
        Map<String, String> env = new HashMap<>();
        env.put("APP_ROLE", "web");
        env.put("DB_URL", "jdbc:postgresql://10.20.0.3:5432/shop");
        env.put("DB_USER", "shop_web");
        env.put("DB_PASSWORD", "pw-made-up-for-tests");
        env.put("REDIS_HOST", "10.20.0.4");
        env.put("JWT_ISSUER", "https://login.example.com/");
        env.put("ANTHROPIC_API_KEY", "test-key-made-up");
        env.put("AGENT_DAILY_LIMIT_USD", "2.50");
        return env;
    }

    static Map<String, String> worker() {
        Map<String, String> env = new HashMap<>(web());
        env.keySet().removeAll(Set.of("REDIS_HOST", "JWT_ISSUER",
                "ANTHROPIC_API_KEY", "AGENT_DAILY_LIMIT_USD"));
        env.put("APP_ROLE", "worker");
        env.put("KAFKA_SERVERS", "bootstrap.shop.example:9092");
        return env;
    }

    // region role-test
    @Test
    void eachRoleNeedsOnlyItsOwnSettings() {
        assertThat(StartupCheck.problems(Role.WEB, web())).isEmpty();
        assertThat(StartupCheck.problems(Role.WORKER, worker())).isEmpty();

        // The worker relays the outbox to Kafka; the web service never does.
        assertThat(StartupCheck.problems(Role.WORKER, web()))
                .containsExactly("KAFKA_SERVERS is not set");
        assertThat(StartupCheck.problems(Role.WEB, worker())).containsExactly(
                "REDIS_HOST is not set", "JWT_ISSUER is not set",
                "ANTHROPIC_API_KEY is not set",
                "AGENT_DAILY_LIMIT_USD is not set");
    }
    // endregion role-test

    // region secret-test
    @Test
    void problemsNameTheSettingAndNeverItsValue() {
        Map<String, String> env = web();
        env.put("DB_URL", "postgres://shop:pw-in-the-url@10.20.0.3/shop");
        env.put("DB_PASSWORD", "pw-saved-with-echo\n");
        env.put("AGENT_DAILY_LIMIT_USD", "2500");   // meant 25.00

        ByteArrayOutputStream err = new ByteArrayOutputStream();
        AtomicInteger exit = new AtomicInteger(-1);
        AtomicBoolean started = new AtomicBoolean();
        StartupCheck.launch(env, new PrintStream(err, true, StandardCharsets.UTF_8),
                () -> started.set(true), exit::set);

        String printed = err.toString(StandardCharsets.UTF_8);
        assertThat(printed).contains(
                "Startup check: DB_URL must start with jdbc:postgresql://",
                "Startup check: DB_PASSWORD starts or ends with a space or a line"
                        + " break",
                "Startup check: AGENT_DAILY_LIMIT_USD must be a number above 0"
                        + " and at most 50");
        assertThat(printed).doesNotContain("pw-in-the-url", "pw-saved-with-echo",
                "2500");
        assertThat(exit).hasValue(1);
        assertThat(started).isFalse();   // Spring never started
    }
    // endregion secret-test

    @Test
    void aGoodSetupStartsSpringAndDoesNotExit() {
        AtomicInteger exit = new AtomicInteger(-1);
        AtomicBoolean started = new AtomicBoolean();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        StartupCheck.launch(worker(), new PrintStream(err, true, StandardCharsets.UTF_8),
                () -> started.set(true), exit::set);
        assertThat(started).isTrue();
        assertThat(exit).hasValue(-1);
        assertThat(err.toString(StandardCharsets.UTF_8)).isEmpty();
    }

    @Test
    void aMissingOrUnknownRoleStopsEverything() {
        for (String role : new String[] {null, "", "api"}) {
            Map<String, String> env = web();
            env.put("APP_ROLE", role);
            AtomicInteger exit = new AtomicInteger(-1);
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            StartupCheck.launch(env, new PrintStream(err, true, StandardCharsets.UTF_8),
                    () -> { }, exit::set);
            assertThat(exit).hasValue(1);
            assertThat(err.toString(StandardCharsets.UTF_8))
                    .contains("APP_ROLE must be web or worker");
        }
    }

    @Test
    void kafkaServersMustEachHaveAPort() {
        Map<String, String> env = worker();
        for (String bad : new String[] {"bootstrap.shop.example", "a:9092,", ":9092", "a:port"}) {
            env.put("KAFKA_SERVERS", bad);
            assertThat(StartupCheck.problems(Role.WORKER, env))
                    .containsExactly("KAFKA_SERVERS must be host:port, separated by commas");
        }
        env.put("KAFKA_SERVERS", "b-1.shop.example:9092,b-2.shop.example:9092");
        assertThat(StartupCheck.problems(Role.WORKER, env)).isEmpty();
    }

    @Test
    void theDailyLimitMustBeASmallPositiveNumber() {
        Map<String, String> env = web();
        for (String bad : new String[] {"0", "-1", "fifty", "50.01"}) {
            env.put("AGENT_DAILY_LIMIT_USD", bad);
            assertThat(StartupCheck.problems(Role.WEB, env)).hasSize(1);
        }
        env.put("AGENT_DAILY_LIMIT_USD", "50");
        assertThat(StartupCheck.problems(Role.WEB, env)).isEmpty();
    }
}
